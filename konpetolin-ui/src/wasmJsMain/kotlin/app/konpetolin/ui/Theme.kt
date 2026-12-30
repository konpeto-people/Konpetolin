package app.konpetolin.ui

import app.konpetolin.js.onThemeChange
import app.konpetolin.js.prefersLight
import kotlinx.browser.document

/**
 * `<html>` の `data-theme` をライト／ダークに置く。**テーマ適用の入口はここ 1 本**（P10-③）。
 *
 * 配色は `tokens.css` の `:root`（ライト既定）と `html[data-theme=dark]`（ダーク 1 枚）が持つので、
 * ここが扱うのは属性文字列を置くだけ。`<html>` が無い環境（テスト・異常時）は何もしない。
 *
 * @param light ライトなら `true`（計測は呼び出し側。ここでは決め打ちしない）
 */
fun applyTheme(light: Boolean) {
    val html = document.documentElement ?: return
    runCatching { html.setAttribute("data-theme", light.dataThemeAttr) }
}

/**
 * **端末のライト／ダークに自動追随**する（P10-④ の入口・システム連動ダーク）。
 *
 * 登録後すぐ 1 回適用し、以後 OS／ブラウザの切り替わりに乗って再適用する。
 * 照合できない環境では「既定（ライト）」のまま動かず dispose だけ返す（画面は止めない）。
 * アプリは起動時に 1 回呼べばよく、保持は呼び出し側の寿命に任せる。
 *
 * @return 後始末の口（呼ぶと `change` リスナを外す）
 */
fun watchSystemTheme(): () -> Unit {
    applyTheme(prefersLight())
    return onThemeChange { applyTheme(prefersLight()) }
}
