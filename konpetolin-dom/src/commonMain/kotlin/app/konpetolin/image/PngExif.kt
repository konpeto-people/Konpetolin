package app.konpetolin.image

/*
 * PNG の `eXIf` chunk のwalk・抽出・注入（P17）。
 *
 * chunk 構造は [length u32BE][type 4][data][CRC u32BE]（length は data のみ、
 * CRC は type+data にかかる）。読みは lenient（CRC 検証なし・仕様外 chunk も素通り）、
 * 書きは正しい CRC を載せる（`Crc32.kt`）。注入位置は **IHDR の直後**（仕様の推奨で
 * 実環境もここを読む）。既存 `eXIf` は除去して 1 個に揃える。
 */

/** PNG シグネチャ 8 バイト */
private val PNG_MAGIC = listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

/** chunk 種別の位置（先頭から）と data 開始のオフセット */
private const val PNG_CHUNK_TYPE_AT = 4
private const val PNG_CHUNK_DATA_AT = 8

/**
 * PNG バイト列から EXIF TIFF（`eXIf` chunk の data）を切り出す。
 *
 * @return `eXIf` が無い・chunk walk が IEND 到達前に壊れていたら null
 */
internal fun findPngExifTiff(
    png: ByteArray,
): ByteArray? {
    if (!png.startsWithBytes(PNG_MAGIC)) return null
    var pos = PNG_MAGIC.size
    while (true) {
        val box = nextPngChunk(png, pos) ?: return null
        if (box.type == "eXIf" && box.dataEnd.toLong() <= png.size) {
            return png.copyOfRange(box.dataStart, box.dataEnd)
        }
        if (box.type == "IEND") return null
        pos = box.end
    }
}

/**
 * IHDR の直後に `eXIf` chunk を挿入する（既存 `eXIf` は除去して 1 個に揃える）。
 *
 * @return IHDR が無い・chunk walk が壊れている PNG なら null（書き込み先の PNG は
 *   canvas `toBlob` 由来を想定するので IEND 欠けも「壊れ」として null にする）
 */
internal fun injectPngExif(
    png: ByteArray,
    tiff: ByteArray,
): ByteArray? {
    if (!png.startsWithBytes(PNG_MAGIC)) return null
    val parts = ArrayList<ByteArray>()
    parts.add(png.copyOfRange(0, PNG_MAGIC.size))
    var pos = PNG_MAGIC.size
    var sawIhdr = false
    var inserted = false
    while (true) {
        val box = nextPngChunk(png, pos) ?: return null
        if (box.type == "IHDR") sawIhdr = true
        if (box.type != "eXIf") {
            parts.add(png.copyOfRange(box.start, box.end))
            if (sawIhdr && !inserted) {
                parts.add(pngChunkBytes("eXIf", tiff))
                inserted = true
            }
        }
        if (box.type == "IEND") break
        pos = box.end
    }
    if (!inserted) return null
    return concatBytes(parts)
}

private class PngChunk(
    val type: String,
    val start: Int,
    val dataStart: Int,
    val dataEnd: Int,
    val end: Int,
)

/** chunk 1 個分の範囲を読む（length 不整合・配列外なら null＝walk 終了） */
private fun nextPngChunk(
    png: ByteArray,
    pos: Int,
): PngChunk? {
    if (pos + PNG_CHUNK_DATA_AT > png.size) return null
    val len = png.u32At(pos, bigEndian = true)
    if (len < 0 || len > Int.MAX_VALUE - 8) return null
    val type = png.ascii4(pos + PNG_CHUNK_TYPE_AT)
    val dataStart = pos + PNG_CHUNK_DATA_AT
    val dataEnd = dataStart + len.toInt()
    val end = dataEnd + 4
    if (end > png.size) return null
    return PngChunk(type, pos, dataStart, dataEnd, end)
}

/** [length][type][data][CRC] の chunk バイト列を作る（注入・テスト fixture 共通） */
internal fun pngChunkBytes(
    type: String,
    data: ByteArray,
): ByteArray {
    require(type.length == 4)
    val body = ByteArray(4 + data.size).also { b ->
        type.forEachIndexed { i, c -> b[i] = c.code.toByte() }
        data.copyInto(b, 4)
    }
    val crc = crc32(body, 0, body.size)
    val out = ArrayList<Byte>(8 + data.size)
    out.appendU32(data.size.toLong(), bigEndian = true)
    body.forEach { out.add(it) }
    out.appendU32(crc, bigEndian = true)
    return out.toByteArray()
}
