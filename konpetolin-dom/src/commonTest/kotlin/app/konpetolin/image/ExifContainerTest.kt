package app.konpetolin.image

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** 公開 API の JPEG / PNG 往復・注入規約・CRC（plan §3） */
class ExifContainerTest {
    @Test
    fun `JPEG 注入→parse 往復（SOI 直後の APP1 から読む）`() {
        val injected = assertNotNull(injectExif(bareJpeg(), SAMPLE_META))
        val parsed = assertNotNull(parseExif(injected))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
        assertEquals(SAMPLE_META.latitude!!, parsed.latitude!!, 1e-4)
        assertEquals(SAMPLE_META.longitude!!, parsed.longitude!!, 1e-4)
    }

    @Test
    fun `PNG 注入→parse 往復（IHDR 直後の eXIf から読む）`() {
        val injected = assertNotNull(injectExif(pngWithExif(null), SAMPLE_META))
        val parsed = assertNotNull(parseExif(injected))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
    }

    @Test
    fun `2 回注入すると後勝ち（JPEG も PNG も eXIf-APP1 は 1 個）`() {
        val once = assertNotNull(injectExif(bareJpeg(), SAMPLE_META))
        val twice = assertNotNull(injectExif(once, SAMPLE_META_2))
        assertEquals(SAMPLE_META_2.dateTimeOriginal, assertNotNull(parseExif(twice)).dateTimeOriginal)
        assertEquals(1, countMarker(twice, byteArrayOf(0xFF.toByte(), 0xE1.toByte())))

        val pngOnce = assertNotNull(injectExif(pngWithExif(null), SAMPLE_META))
        val pngTwice = assertNotNull(injectExif(pngOnce, SAMPLE_META_2))
        assertEquals(SAMPLE_META_2.dateTimeOriginal, assertNotNull(parseExif(pngTwice)).dateTimeOriginal)
        assertEquals(1, countMarker(pngTwice, "eXIf".encodeToByteArray()))
    }

    @Test
    fun `合成 fixture の JPEG-PNG コンテナも parse できる（read は walk 共通）`() {
        val tiff = assertNotNull(buildExif(SAMPLE_META))
        assertEquals(SAMPLE_META.dateTimeOriginal, assertNotNull(parseExif(jpegWithExif(tiff))).dateTimeOriginal)
        assertEquals(SAMPLE_META.dateTimeOriginal, assertNotNull(parseExif(pngWithExif(tiff))).dateTimeOriginal)
    }

    @Test
    fun `HEIF への注入は対象外で null（読みは別テスト・plan §5）`() {
        val heif = heifWithExif(assertNotNull(buildExif(SAMPLE_META)))
        assertNull(injectExif(heif, SAMPLE_META_2))
        // 読みは効く（ftyp fourcc → BMFF walk）
        assertEquals(SAMPLE_META.dateTimeOriginal, assertNotNull(parseExif(heif)).dateTimeOriginal)
    }

    @Test
    fun `magic 不明のバイト列は読みも書きも null`() {
        val junk = ByteArray(64) { (it % 251).toByte() }
        assertNull(parseExif(junk))
        assertNull(injectExif(junk, SAMPLE_META))
    }

    @Test
    fun `書く内容が無い meta の注入は入力そのまま（null でなく無変更）`() {
        val png = pngWithExif(null)
        assertEquals(png.toList(), injectExif(png, ExifMeta())?.toList())
    }

    @Test
    fun `壊れた JPEG・PNG は例外でなく null（読み）`() {
        val tiff = assertNotNull(buildExif(SAMPLE_META))
        val jpeg = jpegWithExif(tiff)
        assertNull(parseExif(jpeg.copyOfRange(0, jpeg.size / 2))) // 途中で切れた APP1
        assertNull(parseExif(pngWithExif(tiff).copyOfRange(0, 20))) // chunk 途中で切れた PNG
        // APP1 の中身を TIFF でなくした偽物（Exif ヘッダは本物→TIFF パーサが弾く）
        val fake = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            byteArrayOf(0xFF.toByte(), 0xE1.toByte()) + u16be(10) +
            "Exif\u0000\u0000".encodeToByteArray() + ByteArray(2) +
            byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        assertNull(parseExif(fake))
    }

    @Test
    fun `CRC32 は既知ベクタ（PNG chunk の CRC の正しさの独立保証）`() {
        assertEquals(0xCBF43926L, crc32("123456789".encodeToByteArray(), 0, 9))
        // 空範囲は 0（PNG 仕様の IEND chunk の CRC と同じ値）
        assertEquals(0L, crc32(ByteArray(4), 0, 0))
    }

    @Test
    fun `IHDR の無い PNG への注入は null（壊れ PNG に書き込まない）`() {
        val noIhdr = pngSignature() + pngChunkBytes("IEND", ByteArray(0))
        assertNull(injectExif(noIhdr, SAMPLE_META))
    }

    /** byte pattern の出現回数（chunk・マーカーの重複検査用） */
    private fun countMarker(
        bytes: ByteArray,
        marker: ByteArray,
    ): Int {
        require(marker.isNotEmpty())
        var n = 0
        for (i in 0..bytes.size - marker.size) {
            if (marker.indices.all { bytes[i + it] == marker[it] }) n++
        }
        return n
    }

    @Test
    fun `LE の u32 読みは語順が正しい（回帰・BE と同じ値になる）`() {
        val le = byteArrayOf(0x08, 0, 0, 0)
        val be = byteArrayOf(0, 0, 0, 0x08)
        assertEquals(8L, le.u32At(0, bigEndian = false))
        assertEquals(8L, be.u32At(0, bigEndian = true))
        assertEquals(0xDEADBEEFL, byteArrayOf(0xEF.toByte(), 0xBE.toByte(), 0xAD.toByte(), 0xDE.toByte()).u32At(0, bigEndian = false))
    }

    @Test
    fun `pngChunkBytes は require で 4 字以外を弾く（内部契約の境界）`() {
        assertFailsWith<IllegalArgumentException> { pngChunkBytes("eXI", ByteArray(0)) }
    }
}
