package app.konpetolin.ui

import app.konpetolin.dom.appendButton
import app.konpetolin.dom.appendDiv
import app.konpetolin.js.asPointer
import org.w3c.dom.HTMLElement

/**
 * セグメントトグル（iOS UISegmentedControl 風）。P4 で Konpainter の `SegmentedToggle`（DOM-9・
 * 2026-12-28 共通化）を移設したもので、挙動は同一: 「押したままスライドで切り替わる」「動くピル
 * （thumb）が選択位置へスライドする」を全タブ UI の標準とする。セグメント数 N に対応し、ピル幅は
 * `(100% - 4px) / N` を JS で当てる（CSS の 2 セグメント前提値は初期値にすぎない）。
 *
 * 使い方:
 * 1. コンテナ要素を作り [SegmentedToggle] に渡す（`.toggle-row` クラスはここで付与する）
 * 2. `onIndex` で状態へ反映（クリック / スライドどちらも同じ入口）
 * 3. 状態同期ブロックで [sync] を呼ぶ（is-selected / aria-pressed / ピル位置）
 *
 * 皮膚（色）は `css/components.css`、行の配置などの幾何はアプリ側 CSS の分工。
 *
 * @param row コンテナ要素。`.toggle-row` クラスをここで付与する
 * @param labels セグメントのラベル（左 → 右順）。index はこの並び順
 * @param onIndex 選択されたセグメント index の反映（クリック / スライド共通）
 */
public class SegmentedToggle(
    private val row: HTMLElement,
    labels: List<String>,
    private val onIndex: (Int) -> Unit,
) {
    /** 選択ピル。index 位置へ translateX でスライドさせる（1 個だけ存在する）。 */
    private val thumb = row.appendDiv("toggle-thumb")

    /** セグメントボタン群（index = labels の並び順）。 */
    private val buttons = labels.mapIndexed { index, label ->
        row.appendButton(label, "toggle").also { btn ->
            // `type="button"` は必须: 既定の submit だと、フォーム内に置いたトグル押下が
            // 送信を起こす（プレゼン参加画面で踏むところだった・2026-12-30）
            btn.type = "button"
            btn.setAttribute("aria-pressed", "false")
            btn.addEventListener("click", { onIndex(index) })
        }
    }

    /** セグメント無効フラグ（index = labels の並び順）。無効セグメントはクリック / スライドとも除外。 */
    private val disabled = BooleanArray(labels.size)

    init {
        row.classList.add("toggle-row")
        // N セグメント等分のピル幅（左右 padding 2px 分を引く）。CSS は 2 分割固定なので上書き
        thumb.style.width = "calc((100% - 4px) / ${labels.size})"
        installSlideGestures(labels.size)
    }

    /**
     * セグメントの有効 / 無効を切り替えます。無効セグメントはグレーアウトし、クリック・
     * スライド・ピンチスライドのいずれでも選択できなくなります。
     *
     * @param index 対象セグメント index
     * @param enabled true で有効化
     */
    public fun setEnabled(index: Int, enabled: Boolean) {
        if (index !in buttons.indices || disabled[index] == !enabled) return
        disabled[index] = !enabled
        buttons[index].disabled = !enabled
    }

    /** 選択反映の共通入口: 無効セグメントの index は握りつぶす。 */
    private fun selectIfEnabled(index: Int) {
        if (index in disabled.indices && !disabled[index]) onIndex(index)
    }

    /**
     * 状態 → DOM の同期。選択セグメントのピル位置・is-selected・aria-pressed を揃える。
     *
     * @param index 選択中のセグメント index（範囲外は末端へクランプ）
     */
    public fun sync(index: Int) {
        val clamped = index.coerceIn(0, buttons.lastIndex)
        buttons.forEachIndexed { i, btn ->
            btn.classList.toggle("is-selected", i == clamped)
            btn.setAttribute("aria-pressed", (i == clamped).toString())
        }
        // translateX はピル自身の幅基準なので、index × 100% で等分位置へ届く
        thumb.style.transform = if (clamped == 0) "translateX(0)" else "translateX(${clamped * 100}%)"
    }

    /**
     * コンテナ上をスライドしてセグメント選択できるようにする。
     *
     * pointerdown / pointermove で指下のセグメント index へ即切り替え、離した位置で確定。
     * タップは click でも同じ値がセットされるが冪等なので害はない。
     *
     * @param count セグメント数（indexAt の分割数）
     */
    private fun installSlideGestures(count: Int) {
        var sliding = false

        /** ビューポート x 座標からセグメント index（等分）を返す。コンテナ外は末端へクランプ。 */
        fun indexAt(clientX: Double): Int {
            val rect = row.getBoundingClientRect()
            if (rect.width <= 0.0) return 0
            val i = ((clientX - rect.left) / rect.width * count).toInt()
            return i.coerceIn(0, count - 1)
        }

        row.addEventListener("pointerdown", { ev ->
            val e = ev.asPointer()
            sliding = true
            runCatching { row.setPointerCapture(e.pointerId) }
            selectIfEnabled(indexAt(e.clientX))
        })
        row.addEventListener("pointermove", { ev ->
            if (!sliding) return@addEventListener
            selectIfEnabled(indexAt(ev.asPointer().clientX))
        })

        /** pointerup / pointercancel 共通: 追跡を終了する（選択は最後の index のまま確定）。 */
        fun release(ev: org.w3c.dom.events.Event) {
            sliding = false
            runCatching { row.releasePointerCapture(ev.asPointer().pointerId) }
        }
        row.addEventListener("pointerup", ::release)
        row.addEventListener("pointercancel", ::release)
    }
}
