package app.konpetolin.ui

import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/*
 * BottomSheet のブラウザテスト（Karma + 実 Chrome・明示実行のみ）。
 *
 * 実行: `./gradlew :konpetolin-ui:wasmJsBrowserTest -Pkonpetolin.browserTests=true`
 *
 * **なぜブラウザが要るか**: `onClose` の射程は「**ユーザー操作**で閉じたか否か」で、
 * それは DOM の click 配信そのもの。「閉じたのにタブ切替で復活」実バグ（KP 2026-12-31）を
 * 目視ゲートだけで一度見逃した教訓（BT-1 方針）を同期契約として固定する。
 */
class BottomSheetBrowserTest {
    private val host: HTMLElement = document.createElement("div").unsafeCast<HTMLElement>()

    /** 開いた状態のシートと、onClose の発火記録を返す。 */
    private fun openSheet(): Pair<BottomSheet, MutableList<String>> {
        document.body!!.appendChild(host)
        val fired = mutableListOf<String>()
        val sheet = BottomSheet(host, "テスト").also { it.onClose = { fired.add("close") } }
        sheet.open()
        return sheet to fired
    }

    /** ヘッダの閉じるボタン（`.sheet-header > button`）。 */
    private fun Element.closeButton(): HTMLElement =
        querySelector(".sheet-header button")!!.unsafeCast<HTMLElement>()

    @AfterTest
    fun tearDown() {
        host.remove()
    }

    @Test
    fun `閉じるボタンのクリックは onClose を発火して閉じる`() {
        val (sheet, fired) = openSheet()
        host.closeButton().dispatchEvent(Event("click"))

        assertEquals(listOf("close"), fired)
        assertFalse(sheet.scrim.classList.contains("is-open"))
    }

    @Test
    fun `スクリムタップは onClose を発火して閉じる`() {
        val (sheet, fired) = openSheet()
        sheet.scrim.dispatchEvent(Event("click"))

        assertEquals(listOf("close"), fired)
        assertFalse(sheet.scrim.classList.contains("is-open"))
    }

    @Test
    fun `シート本体のタップは閉じない（スクリムに透さない）`() {
        val (sheet, fired) = openSheet()
        sheet.sheet.dispatchEvent(Event("click"))

        assertEquals(emptyList(), fired)
        assertTrue(sheet.scrim.classList.contains("is-open"))
    }

    @Test
    fun `プログラミックな close と setOpen は onClose を発火しない`() {
        val (sheet, fired) = openSheet()
        sheet.close()
        sheet.setOpen(true)
        sheet.setOpen(false)

        // 状態同期側の開閉が回调を呼ぶと「閉じたのに復活」の再現になる（契約の固定）
        assertEquals(emptyList(), fired)
    }
}
