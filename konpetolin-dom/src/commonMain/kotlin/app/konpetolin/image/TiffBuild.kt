package app.konpetolin.image

/*
 * 最小 TIFF ビルダー（P17・Issue #13 §3）。
 *
 * 載せるのは **IFD0 のポインタ 2 個（ExifIFD `0x8769` / GPS IFD `0x8825`）と
 * ExifIFD の DateTimeOriginal（`0x9003`）と GPS IFD の Ref+RATIONAL のみ**。
 * サームネイル・Software・Orientation は意図的に載せない（載せる用務が無い・
 * Orientation を入れると canvas 出力で二重適用バグになる＝plan §0）。
 *
 * public API は little-endian 固定。`bigEndian` 引数はテスト（BE パーサ検証）専用。
 */

/** 秒の RATIONAL 分解精度（1/1000 秒。度への往復誤差は 3e-7° ≒ 3cm で実用上無損） */
private const val SEC_SCALE = 1000L

/**
 * ExifMeta から TIFF バイト列を組み立てる。
 *
 * @param bigEndian `false` で `II`（little-endian・既定）。`true` はテスト専用
 * @return 書く内容が 1 つも無い（日時も緯度も経度も null）なら null。
 *   緯度・経度は片方だけでも GPS IFD に載る（Ref が対の必須要件は個数で担保）。
 *   `dateTimeOriginal` が ASCII 印刷範囲超・19 字超（EXIF の "YYYY:MM:DD HH:MM:SS"
 *   の形から外れる）なら**ビルド全体を null**（黙って日時だけ落とさない）
 */
internal fun buildTiff(
    meta: ExifMeta,
    bigEndian: Boolean,
): ByteArray? {
    val dateTime = meta.dateTimeOriginal?.takeIf { it.isNotBlank() }
    val lat = meta.latitude?.takeIf { it.isFinite() }
    val lon = meta.longitude?.takeIf { it.isFinite() }
    if (dateTime == null && lat == null && lon == null) return null

    val gpsEntryCount = (if (lat != null) 2 else 0) + (if (lon != null) 2 else 0)
    val ifd0EntryCount = (if (dateTime != null) 1 else 0) + (if (gpsEntryCount > 0) 1 else 0)

    // ---- 1) 各ブロックの先読みレイアウト（IFD エントリが後方参照を持つため先に確定させる）
    val dateTimeBytes = dateTime?.let { s -> asciiDateTimeBytes(s) ?: return null }
    var p = 8 + 2 + 12 * ifd0EntryCount + 4
    val dateTimePtr = if (dateTimeBytes != null) p else -1
    dateTimeBytes?.let { p += it.size }
    val exifIfdPtr = if (dateTimeBytes != null) p else -1
    if (dateTimeBytes != null) p += 2 + 12 + 4
    val latRefPtr = if (lat != null) p else -1
    if (lat != null) p += 2
    val lonRefPtr = if (lon != null) p else -1
    if (lon != null) p += 2
    val latRatPtr = if (lat != null) p else -1
    if (lat != null) p += 24
    val lonRatPtr = if (lon != null) p else -1
    if (lon != null) p += 24
    val gpsIfdPtr = if (gpsEntryCount > 0) p else -1

    // ---- 2) 同上順どおりに書き出す（順をずらしたらオフセットが全部ずれる）
    val buf = ArrayList<Byte>(p + 64)
    buf.appendAscii(if (bigEndian) "MM" else "II", nulTerminate = false)
    buf.appendU16(42, bigEndian)
    buf.appendU32(8, bigEndian) // IFD0 はヘッダ直後固定

    buf.appendU16(ifd0EntryCount, bigEndian)
    if (exifIfdPtr >= 0) buf.appendIfdEntry(0x8769, type = 4, count = 1, valueOrOffset = exifIfdPtr, bigEndian)
    if (gpsIfdPtr >= 0) buf.appendIfdEntry(0x8825, type = 4, count = 1, valueOrOffset = gpsIfdPtr, bigEndian)
    buf.appendU32(0, bigEndian) // 次 IFD なし

    dateTimeBytes?.let { it.forEach { b -> buf.add(b) } }
    if (exifIfdPtr >= 0 && dateTimeBytes != null) {
        buf.appendU16(1, bigEndian)
        buf.appendIfdEntry(0x9003, type = 2, count = dateTimeBytes.size.toLong(), valueOrOffset = dateTimePtr, bigEndian)
        buf.appendU32(0, bigEndian)
    }
    lat?.let { buf.appendAscii(if (it < 0.0) "S" else "N", nulTerminate = true) }
    lon?.let { buf.appendAscii(if (it < 0.0) "W" else "E", nulTerminate = true) }
    lat?.let { buf.appendDegrees(it, bigEndian) }
    lon?.let { buf.appendDegrees(it, bigEndian) }
    if (gpsIfdPtr >= 0) {
        buf.appendU16(gpsEntryCount, bigEndian)
        if (lat != null) {
            buf.appendIfdEntry(0x0001, type = 2, count = 2, valueOrOffset = asciiInlineValue(latRefString(lat), bigEndian), bigEndian)
            buf.appendIfdEntry(0x0002, type = 5, count = 3, valueOrOffset = latRatPtr, bigEndian)
        }
        if (lon != null) {
            buf.appendIfdEntry(0x0003, type = 2, count = 2, valueOrOffset = asciiInlineValue(lonRefString(lon), bigEndian), bigEndian)
            buf.appendIfdEntry(0x0004, type = 5, count = 3, valueOrOffset = lonRatPtr, bigEndian)
        }
        buf.appendU32(0, bigEndian)
    }
    return buf.toByteArray()
}

/** IFD エントリ 12 バイト（tag/type/count/値-or-オフセット）をそのまま追記 */
private fun MutableList<Byte>.appendIfdEntry(
    tag: Int,
    type: Int,
    count: Long,
    valueOrOffset: Int,
    bigEndian: Boolean,
) {
    appendU16(tag, bigEndian)
    appendU16(type, bigEndian)
    appendU32(count, bigEndian)
    appendU32(valueOrOffset.toLong() and 0xFFFF_FFFFL, bigEndian)
}

/**
 * 4 バイト inline に収まる ascii（GPS の Ref "N\0" 等）を「値として書く 32bit 数」に直す。
 *
 * TIFF の inline 値は「生のバイト列がそのまま載る」ので、LE では 1 文字目を下位バイトに、
 * BE では上位バイトに置くと byte pattern が一致する。
 */
private fun asciiInlineValue(
    text: String,
    bigEndian: Boolean,
): Int {
    val bytes = text.encodeToByteArray()
    val b0 = if (bytes.isNotEmpty()) bytes[0].toInt() and 0xFF else 0
    val b1 = if (bytes.size >= 2) bytes[1].toInt() and 0xFF else 0
    return if (bigEndian) (b0 shl 24) or (b1 shl 16) else b0 or (b1 shl 8)
}

private fun latRefString(
    latitude: Double,
): String =
    if (latitude < 0.0) "S" else "N"

private fun lonRefString(
    longitude: Double,
): String =
    if (longitude < 0.0) "W" else "E"

/** 1 角法 → 度/分/秒 RATIONAL×3（符号は Ref が持つので絶対値で分解する） */
private fun MutableList<Byte>.appendDegrees(
    degrees: Double,
    bigEndian: Boolean,
) {
    val abs = kotlin.math.abs(degrees)
    val deg = abs.toLong()
    val minFloat = (abs - deg) * 60.0
    val min = minFloat.toLong()
    val secMilli = ((minFloat - min) * 60.0 * SEC_SCALE).toLong()
    appendU32(deg, bigEndian)
    appendU32(1, bigEndian)
    appendU32(min, bigEndian)
    appendU32(1, bigEndian)
    appendU32(secMilli, bigEndian)
    appendU32(SEC_SCALE, bigEndian)
}

/**
 * EXIF DateTime の ascii バイト（NUL 終端付き）を作る。
 *
 * @return ASCII 印字範囲（0x20..0x7E）と 19 字超のいずれかに掛かったら null
 *   （実機の写真日時 "YYYY:MM:DD HH:MM:SS" は 19 字。NUL 終端で 20 バイト）
 */
private fun asciiDateTimeBytes(
    text: String,
): ByteArray? {
    if (text.length > 19) return null
    val codes = text.map { it.code }
    if (codes.any { it < 0x20 || it > 0x7E }) return null
    return ByteArray(text.length + 1).also { out ->
        text.forEachIndexed { i, c -> out[i] = c.code.toByte() }
    }
}
