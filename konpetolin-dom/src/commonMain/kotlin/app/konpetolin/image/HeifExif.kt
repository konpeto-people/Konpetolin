package app.konpetolin.image

/*
 * HEIF/HEIC/AVIF（ISO-BMFF）からの EXIF 読み出し（**読み専用**・P17）。
 *
 * 辿り: `ftyp`（BMFF である印）→ `meta`（fullbox）→ `iinf`（`Exif` item の ID）→
 * `iloc`（item のバイト範囲）。踏者は Issue #13 §3 の 3 個 ――
 * **64bit largeness・extent 複数分割・construction_method**（0=ファイル絶対/1=idat）。
 * brand ではなく**構造で辿る**ので AVIF 由来の読みもほぼタダで効く。
 *
 * 書き（item 追記）は `iinf`/`iloc` 再配線と `stco`/`co64` 絶対オフセット全数の
 * 書き換えが要る＝ISOBMFF マルチプレクザの再実装なので対象外（plan §5）。
 */

/** EXIF item の fourcc（`iinf`/`infe` の item_type） */
private const val ITEM_TYPE_EXIF = "Exif"

/** ISO-BMFF のサイズ系が取れるバイト数（0 は base のみ許容） */
private val SIZE_BYTE_COUNTS = setOf(1, 2, 3, 4, 8)

/** box 1 個の範囲（header 込み・end は exclusive） */
private class Box(
    val type: String,
    val start: Int,
    val end: Int,
)

/** `iloc` から引き当てた item の実体位置（construction と extent 列） */
private class IlocItem(
    val constructionMethod: Int,
    val extents: List<Pair<Long, Long>>,
)

/**
 * BMFF ファイル全体から EXIF TIFF を切り出す。
 *
 * @return `ftyp`/`meta`/`Exif` item/`iloc` のいずれかが無いか壊れていたら null。
 *   item の中身は「4 バイト BE の tiff ヘッダオフセット + TIFF」なので、
 *   オフセット分を飛ばした TIFF 本体を返す
 */
internal fun findHeifExifTiff(
    file: ByteArray,
): ByteArray? {
    if (file.size < 12 || file.ascii4(4) != "ftyp") return null
    val top = walkBoxes(file, 0, file.size.toLong()) ?: return null
    val meta = top.firstOrNull { it.type == "meta" } ?: return null
    val children = walkBoxes(file, meta.start + 12, meta.end.toLong()) ?: return null

    // idat は top-level と meta の内側の両方に置かれ得る（construction_method 1 用）
    val idatParts =
        (top.filter { it.type == "idat" } + children.filter { it.type == "idat" })
            .map { file.copyOfRange(it.start + 8, it.end) }

    val iinf = children.firstOrNull { it.type == "iinf" } ?: return null
    val iloc = children.firstOrNull { it.type == "iloc" } ?: return null
    val itemId = findExifItemId(file, iinf) ?: return null
    val item = readIlocItem(file, iloc, itemId) ?: return null

    val source =
        when (item.constructionMethod) {
            0 -> file
            1 -> concatBytes(idatParts)
            else -> return null // 2（iref 経由）は実写例を見ないので読まない
        }
    val payload = gatherExtents(source, item.extents) ?: return null
    if (payload.size < 4) return null
    val tiffOffset = payload.u32At(0, bigEndian = true)
    if (tiffOffset > (payload.size - 4).toLong()) return null
    return payload.copyOfRange(4 + tiffOffset.toInt(), payload.size)
}

/**
 * 兄弟 box 列を walk する（size==1 は 64bit largeness、size==0 は残り全部）。
 *
 * @return size が header 以下・範囲外に伸びる等、一つでも壊れたら null
 *   （部分一致で誤読するよりマシ。HEIF の offset は絶対位置なので 1 個のズレが全崩れ）
 */
private fun walkBoxes(
    bytes: ByteArray,
    from: Int,
    to: Long,
): List<Box>? {
    val out = ArrayList<Box>()
    var pos = from.toLong()
    while (pos + 8 <= to) {
        var size = bytes.u32At(pos.toInt(), bigEndian = true)
        val type = bytes.ascii4(pos.toInt() + 4)
        var header = 8L
        if (size == 1L) {
            if (pos + 16 > to) return null
            size = bytes.uNAt(pos.toInt() + 8, 8)
            header = 16L
        }
        if (size == 0L) size = to - pos
        if (size < header || pos + size > to) return null
        out.add(Box(type, pos.toInt(), (pos + size).toInt()))
        pos += size
    }
    return out
}

/** `iinf` を走って item_type=`Exif` の item_ID を返す */
private fun findExifItemId(
    file: ByteArray,
    iinf: Box,
): Int? {
    if (iinf.start + 14 > iinf.end) return null
    val version = file.u8At(iinf.start + 8)
    // fullbox の version+flags（4 バイト）の後ろに entry_count（v0=u16 / v1=u32）、子箱はその後
    val childStart = iinf.start + 12 + if (version == 0) 2 else 4
    val infs = walkBoxes(file, childStart, iinf.end.toLong()) ?: return null
    for (box in infs) {
        if (box.type != "infe" || box.start + 20 > file.size) continue
        val v = file.u8At(box.start + 8)
        if (v == 0) continue // v0 の item_type は数値。`Exif` は fourcc（v>=1）でしか現れない
        if (file.ascii4(box.start + 16) == ITEM_TYPE_EXIF) return file.u16At(box.start + 12, bigEndian = true)
    }
    return null
}

/**
 * `iloc` から指定 item の construction_method と extent 列を出す。
 *
 * version 0（ファイル相対・index なし）/ 1・2（construction・index あり）に対応。
 * extent が複数分割されていても (offset, length) の列としてそのまま返す。
 *
 * sizes  blok は仕様（ISO 14496-12・3 バイト = 後続 nibble 含む）と iPhone 実写
 * （2 バイト = offset|length nibble + base のみ・2027-01-01 実測）の 2 形があり、
 * 3 バイト形から順に試す。判別は「全 item を読んで末尾がちょうど box 終端」の
 * 厳密検査（誤った形では消費幅が 1 バイトずれて必ず落ちる）。
 */
private fun readIlocItem(
    file: ByteArray,
    iloc: Box,
    itemId: Int,
): IlocItem? {
    for (sizesLen in intArrayOf(3, 2)) {
        readIlocItemStrict(file, iloc, itemId, sizesLen)?.let { return it }
    }
    return null
}

private fun readIlocItemStrict(
    file: ByteArray,
    iloc: Box,
    itemId: Int,
    sizesLen: Int,
): IlocItem? {
    if (iloc.start + 8 + sizesLen + 2 > iloc.end) return null
    var p = iloc.start + 8
    val version = file.u8At(p)
    if (version > 2) return null
    p += 4
    val nibbles = file.u8At(p)
    val offsetSize = nibbles ushr 4
    val lengthSize = nibbles and 0x0F
    val baseSize = file.u8At(p + 1)
    val indexSize = if (sizesLen == 3 && version >= 1) file.u8At(p + 2) ushr 4 else 0
    p += sizesLen
    if (offsetSize == 0 || offsetSize !in SIZE_BYTE_COUNTS) return null
    if (lengthSize !in SIZE_BYTE_COUNTS) return null
    if (baseSize != 0 && baseSize !in SIZE_BYTE_COUNTS) return null
    if (indexSize != 0 && indexSize !in SIZE_BYTE_COUNTS) return null

    val need = { n: Int -> p + n <= iloc.end && p + n <= file.size }
    if (!need(2)) return null
    val itemCount =
        if (version < 2) {
            file.u16At(p, bigEndian = true).also { p += 2 }
        } else {
            file.u32At(p, bigEndian = true).toInt().also { p += 4 }
        }
    if (itemCount < 0 || itemCount > 1_000_000) return null

    var found: IlocItem? = null
    for (n in 0 until itemCount) {
        if (!need(2)) return null
        val id =
            if (version < 2) {
                file.u16At(p, bigEndian = true).also { p += 2 }
            } else {
                file.u32At(p, bigEndian = true).toInt().also { p += 4 }
            }
        var construction = 0
        if (version == 1 || version == 2) {
            if (!need(2)) return null
            construction = file.u16At(p, bigEndian = true) and 0x000F
            p += 2
        }
        if (!need(2)) return null
        p += 2 // data_reference_index（1 以外の実例を知らないので読んで無視）
        var base = 0L
        if (baseSize > 0) {
            if (!need(baseSize)) return null
            base = file.uNAt(p, baseSize)
            p += baseSize
        }
        if (!need(2)) return null
        val extentCount = file.u16At(p, bigEndian = true)
        p += 2
        if (extentCount > 100_000) return null
        val extents = ArrayList<Pair<Long, Long>>(extentCount)
        for (e in 0 until extentCount) {
            if (version >= 1 && indexSize > 0) {
                if (!need(indexSize)) return null
                p += indexSize
            }
            if (!need(offsetSize + lengthSize)) return null
            val off = file.uNAt(p, offsetSize)
            p += offsetSize
            val len = file.uNAt(p, lengthSize)
            p += lengthSize
            extents.add(base + off to len)
        }
        if (id == itemId) found = IlocItem(construction, extents)
    }
    // 全 item を読み終えてちょうど box 終端に着地すること（sizes 形の見間違いはここで落ちる）
    if (p != iloc.end) return null
    return found
}

/** extent 列を 1 バイト列に継ぐ（source 範囲外の extent は null＝壊れ） */
private fun gatherExtents(
    source: ByteArray,
    extents: List<Pair<Long, Long>>,
): ByteArray? {
    if (extents.isEmpty()) return null
    val total = extents.sumOf { it.second }
    if (total <= 0 || total > 64L * 1024 * 1024) return null // EXIF の常識範囲（64 MiB）超は壊れ扱い
    val out = ByteArray(total.toInt())
    var q = 0
    for ((off, len) in extents) {
        if (off < 0 || len < 0 || off + len > source.size) return null
        source.copyInto(out, q, off.toInt(), (off + len).toInt())
        q += len.toInt()
    }
    return out
}
