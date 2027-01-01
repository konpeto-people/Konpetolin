package app.konpetolin.image

/*
 * CRC32（PNG の `eXIf` chunk 注入に必要・P17）。
 *
 * kotlin 共通標準ライブラリに `java.util.zip.CRC32` は無い（JVM 専用）ので、
 * PNG/zlib と同型の table 引き実装を添える。多項式は反転形式 `0xEDB88320`。
 * 正しさは既知ベクタ（`"123456789"` → `0xCBF43926`）でテストに固定する。
 */

/** table は最初の使用時に 1 回だけ組む（256 エントリ・純計算） */
private val CRC_TABLE: IntArray by lazy {
    IntArray(256) { i ->
        var c = i
        repeat(8) {
            c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1
        }
        c
    }
}

/**
 * PNG chunk の末尾に載る CRC32（**chunk type と data の両方**にかかる。length は対象外）。
 *
 * @param from 開始 index（inclusive）
 * @param to 終了 index（exclusive）
 * @return 符号なし 32bit を Long に退避したもの（書き出し時は下位 4 バイト）
 */
internal fun crc32(
    bytes: ByteArray,
    from: Int,
    to: Int,
): Long {
    var crc = -1 // 0xFFFFFFFF（Int として）
    for (i in from until to) {
        crc = (crc ushr 8) xor CRC_TABLE[(crc xor bytes[i].toInt()) and 0xFF]
    }
    return (crc xor -1).toLong() and 0xFFFFFFFFL
}
