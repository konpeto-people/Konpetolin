package app.konpetolin.ui

import app.konpetolin.dom.appendButton
import app.konpetolin.dom.appendDiv
import app.konpetolin.dom.appendHeader
import app.konpetolin.dom.appendHeading
import app.konpetolin.dom.appendParagraph
import app.konpetolin.dom.appendSection
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement

/**
 * 下から出るシート（`sheet-scrim / sheet / sheet-header / sheet-title / sheet-hint / sheet-actions`）。
 * DOM 構造は Konpainter のパラメータシート（実証済み）と同一。スクリムタップで閉じ、
 * シート内のタップはスクリムに透さない（KP 実挙動）。
 *
 * 内容（スライダー行など）は [sheet] 直下へ append する。下部のボタン列は [actionButton] で
 * 遅延生成（最初に呼ばれたとき `sheet-actions` が最後の位置に生える ―― KP の構築順と同じ DOM）。
 *
 * @param parent 張り出し先（画面ルートの末端で OK・`position: fixed` なスクリム）
 * @param title `sheet-title` の見出し
 * @param hint 省略可。`sheet-hint` の 1 行
 * @param closeLabel 閉じるボタンのラベル（既定 `Close`）
 */
public class BottomSheet(
    parent: HTMLElement,
    title: String,
    hint: String? = null,
    closeLabel: String = "Close",
) {
    /** 裏暗転（`.sheet-scrim`）。`is-open` クラスで開閉する。 */
    public val scrim: HTMLElement = parent.appendSection("sheet-scrim")

    /** シート本体（`.sheet`）。内容の append 先。 */
    public val sheet: HTMLElement = scrim.appendSection("sheet")

    private var actionsRow: HTMLElement? = null

    /**
     * **ユーザー操作**（閉じるボタン / スクリムタップ）で閉じたときの回调。既定は null。
     *
     * 状態同期から叩く [close] / [setOpen] では**発火しない**（Issue #9 の契約）。
     * モーダル編集の「閉じる＝取り消し」をここ 1 箇所で結べないと、状態同期側が
     * `setOpen(true)` を毎フレーム呼んで「閉じたのにタブ切替で復活する」（KP 2026-12-31 実バグ）。
     */
    public var onClose: (() -> Unit)? = null

    init {
        val header = sheet.appendHeader("sheet-header")
        header.appendHeading("sheet-title").textContent = title
        header.appendButton(closeLabel, "button-ghost").addEventListener("click", { dismiss() })
        if (hint != null) {
            sheet.appendParagraph("sheet-hint").textContent = hint
        }
        // シート本体のタップはスクリムの閉じる操作に透さない / スクリムタップで閉じる
        sheet.addEventListener("click", { it.stopPropagation() })
        scrim.addEventListener("click", { dismiss() })
    }

    /** 下部ボタン列（`sheet-actions`）にボタンを 1 個足す。列は最初の呼び出しで遅延生成される。 */
    public fun actionButton(
        label: String,
        className: String = "button-ghost",
    ): HTMLButtonElement {
        val row = actionsRow ?: sheet.appendDiv("sheet-actions").also { actionsRow = it }
        return row.appendButton(label, className)
    }

    /** シートを開く（`is-open` 付与）。 */
    public fun open() {
        scrim.classList.add("is-open")
    }

    /**
     * プログラミックな閉じ（[onClose] は発火しない）。ユーザー操作の閉じは内部で [dismiss] を通る。
     */
    public fun close() {
        scrim.classList.remove("is-open")
    }

    /** 状態同期から叩く開閉（`classList.toggle` の 2 値版・[onClose] は発火しない）。 */
    public fun setOpen(
        open: Boolean,
    ) {
        scrim.classList.toggle("is-open", open)
    }

    /** ユーザー操作ハンドラ（閉じるボタン / スクリム）の共通結末。閉じてから [onClose] を叩く。 */
    private fun dismiss() {
        close()
        onClose?.invoke()
    }
}
