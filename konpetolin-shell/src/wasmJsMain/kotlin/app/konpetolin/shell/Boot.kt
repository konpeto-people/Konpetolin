package app.konpetolin.shell

import app.konpeto.konpetomoide.webapp.dom.appendPre
import app.konpeto.konpetomoide.webapp.dom.elementById
import org.w3c.dom.HTMLElement

/**
 * wasm アプリの起動足場（P4・重複 D4 の框架化）。
 *
 * Konpetomoide / Konpainter の `Main.kt` がまったく同じ判断で持っていた型をそのまま移す:
 * `#root` を取り、`mount` を走り、**落ちたら白い（まっ青の）画面にしない** ―― wasm の例外は
 * devtools を開かないと読めないので、起きた場所が画面に出る方が速い。
 * 失敗行のクラスは `boot-error`（`css/base.css` に色がある）。
 *
 * @param root 画面の張り出し先（`mount` が中身を差し替える前提）
 */
public fun konpetolinBoot(root: HTMLElement, mount: () -> Unit) {
    runCatching { mount() }.onFailure { failure ->
        root.appendPre("boot-error").textContent = "起動に失敗しました: ${failure.message}"
    }
}

/** ID 版（既定 `root`）。`konpetolinBoot(elementById("root")) { ... }` の省略形。 */
public fun konpetolinBoot(rootId: String = "root", mount: (HTMLElement) -> Unit) {
    val root = elementById(rootId)
    konpetolinBoot(root) { mount(root) }
}
