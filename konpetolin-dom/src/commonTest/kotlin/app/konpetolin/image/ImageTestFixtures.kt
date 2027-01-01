package app.konpetolin.image

/*
 * テスト用コンテナ fixture（P17）。
 *
 * 実写 HEIC/JPEG は exiftool 不在（plan §4）で来歴を固定しにくいので、
 * **コンテナはテスト内で合成**し、中身の TIFF は本番ビルダー産を使う
 * （コンテナと TIFF のバグを分離するため）。PNG chunk 組み立てに本番の
 * `pngChunkBytes`（CRC 含む）を使うが、CRC の正しさは既知ベクタ
 * （"123456789" → 0xCBF43926）で独立に固定してある。
 */

/** テスト共通の ExifMeta（南半球・西経を入れて符号も往復させる） */
internal val SAMPLE_META =
    ExifMeta(
        dateTimeOriginal = "2026:12:30 09:08:07",
        latitude = -33.868820,
        longitude = 151.209290,
    )

/** 別値（注入の上書き検証用） */
internal val SAMPLE_META_2 =
    ExifMeta(
        dateTimeOriginal = "2027:01:01 00:00:00",
        latitude = 35.681236,
        longitude = 139.767125,
    )

/** 最小の JPEG（SOI + APP1(Exif) + EOI）を合成する */
internal fun jpegWithExif(
    tiff: ByteArray,
): ByteArray {
    val payload = ByteArray(tiff.size + 6).also { b ->
        "Exif\u0000\u0000".encodeToByteArray().copyInto(b)
        tiff.copyInto(b, 6)
    }
    return byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
        byteArrayOf(0xFF.toByte(), 0xE1.toByte()) +
        u16be(payload.size + 2) + payload +
        byteArrayOf(0xFF.toByte(), 0xD9.toByte())
}

/** 中身なし JPEG（SOI + EOI のみの合法な最小形） */
internal fun bareJpeg(): ByteArray =
    byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())

/** 最小の PNG（IHDR + [eXIf] + IEND）を合成する */
internal fun pngWithExif(
    tiff: ByteArray?,
): ByteArray {
    val ihdr = ByteArray(13) // 幅高さ等は中身不问（walk は型と長さだけ見る）
    val parts =
        listOf(pngSignature(), pngChunkBytes("IHDR", ihdr)) +
            listOfNotNull(tiff?.let { pngChunkBytes("eXIf", it) }) +
            listOf(pngChunkBytes("IEND", ByteArray(0)))
    return concatBytes(parts)
}

internal fun pngSignature(): ByteArray =
    byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A,
    )

internal fun u16be(
    v: Int,
): ByteArray =
    byteArrayOf(((v ushr 8) and 0xFF).toByte(), (v and 0xFF).toByte())

internal fun u32be(
    v: Long,
): ByteArray =
    byteArrayOf(
        ((v ushr 24) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte(),
    )

internal fun u64be(
    v: Long,
): ByteArray =
    u32be(v ushr 32) + u32be(v and 0xFFFF_FFFFL)

/** ISO-BMFF の box（largeness なし） */
internal fun box(
    type: String,
    vararg payload: ByteArray,
): ByteArray {
    val body = concatBytes(payload.toList())
    return u32be((8 + body.size).toLong()) + type.encodeToByteArray() + body
}

/** fullbox（version 1 バイト + flags 3 バイト） */
internal fun fullbox(
    type: String,
    version: Int,
    vararg payload: ByteArray,
): ByteArray =
    box(type, byteArrayOf(version.toByte(), 0, 0, 0), *payload)

/**
 * HEIF 風コンテナを合成する（plan §3 の踏者を実装する fixture）。
 *
 * @param constructionMethod 0=mdat をファイル絶対オフセットで指す / 1=idat 内相対
 * @param splitExtents EXIF ペイロード（4B indicator + TIFF）を 2 extent に割る
 * @param largenessMdat mdat を 64bit largeness ヘッダ（size==1）で置く
 * @param indicator TIFF までの先頭 4 バイト BE オフセット
 * @param appleTwoByteSizes iloc sizes を iPhone 実写の 2 バイト形にする（仕様は 3 バイト・実測 2027-01-01）
 */
internal fun heifWithExif(
    tiff: ByteArray,
    constructionMethod: Int = 0,
    splitExtents: Boolean = false,
    largenessMdat: Boolean = false,
    indicator: Int = 0,
    appleTwoByteSizes: Boolean = false,
): ByteArray {
    val exifPayload = u32be(indicator.toLong()) + ByteArray(indicator) + tiff
    val ftyp = box("ftyp", "mif1".encodeToByteArray(), u32be(0), "mif1heic".encodeToByteArray())

    // iinf v0: entry_count u16 + infe v2（item_ID=1・item_type="Exif"）
    val infe = fullbox("infe", 2, u16be(1), u16be(0), "Exif".encodeToByteArray(), "exif\u0000".encodeToByteArray())
    val iinf = fullbox("iinf", 0, u16be(1), infe)

    // iloc v1: offset 8B・length 4B・base なし・construction u16・extent 1..2 個
    val itemBytes = if (constructionMethod == 1) exifPayload else null
    val idat = if (itemBytes != null) box("idat", itemBytes) else ByteArray(0)
    val mdatHeader = if (largenessMdat) 16L else 8L
    // mdat は meta の後ろに置く → 実体位置は ftyp+meta+header で決まる（下に再計算）
    val extentSplit = if (splitExtents) exifPayload.size / 2 else exifPayload.size

    fun ilocBytes(mdatPayloadPos: Long): ByteArray {
        val base = if (constructionMethod == 1) 0L else mdatPayloadPos
        val extents =
            if (splitExtents) {
                listOf(0L to extentSplit.toLong(), extentSplit.toLong() to (exifPayload.size - extentSplit).toLong())
            } else {
                listOf(0L to exifPayload.size.toLong())
            }
        val item =
            u16be(1) + // item_ID（v1 は u16）
                u16be(constructionMethod) + u16be(0) + // construction・data_reference_index
                u16be(extents.size) +
                concatBytes(extents.map { (off, len) -> u64be(base + off) + u32be(len) })
        // sizes: (offset_size<<4|length_size) + base(+index/resv)。extent は 8B offset + 4B length
        val sizes = if (appleTwoByteSizes) byteArrayOf(0x84.toByte(), 0) else byteArrayOf(0x84.toByte(), 0, 0)
        return fullbox("iloc", 1, sizes, u16be(1), item)
    }

    val metaWithoutIloc = box("meta", byteArrayOf(0, 0, 0, 0), iinf)
    // meta のサイズは iloc に書き込むオフセットへ効くので、長さ固定のため 2 段構え:
    // iloc の extent 数・サイズは mdatPayloadPos の値に依存しない（BE 8+4 の固定幅）→ 1 回で決まる
    val metaSizeGuess = metaWithoutIloc.size + ilocBytes(0).size
    val mdatPayloadPos = ftyp.size + metaSizeGuess + mdatHeader
    val meta = box("meta", byteArrayOf(0, 0, 0, 0), iinf, ilocBytes(mdatPayloadPos))
    check(meta.size == metaSizeGuess) { "fixture の iloc がオフセット計算と不一致" }

    val mdat =
        if (constructionMethod == 1) {
            ByteArray(0)
        } else {
            val header =
                if (largenessMdat) {
                    u32be(1) + "mdat".encodeToByteArray() + u64be((16 + exifPayload.size).toLong())
                } else {
                    u32be((8 + exifPayload.size).toLong()) + "mdat".encodeToByteArray()
                }
            header + exifPayload
        }
    return concatBytes(listOf(ftyp, meta, idat, mdat).filter { it.isNotEmpty() })
}
