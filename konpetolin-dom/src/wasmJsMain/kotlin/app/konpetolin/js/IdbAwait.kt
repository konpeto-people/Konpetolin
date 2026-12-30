package app.konpetolin.js

import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.js.JsAny

/*
 * IndexedDB リクエストの**完了待ちと読み直し**（`IdbGlue.kt` の宣言側の続き）。
 *
 * 「`result` は `onsuccess` を待ってから読む」実測制約（`IdbGlue.kt` 冒頭の注）があるので、
 * 待つ口をここに集める。宣言と分けたのは責務の違い ―― こっちは Kotlin 側の待ち方、
 * あっちは W3C 仕様の写し。
 */

/**
 * リクエストの完了を待って結果を返す。
 *
 * **失敗は `null` に丸める**。IDB が開けない・書けない環境で
 * 画面に通信エラーを出さないための約束で、ここが例外を投げると失敗が画面に「保存失敗」として出ることになる
 *
 * @receiver 待つリクエスト
 * @return 結果。失敗・結果無しは `null`
 */
suspend fun IdbRequest.awaitResult(): JsAny? =
    suspendCoroutine { continuation ->
        onsuccess = { continuation.resume(runCatching { result }.getOrNull()) }
        onerror = { continuation.resume(null) }
    }

/**
 * リクエストの完了を待つ（結果を使わない書き込み・削除）。
 *
 * @receiver 待つリクエスト
 * @return 成功なら true
 */
suspend fun IdbRequest.awaitDone(): Boolean =
    suspendCoroutine { continuation ->
        onsuccess = { continuation.resume(true) }
        onerror = { continuation.resume(false) }
    }

/**
 * リクエストの完了を待って保存行（[PhotoRow]）を読む。
 *
 * @receiver 行を読む読み直しにしたリクエスト
 * @return 読めた行。行が無い・失敗は `null`
 */
suspend fun IdbRowResult.awaitRow(): PhotoRow? =
    suspendCoroutine { continuation ->
        onsuccess = { continuation.resume(runCatching { result }.getOrNull()) }
        onerror = { continuation.resume(null) }
    }

/**
 * 開くリクエストを待って DB を返す。
 *
 * @receiver 開くリクエスト
 * @return 開けた DB。失敗・他タブにブロックされた場合は `null`
 */
suspend fun IdbOpenRequest.awaitDatabase(): JsAny? =
    suspendCoroutine { continuation ->
        onsuccess = { continuation.resume(runCatching { result }.getOrNull()) }
        onerror = { continuation.resume(null) }
        // 古い version を開いたままのタブがあると `onblocked` で止まる。「キャッシュが無い」で進める
        onblocked = { continuation.resume(null) }
    }

/**
 * `onupgradeneeded` のイベントから開いている DB を引く。
 *
 * @param event `onupgradeneeded` に載ったイベント
 * @return DB。取れなければ `null`
 */
fun IdbVersionEvent.database(): JsAny? =
    runCatching {
        target?.unsafeCast<IdbOpenRequest>()?.result
    }.getOrNull()

/**
 * `IDBDatabase` として言い直す（`JsAny` で受け取った DB を使う唯一の口）。
 *
 * @receiver `IdbOpenRequest.result`
 * @return 言い直した DB
 */
fun JsAny.asIdbDatabase(): IdbDatabase =
    unsafeCast<IdbDatabase>()

/**
 * リクエストを**保存行を読む読み直し**に言い直す。
 *
 * @receiver 読むリクエスト
 * @return 行を見るリクエスト
 */
fun IdbRequest.asRowResult(): IdbRowResult =
    unsafeCast<IdbRowResult>()
