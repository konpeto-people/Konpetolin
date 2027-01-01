package app.konpetolin.ui

import app.konpetolin.dom.appendDiv
import app.konpetolin.dom.appendInput
import app.konpetolin.dom.appendSpan
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement

/**
 * 「ラベル + スライダー + 値表示」の 1 行部品（Konpainter REQ-15/REQ-20 実証済み内部品の昇格・
 * Issue #9）。選択確定パネル（回転 / 拡縮 / 縦横比）のような**行単位の入力列**の手書き重複を
 * 1 ソースに寄せる。
 *
 * 入力は `input` イベントの **live 1 入口**（[onChange]）、状態同期はガード付き [sync] で
 * 書き戻す — 「入力値 = 状態」のときに range を触らないのは他の入力控件と同じ契約で、
 * ドラッグ中の操作を上書きしない。値表示（`150%` / `-30°` など単位つき）は毎回書く。
 *
 * 使いかた: 行コンテナに構築 → [onChange] で状態へ反映（生値。% → 倍率などの単位換算は呼び出し側）
 * → render の状態同期で [sync]。
 *
 * **约束**: 状態が UI 範囲（min..max）を超える設計（ジェスチャで 510% 等）を認める。
 * つまみ位置は clamped に張り付き、表示ラベルは呼び出し側が渡す実値を見せる。
 * その状態でツマミを 1 刻み触ると状態は ≤max（≥min）へ跳ぶ — UI 範囲 < 状態範囲では不可避
 * （回避は呼び出し側のジェスチャ側クランプを部品の min/max に揃えること）。
 * 書否の決定ロジックは `SliderGuard.kt`（純ロジック・jvmTest で固定）。
 *
 * @param parent 行の親要素
 * @param label 左のラベル（例「回転」）
 * @param min スライダー最小値（生値）
 * @param max スライダー最大値（生値）
 * @param step スライダー刻み（生値）
 * @param wrapClassName 行コンテナのクラス（ライブラリはアプリ CSS を想定しない — 呼び出し側が渡す）
 * @param labelClassName ラベル / 値表示のクラス（同上）
 * @param withValueLabel 値表示 span を作るか（`false` = 非生成。状態同期だけ行って表示は
 *   付けない行用・DOM は「label + input」の従来形のまま）
 */
public class LabeledSlider(
    parent: HTMLElement,
    label: String,
    private val min: Int,
    private val max: Int,
    step: Int,
    wrapClassName: String = "slider-row",
    labelClassName: String = "slider-label",
    withValueLabel: Boolean = true,
) {
    /** 行コンテナ。label → input → 値表示 の順で並ぶ。 */
    public val wrap: HTMLElement = parent.appendDiv(wrapClassName)

    init {
        wrap.appendSpan(labelClassName).textContent = label
    }

    /** range 入力（生値。min / max / step は構築時に焼き込み済み）。 */
    public val input: HTMLInputElement = wrap.appendInput(type = "range", className = "slider").also {
        it.min = min.toString()
        it.max = max.toString()
        it.step = step.toString()
    }

    /** 値表示（[sync] が単位つき表示文字列を毎回書き直す。例 `-30°` / `150%`）。[withValueLabel] が false のとき無し。 */
    public val valueLabel: HTMLElement? = if (withValueLabel) wrap.appendSpan(labelClassName) else null

    /** 最後に range へ書いた値（等値ガードの基準。ブラウザのサニタイズ影響を受けない・`SliderGuard.kt`） */
    private var lastWritten: Double? = null

    /**
     * `input` イベントの live 反映 1 入口を登録する。
     *
     * @param handler スライダー生値を受ける（読めない値は握りつぶす）
     */
    public fun onChange(
        handler: (Double) -> Unit,
    ) {
        input.addEventListener("input", {
            val v = input.value.toDoubleOrNull() ?: return@addEventListener
            handler(v)
        })
    }

    /**
     * 状態値を反映する（ガード付き書き込み）。書く前に min..max へクランプし、
     * 最後に書いた値と違うときだけ range を書き換え、値表示は常に更新する。
     *
     * @param value スライダーと同じ単位の状態値（生値。UI 範囲を超えてよい — つまみは
     *   clamped に張り、表示は [display] の実値が出る）
     * @param display 値表示の表示文字列（例 `150%`）
     */
    public fun sync(
        value: Double,
        display: String,
    ) {
        val write = value.sliderWriteDecision(lastWritten, min.toDouble(), max.toDouble())
        if (write != null) {
            input.value = write.toString()
            lastWritten = write
        }
        valueLabel?.textContent = display
    }
}
