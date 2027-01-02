package app.konpetolin.icon

import java.awt.image.BufferedImage

/**
 * EXIF Orientation（タグ `0x0112`）を**読んで向ける**部品（Issue #19-③）。
 *
 * ImageIO は EXIF の向きメタを無視してデコードするため、「スマホから出てきた JPEG をそのまま
 * 貼る」入口では焼きアイコンが回転したままになる。ここで APP1（JPEG）/ eXIf チャンク（PNG）を
 * 純 Kotlin で読み、回転・反転をピクセル写像で適用する。
 *
 * P17 の注入側（`doc/plan-p17-exif-meta.md` §0「注入 EXIF に Orientation を焼かない」）とは
 * **逆方向**（ここでは読む・向ける）で、ブラウザ委譲の境界とも衝突しない。
 */
object ExifOrientation {
    /** IFD0 のエントリタグ番号（`0x0112`）。値として Orientation コード 1..8 を持つ（2=左右反転〜8=反時計 90°、[apply] 参照） */
    private const val TAG_ORIENTATION = 0x0112

    /**
     * 画像バイト列から EXIF Orientation（1..8）を読む。
     *
     * JPEG は APP1「Exif\0\0」ブロック、PNG は eXIf チャンクの中身（TIFF）を見て、IFD0 の
     * Orientation SHORT を返す。**非対応形式・EXIF 無し・壊れはすべて null**（向き不明として
     * 描画はそのまま走らせる。読み取り失敗でビルドを落とさない・P17 と同じ作法）。
     * サムネイル側 IFD1 の Orientation は仕様上ここには載らないため IFD0 だけを見る。
     *
     * @param bytes 元画像ファイルの全バイト（ImageIO のデコード結果とは別に渡す）
     * @return Orientation 1..8。読めなければ null
     */
    fun parse(bytes: ByteArray): Int? =
        runCatching { tiffBlock(bytes)?.let(::readOrientation) }
            .fold(
                onSuccess = { it },
                onFailure = { null }, // 壊れたメタは「無し」と同じ（アイコン描画は本体ピクセルの仕事）
            )

    /**
     * Orientation コード（6=時計 90°回す・8=反時計 90°・5/7=対角反転 など）をピクセル写像で
     * 適用した**新しい画像**を返す（表示向きに「直す」方向・chromium/Android の通説に揃える）。
     *
     * @param src 元画像（ImageIO のデコード結果）
     * @param code [parse] の戻り値。1 や範囲外は写像不要として **src をそのまま返す**
     * @return 向きを直した画像（5..8 は幅と高さが入れ替わる・ARGB へ変換）
     */
    fun apply(
        src: BufferedImage,
        code: Int,
    ): BufferedImage {
        if (code !in 2..8) return src
        val (dw, dh) = if (code in 5..8) src.height to src.width else src.width to src.height
        val out = BufferedImage(dw, dh, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until dh) {
            for (x in 0 until dw) {
                val (sx, sy) = srcPoint(code, x, y, src.width, src.height) ?: continue
                out.setRGB(x, y, src.getRGB(sx, sy))
            }
        }
        return out
    }

    /**
     * 向き直後の画像の座標 `(dx, dy)` が、元画像（`w`×`h`）のどの座標から来るかを返す（純写像）。
     *
     * @return 元画像座標。コードが 2..8 の範囲外なら null
     */
    internal fun srcPoint(
        code: Int,
        dx: Int,
        dy: Int,
        w: Int,
        h: Int,
    ): Pair<Int, Int>? =
        when (code) {
            2 -> w - 1 - dx to dy

            // 左右反転
            3 -> w - 1 - dx to h - 1 - dy

            // 180°
            4 -> dx to h - 1 - dy

            // 上下反転
            5 -> dy to dx

            // 左上-右下対角へ反転（転置）
            6 -> dy to h - 1 - dx

            // 時計 90°
            7 -> w - 1 - dy to h - 1 - dx

            // 右上-左下対角へ反転
            8 -> w - 1 - dy to dx

            // 反時計 90°
            else -> null
        }

    /** 画像形式（JPEG APP1 / PNG eXIf）から TIFF ブロックを取り出す。見つからなければ null */
    private fun tiffBlock(bytes: ByteArray): ByteArray? =
        when {
            startsWith(bytes, 0, 0xFF, 0xD8) -> jpegTiff(bytes)
            startsWith(bytes, 0, 0x89, 0x50, 0x4E, 0x47) -> pngTiff(bytes)
            else -> null
        }

    /** JPEG をセグメント歩きして APP1「Exif\0\0」の中の TIFF を返す。SOS までに無ければ null */
    private fun jpegTiff(bytes: ByteArray): ByteArray? {
        var i = 2 // SOI の直後から
        while (i + 4 <= bytes.size) {
            if (bytes[i].toInt() and 0xFF != 0xFF) return null // マーカー境界が崩れたら打ち切り
            val marker = bytes[i + 1].toInt() and 0xFF
            if (marker == 0xFF) { // FF の充填（パディング）は 1 バイト進めて読み直し
                i += 1
                continue
            }
            if (marker == 0xDA) return null // SOS: 以降は圧縮データ
            if (marker == 0x01 || marker in 0xD0..0xD9) { // 長さ無しマーカー（RST・SOI・EOI 等）
                i += 2
                continue
            }
            val len = u16(bytes, i + 2, little = false) // 長さ自身（2 バイト）を含む・big-endian
            if (len < 2 || i + 2 + len > bytes.size) return null
            if (marker == 0xE1 && len >= 14 && startsWith(bytes, i + 4, 0x45, 0x78, 0x69, 0x66, 0x00, 0x00)) {
                return bytes.copyOfRange(i + 10, i + 2 + len) // "Exif\0\0" の直後から
            }
            i += 2 + len
        }
        return null
    }

    /** PNG をチャンク歩きして eXIf チャンクのデータ（TIFF）を返す。IDAT/IEND までに無ければ null */
    private fun pngTiff(bytes: ByteArray): ByteArray? {
        var i = 8 // シグネチャ 8 バイトの直後から
        while (i + 8 <= bytes.size) {
            val len = u32(bytes, i, little = false) // チャンク長は常に big-endian
            if (len < 0) return null
            if (i + 12 + len > bytes.size) return null
            if (asciiEquals(bytes, i + 4, "eXIf")) return bytes.copyOfRange(i + 8, i + 8 + len)
            if (asciiEquals(bytes, i + 4, "IDAT") || asciiEquals(bytes, i + 4, "IEND")) return null // メタは画像データの前に書くもの
            i += 12 + len // len + 型(4) + CRC(4)
        }
        return null
    }

    /** TIFF ブロックの IFD0 を歩いて Orientation SHORT（1..8）を返す。無ければ null */
    private fun readOrientation(tiff: ByteArray): Int? {
        if (tiff.size < 8) return null
        val little = when {
            tiff[0] == 'I'.code.toByte() && tiff[1] == 'I'.code.toByte() -> true
            tiff[0] == 'M'.code.toByte() && tiff[1] == 'M'.code.toByte() -> false
            else -> return null
        }
        if (u16(tiff, 2, little) != 0x2A) return null
        val ifd0 = u32(tiff, 4, little)
        if (ifd0 < 8 || ifd0 + 2 > tiff.size) return null
        val count = u16(tiff, ifd0, little)
        for (k in 0 until count) {
            val e = ifd0 + 2 + 12 * k
            if (e + 12 > tiff.size) return null
            if (u16(tiff, e, little) == TAG_ORIENTATION) {
                // 通常は SHORT（型 3）。希な LONG（型 4）も 4 バイト値として読む
                val raw = when (u16(tiff, e + 2, little)) {
                    3 -> u16(tiff, e + 8, little)
                    4 -> u32(tiff, e + 8, little)
                    else -> return null
                }
                return raw.takeIf { it in 1..8 }
            }
        }
        return null
    }

    private fun startsWith(
        bytes: ByteArray,
        at: Int,
        vararg sig: Int,
    ): Boolean {
        if (at < 0 || bytes.size < at + sig.size) return false
        return sig.withIndex().all { (k, b) -> bytes[at + k].toInt() and 0xFF == b }
    }

    /** 2 バイト整数（endianness 指定。JPEG セグメント長は常に big-endian） */
    private fun u16(
        b: ByteArray,
        at: Int,
        little: Boolean,
    ): Int =
        uint(b, at, 2, little)

    /** 4 バイト整数（endianness 指定。PNG チャンク長は常に big-endian） */
    private fun u32(
        b: ByteArray,
        at: Int,
        little: Boolean,
    ): Int =
        uint(b, at, 4, little)

    /**
     * `at` 位置から `size`（2 または 4）バイトを整数として読む（endianness 分岐の共通部）。
     *
     * @param size 読むバイト数。4 のとき最上位ビットが立つと負の Int になる（PNG 長は `len < 0` で弾く）
     * @param little true で little-endian（TIFF の II）、false で big-endian
     */
    private fun uint(
        b: ByteArray,
        at: Int,
        size: Int,
        little: Boolean,
    ): Int {
        var v = 0
        for (k in 0 until size) {
            val byte = b[at + k].toInt() and 0xFF
            v = if (little) v or (byte shl (8 * k)) else (v shl 8) or byte
        }
        return v
    }

    /** 位置 `at` の ASCII 列が `ascii` と一致するか（チャンク型など大文字小文字重視の比較・`startsWith` と同じ読み方） */
    private fun asciiEquals(
        bytes: ByteArray,
        at: Int,
        ascii: String,
    ): Boolean =
        startsWith(bytes, at, *ascii.map { it.code }.toIntArray())
}
