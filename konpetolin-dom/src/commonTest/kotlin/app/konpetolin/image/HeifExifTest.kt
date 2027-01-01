package app.konpetolin.image

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * ISO-BMFF walk の合成 fixture テスト（plan §3）。
 *
 * 合成は「仕様の自己整合」の証明どまり（plan §7）。実写 HEIC による最終審は
 * exiftool 導入の可否が決まってから本 plan §4 に追記する。
 */
class HeifExifTest {
    private val tiff: ByteArray = assertNotNull(buildExif(SAMPLE_META))

    @Test
    fun `construction 0（mdat 絶対オフセット）から読める`() {
        val parsed = assertNotNull(parseExif(heifWithExif(tiff)))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
        assertEquals(SAMPLE_META.latitude!!, parsed.latitude!!, 1e-4)
    }

    @Test
    fun `64bit largeness の mdat でも読める（size==1 ヘッダ）`() {
        val parsed = assertNotNull(parseExif(heifWithExif(tiff, largenessMdat = true)))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
    }

    @Test
    fun `extent 複数分割でも読める（iloc の extent 連結）`() {
        val parsed = assertNotNull(parseExif(heifWithExif(tiff, splitExtents = true)))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
        assertEquals(SAMPLE_META.longitude!!, parsed.longitude!!, 1e-4)
    }

    @Test
    fun `construction 1（idat 内相対）でも読める`() {
        val parsed = assertNotNull(parseExif(heifWithExif(tiff, constructionMethod = 1)))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
    }

    @Test
    fun `tiff ヘッダオフセット（先頭 4B BE）が非 0 でも読める`() {
        val parsed = assertNotNull(parseExif(heifWithExif(tiff, indicator = 6)))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
    }

    @Test
    fun `iPhone 実写形の 2 バイト sizes iloc でも読める（実測由来の分岐・2027-01-01）`() {
        val parsed = assertNotNull(parseExif(heifWithExif(tiff, appleTwoByteSizes = true, constructionMethod = 1)))
        assertEquals(SAMPLE_META.dateTimeOriginal, parsed.dateTimeOriginal)
    }

    @Test
    fun `Exif item が無い BMFF・壊れた BMFF は null`() {
        // Exif item なし（infe を削除した iinf）
        val noExifItem = box(
            "ftyp",
            "mif1".encodeToByteArray(),
            u32be(0),
        ) + fullbox("meta", 0, fullbox("iinf", 0, u16be(0)), fullbox("iloc", 1, byteArrayOf(0x84.toByte(), 0, 0), u16be(0)))
        assertNull(parseExif(noExifItem))
        // ftyp の後ろが壊れている（box size がファイル長超）
        val broken = byteArrayOf(0, 0, 0, 8) + "ftyp".encodeToByteArray() +
            byteArrayOf(0, 0, 0x7F, 0, 0, 0, 0, 1)
        assertNull(parseExif(broken))
    }
}
