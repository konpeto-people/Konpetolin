package app.konpetolin.ui.router

import app.konpeto.konpetomoide.webapp.reactive.MutableSignal
import app.konpeto.konpetomoide.webapp.reactive.signalOf
import kotlinx.browser.window

/*
 * 汎用 hash ルータ（P6.4・決定 D-P6f）。Konpetomoide の `Router.kt`（K2-1）から
 * **アプリの画面型を知らない部分だけ**を抽出した移管品。
 *
 * **hash にする理由**（KM 判断 D-11 の継承）: history API は SPA fallback が要る上、
 * WKWebView は `file://` origin で `pushState` が落ちる。hash なら単一の `index.html` を
 * dist / dev / WebView シェルの 3 形態にそのまま配れる。
 *
 * **境界**: URL 文字列 ⇄ 画面型の変換（`parse` / `toHash`）は呼び出し側が持つ
 * （純ロジックとしてアプリ側でテストする。土台はアプリの型を知らない）。
 * ここが持つのは `window.location.hash` と `hashchange` の口だけ。
 */

/**
 * `location.hash` ⇄ [T] の路由。[route] を見た effect で画面を差し替える。
 *
 * 起動時に [start] を 1 回呼べば、以降はリンク（`href="#/…"`）を踏んでも [navigate] を呼んでも
 * ブラウザの「戻る」で戻っても [route] が動く。
 *
 * @param parse `location.hash`（`#` を含んだまま）を画面型へ。読めない hash の扱い（既定画面など）は呼び出し側
 * @param toHash 画面型を hash 文字列へ（先頭 `#` 付きで返しても [navigate] で外れる）
 */
class HashRouter<T>(
    private val parse: (String) -> T,
    private val toHash: (T) -> String,
) {
    /** 現在の画面。起動時 hash を読んで初期値にする（**ここで `window` を触るので wasm 専用**）。 */
    val route: MutableSignal<T> = signalOf(parse(window.location.hash))

    /** `hashchange` を購読する（**起動時に 1 回**）。 */
    fun start() {
        window.addEventListener("hashchange") { sync() }
    }

    /**
     * 画面を移す（履歴に 1 件積もるので**ブラウザの「戻る」が効く**）。
     *
     * 同じ場所へ行くときは `location.hash` を触らない（同じ値を代入しても `hashchange` が返らないので、
     * 描き直しだけその場で起こす）。
     */
    fun navigate(to: T) {
        val target = toHash(to)
        if (window.location.hash == target) {
            route.value = to
            return
        }
        window.location.hash = target.removePrefix("#")
    }

    /** URL を読み直して [route] に写す（`#` を含んだまま渡す。解釈は `parse` の仕事）。 */
    private fun sync() {
        route.value = parse(window.location.hash)
    }
}
