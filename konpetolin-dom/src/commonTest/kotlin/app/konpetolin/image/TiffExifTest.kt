package app.konpetolin.image

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** TIFF ビルダー⇄パーサーの往復と壊れ耐性（plan §3） */
class TiffExifTest {
    @Test
    fun `build→parse 往復で日時と GPS がそのまま戻る（little-endian）`() {
        val tiff = buildTiff(SAMPLE_META, bigEndian = false)
        assertNotNull(tiff)
        assertEquals(listOf('I'.code, 'I'.code), tiff.take(2).map { it.toInt() and 0xFF })
        val parsed = assertNotNull(parseTiffExif(tiff))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
        assertEquals(SAMPLE_META.latitude!!, parsed.latitude!!, 1e-4)
        assertEquals(SAMPLE_META.longitude!!, parsed.longitude!!, 1e-4)
    }

    @Test
    fun `build→parse 往復で日時と GPS がそのまま戻る（big-endian・パーサ両対応）`() {
        val tiff = buildTiff(SAMPLE_META, bigEndian = true)
        assertNotNull(tiff)
        assertEquals(listOf('M'.code, 'M'.code), tiff.take(2).map { it.toInt() and 0xFF })
        val parsed = assertNotNull(parseTiffExif(tiff))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
        assertEquals(SAMPLE_META.latitude!!, parsed.latitude!!, 1e-4)
        assertEquals(SAMPLE_META.longitude!!, parsed.longitude!!, 1e-4)
    }

    @Test
    fun `GPS 往復誤差は 1e-4 度以内（RATIONAL 分解）`() {
        val tiff = assertNotNull(buildTiff(SAMPLE_META, bigEndian = false))
        val parsed = assertNotNull(parseTiffExif(tiff))
        assertTrue(kotlin.math.abs(parsed.latitude!! - SAMPLE_META.latitude!!) < 1e-4)
        assertTrue(kotlin.math.abs(parsed.longitude!! - SAMPLE_META.longitude!!) < 1e-4)
    }

    @Test
    fun `日時だけでも GPS だけでも TIFF は成立する`() {
        val onlyDate = ExifMeta(dateTimeOriginal = "2027:01:01 12:34:56")
        assertEquals(onlyDate, parseTiffExif(assertNotNull(buildTiff(onlyDate, bigEndian = false))))
        val onlyLat = ExifMeta(latitude = 35.0)
        val parsed = assertNotNull(parseTiffExif(assertNotNull(buildTiff(onlyLat, bigEndian = false))))
        assertEquals(35.0, parsed.latitude!!, 1e-4)
        assertNull(parsed.longitude)
    }

    @Test
    fun `書く内容が無い meta はビルド null`() {
        assertNull(buildExif(ExifMeta()))
        assertNull(buildTiff(ExifMeta(dateTimeOriginal = "   "), bigEndian = false))
    }

    @Test
    fun `EXIF の形から外れた日時はビルド全体を null にする（黙って落とさない）`() {
        assertNull(buildTiff(ExifMeta(dateTimeOriginal = "2027:01:01T12:34:56+09:00"), bigEndian = false))
        assertNull(buildTiff(ExifMeta(dateTimeOriginal = "2027年01月01日 12:34"), bigEndian = false))
    }

    @Test
    fun `magic 違い・切れ・範囲外ポインタは例外でなく null`() {
        val good = assertNotNull(buildTiff(SAMPLE_META, bigEndian = false))
        assertNull(parseTiffExif(ByteArray(4))) // 8 バイト未満
        assertNull(parseTiffExif(ByteArray(good.size) { 0x42 })) // magic 違い
        // ExifIFD と GPS の両ポインタ（IFD0 の value フィールド・18 と 30）を TIFF 長の外へ
        val broken = good.copyOf().also {
            it[18] = 0x7F
            it[19] = 0xFF.toByte()
            it[20] = 0xFF.toByte()
            it[21] = 0xFF.toByte()
            it[30] = 0x7F
            it[31] = 0xFF.toByte()
            it[32] = 0xFF.toByte()
            it[33] = 0xFF.toByte()
        }
        assertNull(parseTiffExif(broken))
        // ヘッダの IFD0 オフセットを配列外に
        val badHeader = good.copyOf().also {
            it[4] = 0x7F
            it[5] = 0xFF.toByte()
            it[6] = 0xFF.toByte()
            it[7] = 0xFF.toByte()
        }
        assertNull(parseTiffExif(badHeader))
    }

    @Test
    fun `壊れた GPS IFD は座標だけ欠落し日時は生き続ける（部分読取）`() {
        val good = assertNotNull(buildTiff(SAMPLE_META, bigEndian = false))
        // IFD0 エントリは [0x8769, 0x8825]。2 番目の GPS ポインタを配列外へ
        val gpsEntryValue = 8 + 2 + 12 + 8
        val broken = good.copyOf().also {
            it[gpsEntryValue] = 0x7F
            it[gpsEntryValue + 1] = 0xFF.toByte()
            it[gpsEntryValue + 2] = 0xFF.toByte()
            it[gpsEntryValue + 3] = 0xFF.toByte()
        }
        val parsed = assertNotNull(parseTiffExif(broken))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
        assertNull(parsed.latitude)
    }
}
