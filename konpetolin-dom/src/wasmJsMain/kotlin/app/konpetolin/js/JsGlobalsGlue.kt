package app.konpetolin.js

import kotlinx.browser.window
import kotlin.js.JsAny

/*
 * `window.JSON` と `window.Date` という **JS グローバル 2 個の橋**（`IdbGlue.kt` から分けた続編）。
 *
 * IndexedDB の宣言とは別物だが、wasm↔JS の約束（JS グローバルは `window` 経由でしか引けない・
 * `String` は `JsAny` のサブタイプではない・壊れた入力は `runCatching` で `null`）は同一なので
 * 同じ `js` パッケージに置く。参照実装の注記は `IdbGlue.kt` 冒頭。
 */

/** `window.JSON`（一覧を受け取る唯一の口。`IdbGlue.kt` の注）。 */
external interface JsonGlobal : JsAny {
    /**
     * `JSON` オブジェクト。
     *
     * **JS 側のグローバル名そのまま**なので小文字化できない（小文字にすると別物を見て `null` になる）
     */
    @Suppress("ktlint:standard:property-naming")
    val JSON: JsonBridge?
}

/** `JSON` オブジェクト。 */
external interface JsonBridge : JsAny {
    /**
     * JS の値を JSON 文字列に落とす。
     *
     * @param value 落とす値（配列でも何でも）
     * @return JSON 文字列。**循環参照などでは `undefined` → `null`**
     */
    fun stringify(value: JsAny?): String?

    /**
     * JSON 文字列を JS の値に直す（**オブジェクトを作る唯一の口**）。
     *
     * @param text JSON 文字列
     * @return 直した値。壊れた文字列は例外になる（[jsJsonParse] が `runCatching` で包む）
     */
    fun parse(text: String): JsAny?
}

/** `window.Date`（**JS のグローバルは `window` 経由でしか引けない**。`indexedDB` と同じ手）。 */
external interface DateGlobal : JsAny {
    /**
     * `Date` コンストラクタ。
     *
     * **JS 側の名前そのまま**なので小文字化できない
     */
    @Suppress("ktlint:standard:property-naming")
    val Date: DateBridge?
}

/** `Date` コンストラクタ（`now()` だけ）。 */
external interface DateBridge : JsAny {
    /**
     * 今の時刻を epoch ms で返す。
     *
     * @return epoch ms。**`Double`**（wasm の `Long` は JS の number とinteropしない・実測で落ちる）
     */
    fun now(): Double
}

/**
 * JS の値（たいてい配列）を JSON 文字列 1 本で受け取る。
 *
 * wasm 側は JS 配列の要素を Kotlin の型で 1 個ずつ読めない（`IdbGlue.kt` の注）。**割るのは呼び出し側**
 * （この土台は JSON の意味を知らない）
 *
 * @param value 渡す JS の値
 * @return JSON 文字列。取れなければ `null`
 */
fun jsJsonStringify(value: JsAny?): String? =
    runCatching { window.unsafeCast<JsonGlobal>().JSON?.stringify(value) }.getOrNull()

/**
 * JSON 文字列を JS の値に直す（**Kotlin 側から JS オブジェクトを作る唯一の口**）。
 *
 * `@JsFun` が無いのでリテラルは書けないが、`JSON.parse("{}")` は通る（K1-5 実測）。
 * 作ったオブジェクトには external 宣言の `var` でプロパティを足せる → `IdbGlue.kt` の `newPhotoRow`
 *
 * @param text JSON 文字列
 * @return 直した値。壊れていれば `null`
 */
fun jsJsonParse(text: String): JsAny? =
    runCatching { window.unsafeCast<JsonGlobal>().JSON?.parse(text) }.getOrNull()

/**
 * 今の時刻（epoch ms）。
 *
 * **LRU の順はリロードを跨がないと意味が無い**ので、`TimeSource.Monotonic` ではダメで
 * JS の壁時計を見る（`kotlinx-datetime` は入れていない・依存を増やさない方針）
 *
 * @return epoch ms。`Date` が取れない環境は 0（＝一番古い扱い。掃除は「捨てる側」に倒れる）
 */
fun epochMillis(): Double =
    runCatching { window.unsafeCast<DateGlobal>().Date?.now() }.getOrNull() ?: 0.0
