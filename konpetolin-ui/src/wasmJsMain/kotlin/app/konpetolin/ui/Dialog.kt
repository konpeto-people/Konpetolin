package app.konpetolin.ui

import app.konpeto.konpetomoide.webapp.dom.appendButton
import app.konpeto.konpetomoide.webapp.dom.appendHeading
import app.konpeto.konpetomoide.webapp.dom.appendParagraph
import app.konpeto.konpetomoide.webapp.dom.appendSection
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement

/**
 * 中央ダイアログ（`dialog-overlay / dialog-card / dialog-title / dialog-message`）。
 * DOM 構造は Konpainter の実証済み構造と同一。カスタム内容（入力欄など）は [card] へ
 * 呼び出し順どおり append する（ボタンは [button] が後から下に足す）。
 *
 * @param parent 張り出し先
 * @param title `dialog-title` の見出し
 * @param message 初期メッセージ。動的に変える場合は [messageEl] へ後から書く
 * @param onScrimClick オーバーレイ直タップ（カード外）の動作。省略すると裏タップで閉じない
 *   （KP の「取り込み方法」ダイアログは裏タップ不可の実挙動があったため、挙動は渡す側が選ぶ）
 */
public class Dialog(
    parent: HTMLElement,
    title: String,
    message: String? = null,
    onScrimClick: (() -> Unit)? = null,
) {
    /** 裏暗転（`.dialog-overlay`）。`is-open` クラスで開閉する。 */
    public val overlay: HTMLElement = parent.appendSection("dialog-overlay")

    /** カード（`.dialog-card`）。カスタム内容の append 先（タイトル・メッセージの下に足される）。 */
    public val card: HTMLElement = overlay.appendSection("dialog-card")

    /** タイトル要素。 */
    public val titleEl: HTMLElement = card.appendHeading("dialog-title").also { it.textContent = title }

    /** メッセージ行（`.dialog-message`）。常に生成される（初期空も可）。 */
    public val messageEl: HTMLElement = card.appendParagraph("dialog-message").also { it.textContent = message ?: "" }

    init {
        if (onScrimClick != null) {
            overlay.addEventListener("click", { ev ->
                // カード内タップ（バブリング）は「カード外を踏んだ」ではない
                if (ev.target == overlay) {
                    onScrimClick()
                }
            })
        }
    }

    /** カード末尾にボタンを 1 個足す（呼び出し順が DOM 順＝表示順）。 */
    public fun button(
        label: String,
        className: String = "button-ghost",
    ): HTMLButtonElement =
        card.appendButton(label, className)

    public fun open() {
        overlay.classList.add("is-open")
    }

    public fun close() {
        overlay.classList.remove("is-open")
    }

    /** 状態同期から叩く開閉。 */
    public fun setOpen(
        open: Boolean,
    ) {
        overlay.classList.toggle("is-open", open)
    }
}
