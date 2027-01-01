package app.konpetolin.ui

import kotlinx.browser.document
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * LabeledSlider のブラウザテスト（Karma + 実 Chrome・明示実行のみ）。
 *
 * 実行: `./gradlew :konpetolin-ui:wasmJsBrowserTest -Pkonpetolin.browserTests=true`
 *
 * **なぜブラウザが要るか**: 主役の「range への値サニタイズ（範囲外→max 変換・step スナップ）」は
 * 実ブラウザの書式化アルゴリズムで、jvmTest の口が届かない。ガードの書否決定そのものは
 * `SliderGuardTest`（jvm）で固定済み。ここでは**サニタイズ実挙動 × sync 契約**を固める。
 */
class LabeledSliderBrowserTest {
    private val host: HTMLElement = document.createElement("div").unsafeCast<HTMLElement>()

    /** `拡縮` 相当のスライダー（UI 10..400 step 1・KP REQ-20 の実環境）を作る。 */
    private fun newSlider(
        min: Int = 10,
        max: Int = 400,
        step: Int = 1,
    ): LabeledSlider {
        document.body!!.appendChild(host)
        return LabeledSlider(host, "拡縮", min, max, step)
    }

    @AfterTest
    fun tearDown() {
        host.remove()
    }

    @Test
    fun `範囲外状態は range では max にサニタイズされ表示は実値を保つ`() {
        val slider = newSlider()
        // ピンチ 510%（= 生値 510）: range は 400 にサニタイズ、表示ラベルは呼び出し側の 510% のまま
        slider.sync(510.0, "510%")
        assertEquals("400", slider.input.value)
        assertEquals("510%", slider.valueLabel?.textContent)

        // 再同期（毎フレーム相当）でも表示は実値を追い、range は 400 のまま崩れない
        slider.sync(510.0, "510%")
        assertEquals("400", slider.input.value)
        assertEquals("510%", slider.valueLabel?.textContent)
    }

    @Test
    fun `step に載らない実値はブラウザがスナップして読む`() {
        val slider = newSlider(step = 5)
        slider.sync(237.0, "237%")
        // min=10 step=5 の格子は …235,240… → 237 は最も近い 235 へ（読み戻し≠書込値の罠の実挙動）
        assertEquals("235", slider.input.value)
        assertEquals("237%", slider.valueLabel?.textContent)
    }

    @Test
    fun `ユーザー操作は input で live に生値が流れ再同期で消えない`() {
        val slider = newSlider()
        val values = mutableListOf<Double>()
        slider.onChange { values.add(it) }
        slider.sync(150.0, "150%")

        // ツマミ操作の模擬: 入力が 160 になり input イベントが走る（live 1 入口）
        slider.input.value = "160"
        slider.input.dispatchEvent(Event("input"))
        assertEquals(listOf(160.0), values)

        // 呼び出し側が状態 160 を返して sync しても入力値は保たれる（上書きで壊れない）
        slider.sync(160.0, "160%")
        assertEquals("160", slider.input.value)
    }

    @Test
    fun `withValueLabel なしの行は表示 span を作らない`() {
        document.body!!.appendChild(host)
        val slider = LabeledSlider(host, "回転", -180, 180, 1, withValueLabel = false)
        slider.sync(0.0, "0°")

        assertEquals(2, slider.wrap.children.length) // label + input のみ
        assertEquals(null, slider.valueLabel)
    }
}
