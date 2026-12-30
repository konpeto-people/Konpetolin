package app.konpetolin.ui

import app.konpetolin.dom.appendButton
import app.konpetolin.dom.appendDiv
import app.konpetolin.dom.appendHeading
import app.konpetolin.dom.appendParagraph
import app.konpetolin.dom.appendSection
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement

/**
 * 下出しシート化されたダイアログ（`dialog-overlay / dialog-card / dialog-title / dialog-message`）。
 *
 * **中央配置は退役**（P11 B4・決定①「dialog も下出しに変えてよい」）: オーバーレイはシート族と
 * 同一の暗幕幾何、カードは `.sheet` と同一の幾何（フローティング・四隅角丸 18・`--kl-sheet` 地・窓半分スクロール）を
 * `overlays.css` 幾何正書から読む。`is-open` 開閉は `BottomSheet`（`.sheet-scrim`）と同じ機構。
 * z-index（積み順）はアプリ所有のまま（KP styles.css）。カスタム内容（入力欄など）は [card] へ
 * 呼び出し順どおり append し、ボタンは [button] が [.sheet-actions] 操作行へ遅延生成で下に足す
 * （`BottomSheet` と同じ DOM パターン。操作行 sticky・自然幅がそのまま効く）。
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
    /** 暗幕（`.dialog-overlay`）。`is-open` クラスで開閉する。 */
    public val overlay: HTMLElement = parent.appendSection("dialog-overlay")

    /** パネル（`.dialog-card`）。カスタム内容の append 先（タイトル・メッセージの下に足される）。 */
    public val card: HTMLElement = overlay.appendSection("dialog-card")

    /** タイトル要素。 */
    public val titleEl: HTMLElement = card.appendHeading("dialog-title").also { it.textContent = title }

    /** メッセージ行（`.dialog-message`）。常に生成される（初期空も可）。 */
    public val messageEl: HTMLElement = card.appendParagraph("dialog-message").also { it.textContent = message ?: "" }

    /** 操作行（`.sheet-actions`）。最初の [button] 呼び出しで遅延生成される（`BottomSheet` と同じ）。 */
    private var actionsRow: HTMLElement? = null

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

    /** カード末尾の操作行（`.sheet-actions`）にボタンを 1 個足す（呼び出し順が DOM 順＝表示順）。 */
    public fun button(
        label: String,
        className: String = "button-ghost",
    ): HTMLButtonElement {
        val row = actionsRow ?: card.appendDiv("sheet-actions").also { actionsRow = it }
        return row.appendButton(label, className)
    }

    /**
     * 操作行を**縦並び・全幅**にする（正書オプション `.sheet-actions.is-stacked`・P11 B4）。
     *
     * 選択肢が長く個数も多い行（KP の取り込み方法 3 択）用。横並び自然幅が嫌な行だけを
     * 呼ぶ側が選む。操作行はまだボタンが無いときに生成してクラスを付ける（後から足す
     * [button] が同じ行に入り、位置も正しい）。
     */
    public fun stackActions() {
        (actionsRow ?: card.appendDiv("sheet-actions").also { actionsRow = it }).classList.add("is-stacked")
    }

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
