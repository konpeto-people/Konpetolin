package app.konpetolin.ui

import kotlin.test.Test
import kotlin.test.assertEquals

/** `dataThemeAttr` の純ロジック緑（D-12: 純ロジックのテスト口は jvm）。 */
class ThemeAttrTest {
    @Test
    fun `ライトは light 属性値になる`() {
        assertEquals("light", true.dataThemeAttr)
    }

    @Test
    fun `ライト以外は dark 属性値になる`() {
        assertEquals("dark", false.dataThemeAttr)
    }
}
