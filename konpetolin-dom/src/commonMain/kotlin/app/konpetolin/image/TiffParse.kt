package app.konpetolin.image

/*
 * TIFF パーサー（**心臓部・全形式共通・P17**）。
 *
 * JPEG の APP1 / PNG の `eXIf` / HEIF の Exif item から切り出した TIFF を、
 * 形式共通でここに通す。辿る先は IFD0 → ExifIFD（ポインタ `0x8769`）の
 * DateTimeOriginal（`0x9003`）と GPS IFD（ポインタ `0x8825`）の Ref+RATIONAL だけ。
 * 壊れたバイトは**例外でなく null**（Issue #13 §3・範囲検査は全読みで怠らない）。
 *
 * 仕様上の全タグには意図的に応えない（Software・Thumbnail・Orientation 等を読まない）。
 * Orientation を読まないのは「向きはブラウザ委譲」の方針と同じ判断（plan §0）。
 */

/** EXIF サブ IFD へのポインタ（IFD0 のタグ） */
private const val TAG_EXIF_IFD = 0x8769

/** GPS サブ IFD へのポインタ（IFD0 のタグ） */
private const val TAG_GPS_IFD = 0x8825

/** DateTimeOriginal（ExifIFD のタグ・ascii "YYYY:MM:DD HH:MM:SS"） */
private const val TAG_DATE_TIME_ORIGINAL = 0x9003

// GPS IFD のタグ（Ref=ascii "N/S"・位置=RATIONAL×3〔度/分/秒〕）
private const val TAG_GPS_LAT_REF = 0x0001
private const val TAG_GPS_LAT = 0x0002
private const val TAG_GPS_LON_REF = 0x0003
private const val TAG_GPS_LON = 0x0004

/** 1 エントリ（12 バイトレコード）の位置と型情報。値の読みは必要になってから行う */
private class IfdEntry(
    val entryStart: Int,
    val tag: Int,
    val type: Int,
    val count: Long,
)

/** GPS IFD から読めた座標の欠片（緯度だけ・経度だけの壊れ方も許す） */
private class GpsParts(
    val latitude: Double?,
    val longitude: Double?,
)

/**
 * TIFF バイト列から撮影日時と GPS を読む（plan §2 `TiffParse.kt`）。
 *
 * @return 日時・GPS が 1 つも読めなければ null。**magic 違い・切れ・オフセット
 *   範囲外などの壊れも全部 null**（例外を外に出さない。入口の `parseExif` 側でも
 *   `runCatching` で保険を掛けるが、ここ自体が境界検査で null を返す設計）
 */
internal fun parseTiffExif(
    tiff: ByteArray,
): ExifMeta? {
    if (tiff.size < 8) return null
    val bigEndian =
        when {
            tiff.u8At(0) == 0x4D && tiff.u8At(1) == 0x4D -> true
            tiff.u8At(0) == 0x49 && tiff.u8At(1) == 0x49 -> false
            else -> return null
        }
    if (tiff.u16At(2, bigEndian) != 42) return null
    val ifd0 = tiff.u32At(4, bigEndian)
    val entries = readIfd(tiff, bigEndian, ifd0) ?: return null

    val dateTimeOriginal =
        findEntry(entries, TAG_EXIF_IFD)
            ?.let { readPointer(tiff, bigEndian, it) }
            ?.let { readIfd(tiff, bigEndian, it) }
            ?.let { findEntry(it, TAG_DATE_TIME_ORIGINAL) }
            ?.let { readAscii(tiff, bigEndian, it) }
            ?.takeIf { it.isNotBlank() }

    val gps =
        findEntry(entries, TAG_GPS_IFD)
            ?.let { readPointer(tiff, bigEndian, it) }
            ?.let { readGps(tiff, bigEndian, it) }

    if (dateTimeOriginal == null && gps == null) return null
    return ExifMeta(
        dateTimeOriginal = dateTimeOriginal,
        latitude = gps?.latitude,
        longitude = gps?.longitude,
    )
}

/**
 * IFD（Directory）を walk してエントリ一覧を出す。次 IFD オフセットは読まない
 * （本家の ExifIFD/GPS IFD は常に単一 IFD・末尾 0 なので辿る用務が無い）。
 *
 * @return オフセットが常識外（先頭 8 バイトより前・配列外）・レコード数が 2048 を
 *   超える・テーブルが配列に収まらないなら null
 */
private fun readIfd(
    tiff: ByteArray,
    bigEndian: Boolean,
    offset: Long,
): List<IfdEntry>? {
    if (offset < 8 || offset + 2 > tiff.size) return null
    val count = tiff.u16At(offset.toInt(), bigEndian)
    if (count > 2048) return null
    val tableEnd = offset + 2 + count.toLong() * 12 + 4
    if (tableEnd > tiff.size) return null
    val out = ArrayList<IfdEntry>(count)
    for (i in 0 until count) {
        val start = (offset + 2 + i.toLong() * 12).toInt()
        val type = tiff.u16At(start + 2, bigEndian)
        val n = tiff.u32At(start + 4, bigEndian)
        if (n < 0 || n > tiff.size.toLong()) return null
        out.add(IfdEntry(start, tiff.u16At(start, bigEndian), type, n))
    }
    return out
}

private fun findEntry(
    entries: List<IfdEntry>,
    tag: Int,
): IfdEntry? =
    entries.firstOrNull { it.tag == tag }

/** ポインタ系タグ（LONG/SHORT の単一値）を符号なし Long で読む */
private fun readPointer(
    tiff: ByteArray,
    bigEndian: Boolean,
    e: IfdEntry,
): Long? {
    if (e.count != 1L) return null
    return when (e.type) {
        4 -> valueStart(tiff, bigEndian, e)?.let { tiff.u32At(it, bigEndian) }
        3 -> valueStart(tiff, bigEndian, e)?.let { tiff.u16At(it, bigEndian).toLong() }
        else -> null
    }
}

/** ascii 値を読む（末尾 NUL と空白を落とす。inline/オフセットの切り替えは [valueStart]） */
private fun readAscii(
    tiff: ByteArray,
    bigEndian: Boolean,
    e: IfdEntry,
): String? {
    if (e.type != 2) return null
    val start = valueStart(tiff, bigEndian, e) ?: return null
    val end = start + e.count.toInt()
    if (end > tiff.size) return null
    return tiff.decodeToString(start, end, throwOnInvalidSequence = false).trim('\u0000', ' ')
}

/** RATIONAL×3（度/分/秒）を 3 つの Double で読む。0 除算（分母 0）は null */
private fun readRationals3(
    tiff: ByteArray,
    bigEndian: Boolean,
    e: IfdEntry,
): List<Double>? {
    if (e.type != 5 && e.type != 10) return null
    if (e.count != 3L) return null
    val start = valueStart(tiff, bigEndian, e) ?: return null
    if (start + 24 > tiff.size) return null
    return (0 until 3).map { i ->
        val num = readInt32(tiff, bigEndian, start + i * 8, signed = e.type == 10)
        val den = readInt32(tiff, bigEndian, start + i * 8 + 4, signed = e.type == 10)
        if (den == 0L) return null
        num.toDouble() / den.toDouble()
    }
}

private fun readInt32(
    tiff: ByteArray,
    bigEndian: Boolean,
    at: Int,
    signed: Boolean,
): Long {
    val v = tiff.u32At(at, bigEndian)
    return if (signed && v >= 0x8000_0000L) v - 0x1_0000_0000L else v
}

/**
 * 値の実体位置（inline なら エントリ+8、でなければ値オフセット）。
 * 「型サイズ×個数 <= 4 バイトなら inline」が TIFF の約束。範囲外のオフセットは null。
 */
private fun valueStart(
    tiff: ByteArray,
    bigEndian: Boolean,
    e: IfdEntry,
): Int? {
    val size = typeSize(e.type) ?: return null
    val byteSize = e.count * size
    if (byteSize > Int.MAX_VALUE) return null
    val start =
        if (byteSize <= 4) {
            e.entryStart + 8
        } else {
            if (e.entryStart + 12 > tiff.size) return null
            tiff.u32At(e.entryStart + 8, bigEndian).toInt()
        }
    if (start < 0 || start + byteSize.toInt() > tiff.size) return null
    return start
}

private fun typeSize(
    type: Int,
): Int? =
    when (type) {
        1, 2, 6, 7 -> 1
        3, 8 -> 2
        4, 9 -> 4
        5, 10 -> 8
        else -> null
    }

/** GPS IFD を辿って緯度・経度を出す（Ref が無い/未知は N・E 扱い・spec 既定） */
private fun readGps(
    tiff: ByteArray,
    bigEndian: Boolean,
    gpsPtr: Long,
): GpsParts? {
    if (gpsPtr < 8) return null
    val entries = readIfd(tiff, bigEndian, gpsPtr) ?: return null
    val lat = readDegrees(tiff, bigEndian, entries, TAG_GPS_LAT, TAG_GPS_LAT_REF, 'S')
    val lon = readDegrees(tiff, bigEndian, entries, TAG_GPS_LON, TAG_GPS_LON_REF, 'W')
    if (lat == null && lon == null) return null
    return GpsParts(lat, lon)
}

/** RATIONAL×3 を 1 角法（度）に直し、Ref が反転文字なら符号を倒す */
private fun readDegrees(
    tiff: ByteArray,
    bigEndian: Boolean,
    entries: List<IfdEntry>,
    valueTag: Int,
    refTag: Int,
    negativeRef: Char,
): Double? {
    val parts =
        findEntry(entries, valueTag)
            ?.let { readRationals3(tiff, bigEndian, it) }
            ?: return null
    if (parts.size != 3) return null
    val degrees = parts[0] + parts[1] / 60.0 + parts[2] / 3600.0
    val ref = findEntry(entries, refTag)?.let { readAscii(tiff, bigEndian, it) } ?: return degrees
    return if (ref.contains(negativeRef)) -degrees else degrees
}
