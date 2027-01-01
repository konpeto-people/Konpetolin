package app.konpetolin.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 色パレット純ロジックの検証（P15・`doc/plan-p15-unified-color-ui.md`）。
 *
 * LRU（重複除去・上限）とお気に入りトグル、alpha 0 除外、localStorage CSV の往復と
 * **Konpainter disk 互換フォーマット固定**を見る。色は 0xAARRGGBB の `Long`。
 */
class ColorPaletteTest {
    /** 墨色（KP の既定色・不透明）。 */
    private val ink: Long = 0xFF172126L

    /** 赤（不透明）。 */
    private val red: Long = 0xFFFF0000L

    /** 緑（不透明）。 */
    private val green: Long = 0xFF00FF00L

    /** 半透明の緑（alpha 0x11）。 */
    private val translucentGreen: Long = 0x1100FF00L

    /** 「無し / 消しゴム」（alpha 0）。 */
    private val none: Long = 0x00172126L

    @Test
    fun `最近使ったは新しい順・重複除去・上限 8 で最古が落ちる`() {
        var palette = ColorPalette()
        (1..10L).forEach { i -> palette = palette.withRecent(0xFF000000L or i) }
        val expected = (10L downTo 3L).map { 0xFF000000L or it }
        assertEquals(expected, palette.recents, "上限 8 で新しい順・1 と 2 は追い出される")
        palette = palette.withRecent(0xFF000000L or 5L)
        val after = listOf(0xFF000000L or 5L) + expected.filterNot { it == 0xFF000000L or 5L }
        assertEquals(after, palette.recents, "既出の色は先頭へ移動（席は増えない）")
    }

    @Test
    fun `alpha 0（無し・消しゴム）は最近使ったに載せない`() {
        assertEquals(emptyList(), ColorPalette().withRecent(none).recents)
    }

    @Test
    fun `お気に入りはトグル（追加と解除）で alpha 0 は登録しない`() {
        var palette = ColorPalette().withFavoriteToggled(red).withFavoriteToggled(green)
        assertEquals(listOf(red, green), palette.favorites)
        palette = palette.withFavoriteToggled(red)
        assertEquals(listOf(green), palette.favorites, "再タップで解除")
        palette = palette.withFavoriteToggled(none)
        assertEquals(listOf(green), palette.favorites, "alpha 0 は登録しない")
    }

    @Test
    fun `お気に入りは上限 12 で最古の追加を落とす`() {
        var palette = ColorPalette()
        (1..13L).forEach { i -> palette = palette.withFavoriteToggled(0xFF000000L or i) }
        assertEquals((2..13L).map { 0xFF000000L or it }, palette.favorites)
    }

    @Test
    fun `CSV は Konpainter の disk 形式（RGBA 順 8 桁 16 進）で固定`() {
        val csv = encodePaletteCsv(listOf(ink, red, translucentGreen))
        assertEquals("172126ff,ff0000ff,00ff0011", csv, "KP が localStorage に置く既存文字列と一致すること")
        assertEquals(listOf(ink, red, translucentGreen), decodePaletteCsv(csv), "往復で並びと alpha が保つ")
    }

    @Test
    fun `壊れた CSV は読める項目だけ拾い起動を止めない`() {
        assertEquals(listOf(red, green), decodePaletteCsv("ff0000ff,zzz,, 00ff00ff ,"))
        assertTrue(decodePaletteCsv(null).isEmpty())
        assertTrue(decodePaletteCsv("").isEmpty())
    }

    @Test
    fun `デコードは重複を除き並び順を保つ`() {
        assertEquals(listOf(ink, red), decodePaletteCsv("172126ff,ff0000ff,172126ff"))
    }

    @Test
    fun `onGarbage は読めなかった生トークンを最後に 1 回だけ受ける`() {
        val reported = mutableListOf<List<String>>()
        val restored = decodePaletteCsv("ff0000ff,zzz,, 00ff00ff ,") { reported.add(it) }
        assertEquals(listOf(red, green), restored)
        assertEquals(listOf(listOf("zzz")), reported, "空項目は余白で非報告・報告は 1 回")
    }

    @Test
    fun `正常な CSV では onGarbage は発火しない`() {
        var fired = false
        decodePaletteCsv(encodePaletteCsv(listOf(ink))) { fired = true }
        assertFalse(fired)
    }

    @Test
    fun `hasColorFill は alpha のみで判定する`() {
        assertTrue(ink.hasColorFill)
        assertFalse(none.hasColorFill)
        assertFalse(0L.hasColorFill)
        assertTrue(0x01000000L.hasColorFill, "alpha 1 でも塗る色")
        assertTrue(0xFFFF_FFFFL.hasColorFill, "unsigned 上限まで正しい")
        assertFalse(0x1_00FF_1721L.hasColorFill, "32 bit を越える値は下位 32 bit（alpha 0）に寄せる")
    }
}
