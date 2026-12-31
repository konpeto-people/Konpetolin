package app.konpetolin.ui.router

import kotlinx.browser.window
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/*
 * HashRouter のブラウザテスト（Karma + 実 Chrome・明示実行のみ）。
 *
 * 実行: `./gradlew :konpetolin-ui:wasmJsBrowserTest -Pkonpetolin.browserTests=true`
 * （既定は無効。build / CI は Chrome 無しで緑のまま・D-12 方針は維持）
 *
 * **なぜここだけブラウザが要るか**: `window.location.hash` の正規化（`#` の自動付与）と
 * `hashchange` の購読は jvmTest の口が届かない。ブラウザが非同期で投げる hashchange の
 * 配信自体は KBR の仕事なので検証せず、**同期に observable な契約**だけを 1 JS ターン内で
 * 固める（`hashchange` は自前で dispatch して同期に起こす）。
 */

/** `hashchange` を同期的に発火させる（ブラウザの非同期配信を待たずに router の購読口を試す）。 */
private fun fireHashChange(): Unit =
    js("window.dispatchEvent(new HashChangeEvent('hashchange'))")

class HashRouterBrowserTest {
    /** parse に生 hash（`#` 含み）が渡ることを記録する identity ルータ（アプリの型を知らない契約の検査） */
    private fun identityRouter(parsed: MutableList<String>): HashRouter<String> =
        HashRouter(
            parse = { hash ->
                parsed.add(hash)
                hash
            },
            toHash = { it },
        )

    @AfterTest
    fun tearDown() {
        // hash はテスト間で残る（Karma の同一ページを共有）→ 毎回空に戻す
        window.location.hash = ""
    }

    @Test
    fun initialRouteParsesRawHashIncludingPound() {
        window.location.hash = "#/page/x"
        val parsed = mutableListOf<String>()
        val router = identityRouter(parsed)

        // parse には `#` を含んだ生 hash がそのまま渡る（解釈は呼び出し側・D-P6f）
        assertEquals("#/page/x", router.route.value)
        assertEquals(listOf("#/page/x"), parsed)
    }

    @Test
    fun emptyHashParsesAsEmptyStringWithoutPound() {
        window.location.hash = ""
        val parsed = mutableListOf<String>()
        identityRouter(parsed)

        // 起動時 hash 無しは `#` ですら渡らない（空文字）。既定画面フォールバックは parse の仕事
        assertEquals(listOf(""), parsed)
    }

    @Test
    fun navigateNormalizesLeadingPoundEitherWay() {
        val parsed = mutableListOf<String>()
        val router = identityRouter(parsed)
        router.start()

        // toHash が `#` 付きでも無しでも、location.hash はブラウザ正規化で `#/…` になる
        // （removePrefix の効き方の境界。どちらの書き方も実アプリにある）
        router.navigate("#/b")
        assertEquals("#/b", window.location.hash)
        router.navigate("/c")
        assertEquals("#/c", window.location.hash)
    }

    @Test
    fun sameTargetUpdatesRouteWithoutCallingParse() {
        window.location.hash = "#/a"
        val parsed = mutableListOf<String>()
        val router = identityRouter(parsed)
        router.start()

        // 同じ場所へ navigate: location.hash を触らず route だけその場で書く契約。
        // parse をもう一度呼ぶ作りにすると「同じ画面の組み直し」が黙って走る
        router.navigate("#/a")
        assertEquals("#/a", router.route.value)
        assertEquals(listOf("#/a"), parsed)
    }

    @Test
    fun dispatchedHashChangeSyncsRoute() {
        val parsed = mutableListOf<String>()
        val router = identityRouter(parsed)
        router.start()

        // 戻る/進むやリンク踏みを模擬: URL が変わったあと hashchange が走れば route が追従する
        window.location.hash = "#/x"
        fireHashChange()
        assertEquals("#/x", router.route.value)
    }

    @Test
    fun hashChangeWithoutStartDoesNotMoveRoute() {
        val parsed = mutableListOf<String>()
        val router = identityRouter(parsed)
        // start() しない（購読していない）状態

        window.location.hash = "#/z"
        fireHashChange()
        // 初期値（空）のまま。start を忘れた画面が route で動かないことの固定
        assertEquals("", router.route.value)
    }
}
