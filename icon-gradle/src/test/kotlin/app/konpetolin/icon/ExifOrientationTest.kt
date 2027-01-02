package app.konpetolin.icon

import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * [ExifOrientation] の単体テスト（Issue #19-③）。
 *
 * 合成バイト列（JPEG APP1・PNG eXIf）からの Orientation 読取りと、壊れ/非対応での null、
 * 向き写像の寸法入れ替わりと全コードのピクセル対応を検証する。
 */
class ExifOrientationTest {
    @Test
    fun `JPEG APP1 の EXIF から Orientation を読む（little-endian）`() {
        assertEquals(6, ExifOrientation.parse(jpeg(tiff(le = true, value = 6))))
    }

    @Test
    fun `JPEG APP1 の EXIF から Orientation を読む（big-endian）`() {
        assertEquals(8, ExifOrientation.parse(jpeg(tiff(le = false, value = 8))))
    }

    @Test
    fun `PNG eXIf チャンクから Orientation を読む`() {
        assertEquals(3, ExifOrientation.parse(png(tiff(le = true, value = 3))))
    }

    @Test
    fun `APP1 の無い JPEG と eXIf の無い PNG と壊れた TIFF と garbage は null（読み失敗で落とさない）`() {
        assertEquals(null, ExifOrientation.parse(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())))
        val noMeta = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
            byteArrayOf(0, 0, 0, 0) + "IEND".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0, 0, 0, 0)
        assertEquals(null, ExifOrientation.parse(noMeta))
        // eXIf は有るが TIFF が壊れている（短すぎる）
        assertEquals(null, ExifOrientation.parse(png(byteArrayOf(1, 2, 3))))
        assertEquals(null, ExifOrientation.parse("hello".toByteArray()))
        // TIFF マジック不正（II でも MM でもない）
        assertEquals(null, ExifOrientation.parse(jpeg(byteArrayOf(0x58, 0x58, 0x2A, 0, 8, 0, 0, 0))))
    }

    @Test
    fun `Orientation が範囲外（0 や 9）なら null として無視する`() {
        assertEquals(null, ExifOrientation.parse(jpeg(tiff(le = true, value = 0))))
        assertEquals(null, ExifOrientation.parse(jpeg(tiff(le = true, value = 9))))
    }

    @Test
    fun `向き写像の境界 - コード 1 と範囲外は apply が同一インスタンスを返す`() {
        val src = markerImage(3, 2)
        assertSame(src, ExifOrientation.apply(src, 1))
        assertSame(src, ExifOrientation.apply(src, 0))
        assertSame(src, ExifOrientation.apply(src, 9))
    }

    @Test
    fun `コード 6 は時計 90 度で寸法が入れ替わり全ピクセルが srcPoint 対応になる`() {
        val src = markerImage(3, 2)
        val out = ExifOrientation.apply(src, 6)
        assertEquals(2, out.width)
        assertEquals(3, out.height)
        // 時計 90°: 左上 ← 左下、右上 ← 左上
        assertEquals(src.getRGB(0, 1), out.getRGB(0, 0))
        assertEquals(src.getRGB(0, 0), out.getRGB(1, 0))
        assertEquals(src.getRGB(2, 1), out.getRGB(0, 2))
    }

    @Test
    fun `全コードで寸法とピクセルが srcPoint の純写像と一致する`() {
        val src = markerImage(4, 2)
        for (code in 2..8) {
            val out = ExifOrientation.apply(src, code)
            val (dw, dh) = if (code in 5..8) src.height to src.width else src.width to src.height
            assertEquals(dw, out.width, "code=$code width")
            assertEquals(dh, out.height, "code=$code height")
            for (y in 0 until dh) {
                for (x in 0 until dw) {
                    val (sx, sy) = checkNotNull(ExifOrientation.srcPoint(code, x, y, src.width, src.height))
                    assertEquals(src.getRGB(sx, sy), out.getRGB(x, y), "code=$code dest($x,$y)")
                }
            }
        }
    }

    /** 各ピクセルが固有値を持つマーカー画像（写像の対応付けを目視可能に） */
    private fun markerImage(
        w: Int,
        h: Int,
    ): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) {
            for (x in 0 until w) {
                img.setRGB(x, y, 0x10000000 or (y * 100 + x * 10))
            }
        }
        return img
    }

    /** IFD0 に Orientation タグ 1 個だけの TIFF ブロック（little/big 選択） */
    private fun tiff(
        le: Boolean,
        value: Int,
    ): ByteArray {
        val u16 = { v: Int -> if (le) byteArrayOf(v.toByte(), (v shr 8).toByte()) else byteArrayOf((v shr 8).toByte(), v.toByte()) }
        val u32 = { v: Int ->
            if (le) {
                byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
            } else {
                byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
            }
        }
        return byteArrayOf(
            (if (le) 'I' else 'M').code.toByte(),
            (if (le) 'I' else 'M').code.toByte(),
        ) + u16(0x2A) + u32(8) +
            u16(1) +
            u16(0x0112) + u16(3) + u32(1) + u16(value) + byteArrayOf(0, 0) +
            u32(0)
    }

    /** SOI + APP1("Exif\0\0"+tiff) + EOI の最小 JPEG */
    private fun jpeg(tiff: ByteArray): ByteArray {
        val payload = byteArrayOf(0x45, 0x78, 0x69, 0x66, 0, 0) + tiff
        val len = payload.size + 2
        return byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), (len shr 8).toByte(), len.toByte()) +
            payload + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
    }

    /** シグネチャ + eXIf チャンク + IEND の最小 PNG（CRC は読み手が見ないのでダミー） */
    private fun png(tiff: ByteArray): ByteArray {
        fun chunk(
            type: String,
            data: ByteArray,
        ): ByteArray {
            val len = data.size
            return byteArrayOf((len shr 24).toByte(), (len shr 16).toByte(), (len shr 8).toByte(), len.toByte()) +
                type.toByteArray(Charsets.ISO_8859_1) + data + byteArrayOf(0, 0, 0, 0)
        }
        return byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
            chunk("eXIf", tiff) + chunk("IEND", ByteArray(0))
    }
}
