package app.konpetolin.image

/*
 * JPEG の APP1 `Exif\0\0` のwalk・抽出・注入（P17）。
 *
 * walk はマーカー境界を守る: 0xFF + コード、長さ 2 バイトはセグメント長に**自身も含む**。
 * standalone（0x01・0xD0–0xD9）は長さなしで素通り、**SOS（0xDA）から先はエントロピー
 * データなので読まない**（APP1 はヘッダにしか置けない約束）。scan が破損で途切れても、
 * それまでに発見した APP1 までなら除去安全（SOS より前に実在が確定している）なので、
 * 注入自体は決行する＝plan §7「除去せず前面挿入」の保守的運用。
 */

/** SOI（Start Of Image）は `Exif.kt` の `JPEG_MAGIC`。APP1 ペイロード先頭の EXIF 標識 */
private val EXIF_HEADER = byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0)

/**
 * JPEG バイト列から EXIF TIFF を切り出す（先頭の `Exif\0\0` APP1）。
 *
 * @return APP1 が無い・scan が APP1 到達前に破損なら null
 */
internal fun findJpegExifTiff(
    jpeg: ByteArray,
): ByteArray? =
    scanJpegApp1(jpeg).firstTiff

/**
 * SOI の直後に APP1（`Exif\0\0` + TIFF）を挿入する。
 *
 * 既存の `Exif\0\0` APP1 は**先に除去**してから挿入（二重 EXIF を残さない）。
 * scan が途切れて見つけられた APP1 が一部でも、見つけた分は除去してよい
 * （SOS より前に実在が確定したセグメントだけを削る）。
 *
 * @return APP1 に収まらない巨大 TIFF（65533 バイト超）なら null
 */
internal fun injectJpegExif(
    jpeg: ByteArray,
    tiff: ByteArray,
): ByteArray? {
    if (!jpeg.startsWithBytes(JPEG_MAGIC)) return null
    val payloadSize = tiff.size + 6
    if (payloadSize + 2 > 0xFFFF) return null

    val scan = scanJpegApp1(jpeg)
    val app1 = ArrayList<Byte>(payloadSize + 4)
    app1.add(0xFF.toByte())
    app1.add(0xE1.toByte())
    app1.appendU16(payloadSize + 2, bigEndian = true)
    EXIF_HEADER.forEach { app1.add(it) }
    tiff.forEach { app1.add(it) }

    // SOI（2 バイト）+ 新 APP1 + 残り（既知の旧 APP1 範囲を除去）
    val rest = ArrayList<Byte>(jpeg.size)
    var i = 2
    while (i < jpeg.size) {
        val drop = scan.dropRanges.firstOrNull { range -> range.first == i.toLong() }
        if (drop != null) {
            i = drop.last.toInt()
            continue
        }
        rest.add(jpeg[i])
        i++
    }
    return concatBytes(listOf(jpeg.copyOfRange(0, 2), app1.toByteArray(), rest.toByteArray()))
}

private class JpegScan(
    val firstTiff: ByteArray?,
    /** 除去対象の APP1 `Exif\0\0` セグメント範囲（marker 先頭〜セグメント末・exclusive） */
    val dropRanges: List<LongRange>,
)

/**
 * マーカー表を辿る。破損（0xFF でない位置・長さ不足）で走査終了し、
 * それまでに発見したものだけ返す（例外は出さない）。
 */
private fun scanJpegApp1(
    jpeg: ByteArray,
): JpegScan {
    if (!jpeg.startsWithBytes(JPEG_MAGIC)) return JpegScan(null, emptyList())
    var i = 2
    var firstTiff: ByteArray? = null
    val drops = ArrayList<LongRange>()
    while (i + 1 < jpeg.size) {
        if (jpeg.u8At(i) != 0xFF) return JpegScan(firstTiff, drops)
        // fill byte（0xFF の並び）を飛ばしてマーカーコードへ
        var j = i + 1
        while (j < jpeg.size && jpeg.u8At(j) == 0xFF) {
            j++
        }
        if (j >= jpeg.size) return JpegScan(firstTiff, drops)
        val code = jpeg.u8At(j)
        if (code == 0x01 || code in 0xD0..0xD9) {
            i = j + 1
            if (code == 0xD9) return JpegScan(firstTiff, drops) // EOI: 構造の終わり
            continue
        }
        if (code == 0xDA) return JpegScan(firstTiff, drops) // SOS: ここから先は圧縮データ
        if (i + 4 > jpeg.size) return JpegScan(firstTiff, drops)
        val len = jpeg.u16At(i + 2, bigEndian = true)
        if (len < 2) return JpegScan(firstTiff, drops)
        // セグメントは [FF@i][code][len 2B][payload…]（長さは len 2 バイト自身を含む）
        val segStart = i.toLong()
        val segEnd = i.toLong() + 2 + len // exclusive
        if (segEnd > jpeg.size) return JpegScan(firstTiff, drops)
        val payloadStart = i + 4
        // len 2 バイトはマーカー直後（i+2..i+4）で payload の外。payload は [i+4, segEnd)
        val payloadEnd = segEnd.toInt()
        if (code == 0xE1 && payloadEnd - payloadStart >= 8 && isExifHeader(jpeg, payloadStart)) {
            drops.add(segStart until segEnd)
            if (firstTiff == null) {
                firstTiff = jpeg.copyOfRange(payloadStart + 6, payloadEnd)
            }
        }
        i = segEnd.toInt()
    }
    return JpegScan(firstTiff, drops)
}

/** APP1 ペイロード先頭の `Exif\u0000\u0000`（注入と同一の `EXIF_HEADER` を照合。XMP 等の他 APP1 との区別） */
private fun isExifHeader(
    jpeg: ByteArray,
    index: Int,
): Boolean =
    EXIF_HEADER.indices.all { i -> jpeg.u8At(index + i) == EXIF_HEADER[i].toInt() and 0xFF }
