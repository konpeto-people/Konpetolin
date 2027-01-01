package app.konpetolin.image

/*
 * バイト列の読み書きの最小部品（`image` package 専用・internal・P17）。
 *
 * TIFF は endianness が二通り（`II`/`MM`）、JPEG/PNG/HEIF は全部 big-endian なので、
 * 読み側は `bigEndian` 引数で一本化する。書き側はビルダーが `MutableList<Byte>` に
 * 追記していく（生成する TIFF は数百バイトなので写しコストは問題にしない）。
 */

/** 符号なし 1 バイト。範囲外は IndexOutOfBoundsException（呼び出し側の境界検査を信頼する段） */
internal fun ByteArray.u8At(
    index: Int,
): Int =
    this[index].toInt() and 0xFF

/**
 * 符号なし 16bit 読み。
 *
 * @param bigEndian TIFF が `MM` のとき true、`II` のとき false。JPEG/PNG/HEIF は true
 */
internal fun ByteArray.u16At(
    index: Int,
    bigEndian: Boolean,
): Int =
    if (bigEndian) {
        (u8At(index) shl 8) or u8At(index + 1)
    } else {
        u8At(index) or (u8At(index + 1) shl 8)
    }

/**
 * 符号なし 32bit 読み（TIFF のオフセット・PNG の chunk length・HEIF の box size など）。
 * 符号拡張しないので 2 GiB 超も正しく Long に出る。
 */
internal fun ByteArray.u32At(
    index: Int,
    bigEndian: Boolean,
): Long =
    if (bigEndian) {
        (u16At(index, true).toLong() shl 16) or u16At(index + 2, true).toLong()
    } else {
        // LE は下位ワードが先。先頭ワードを shl すると語順が逆になる（実測バグ・P17）
        u16At(index, false).toLong() or (u16At(index + 2, false).toLong() shl 16)
    }

/** 符号なし n バイト big-endian 読み（HEIF の largeness/extent・1..8 バイト） */
internal fun ByteArray.uNAt(
    index: Int,
    byteCount: Int,
): Long {
    require(byteCount in 1..8)
    var v = 0L
    for (i in 0 until byteCount) {
        v = (v shl 8) or u8At(index + i).toLong()
    }
    return v
}

/** ascii 4 バイト読み（HEIF の box type・PNG の chunk type 照合用） */
internal fun ByteArray.ascii4(
    index: Int,
): String =
    buildString(4) {
        for (i in 0 until 4) {
            append(u8At(index + i).toChar())
        }
    }

/** 先頭が指定バイト列で始まるか（magic 判定・範囲外なら false） */
internal fun ByteArray.startsWithBytes(
    prefix: List<Int>,
): Boolean {
    if (size < prefix.size) return false
    return prefix.indices.all { u8At(it) == prefix[it] }
}

/** NUL 終端 ascii の追記（TIFF の Ref 値 `"N\0"` など） */
internal fun MutableList<Byte>.appendAscii(
    text: String,
    nulTerminate: Boolean,
) {
    for (c in text) {
        add(c.code.toByte())
    }
    if (nulTerminate) add(0)
}

/** 16bit 追記（endian 指定） */
internal fun MutableList<Byte>.appendU16(
    value: Int,
    bigEndian: Boolean,
) {
    val hi = (value ushr 8) and 0xFF
    val lo = value and 0xFF
    if (bigEndian) {
        add(hi.toByte())
        add(lo.toByte())
    } else {
        add(lo.toByte())
        add(hi.toByte())
    }
}

/** 32bit 追記（endian 指定） */
internal fun MutableList<Byte>.appendU32(
    value: Long,
    bigEndian: Boolean,
) {
    val b0 = ((value ushr 24) and 0xFF).toInt()
    val b1 = ((value ushr 16) and 0xFF).toInt()
    val b2 = ((value ushr 8) and 0xFF).toInt()
    val b3 = (value and 0xFF).toInt()
    if (bigEndian) {
        add(b0.toByte())
        add(b1.toByte())
        add(b2.toByte())
        add(b3.toByte())
    } else {
        add(b3.toByte())
        add(b2.toByte())
        add(b1.toByte())
        add(b0.toByte())
    }
}

/** 複数バイト列の連結（コンテナの組み立て用・小さい前提） */
internal fun concatBytes(
    parts: List<ByteArray>,
): ByteArray {
    val out = ByteArray(parts.sumOf { it.size })
    var pos = 0
    for (part in parts) {
        part.copyInto(out, pos)
        pos += part.size
    }
    return out
}
