package app.konpetolin.dom

import kotlinx.browser.document
import org.w3c.dom.HTMLElement
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/*
 * select ヘルパのブラウザテスト（Karma + 実 Chrome・明示実行のみ）。
 *
 * 実行: `./gradlew :konpetolin-dom:wasmJsBrowserTest -Pkonpetolin.browserTests=true`
 *
 * **なぜブラウザが要るか**: 守る契約が全部ブラウザ挙動だから。
 * ①「作って appendChild して返す」が壊れるとセレクト本体が invisible になる実バグが
 * 実際起きた（Issue #17・Konpetomoide `21f8441`）②既定選択は option を select の子に
 * してからの `selectedIndex`（挿入前の `selected` はブラウザにより揺れる）。
 * jvmTest では DOM が無いのでこの 2 つは歯になれない（BT-1 の型）。
 */
class SelectBrowserTest {
    private val host: HTMLElement = document.createElement("div").unsafeCast<HTMLElement>()

    init {
        document.body!!.appendChild(host)
    }

    @AfterTest
    fun tearDown() {
        host.clearChildren()
    }

    @Test
    fun `appendSelect は作って親に載せ替えた select を返す`() {
        val select = host.appendSelect("sheet-select")
        // 返ってきた object が DOM 上の 1 本と同じであることは、そこ経由でしか見えない状態を置いて確かめる
        select.className = "sheet-select marker"
        val appended = host.querySelector("select")
        assertNotNull(appended)
        assertEquals(1, host.childElementCount)
        assertEquals("sheet-select marker", appended.className)
    }

    @Test
    fun `appendOption は select の子になって選択肢にテキストが出る`() {
        val select = host.appendSelect()
        select.appendOption("撮影日時")
        select.appendOption("載せない")

        assertEquals(2, select.options.length)
        assertEquals("撮影日時", select.options.item(0)?.textContent)
        assertEquals("載せない", select.options.item(1)?.textContent)
        // 戻り値が select の最後の子（= 実際に付いた 1 本）
        assertEquals("載せない", select.lastChild?.textContent)
    }

    @Test
    fun `option を足し終えてから selectedIndex を置くとその選択肢が選ばれる`() {
        val select = host.appendSelect()
        listOf("写真情報 1", "写真情報 2", "載せない").forEach { select.appendOption(it) }
        select.selectedIndex = 2

        assertEquals(2, select.selectedIndex)
        assertEquals("載せない", select.options.item(select.selectedIndex)?.textContent)
    }
}
