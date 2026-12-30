package app.konpetolin.js

import kotlinx.browser.window
import org.w3c.files.Blob
import kotlin.js.JsAny

/*
 * IndexedDB を wasm から叩く宣言（K1-3・`JsGlue.kt` の wasm↔JS 宣言の続き）。
 *
 * 分割（2026-12-30・code-style 400 行の合図）: 完了待ちは `IdbAwait.kt`、
 * `window.JSON`/`window.Date` の橋は `JsGlobalsGlue.kt`。同じ `js` パッケージなので呼び出し側は無変更。
 *
 * **`kotlinx-browser` 0.5.0 は IndexedDB を 1 個も宣言していない**（klib を確認: `package_org.w3c.dom.idb`
 * が無い）。なので必要な形だけをここに書く。置き場所は `js` にまとめる（散らすと W3C 仕様単位の宣言と同じ轍を踏む）。
 *
 * ## Kotlin 2.4.21 / wasmJs で測った制約（2026-11-21）
 *
 * - **`String` は `JsAny` のサブタイプではない**（`JsArray<String>` は型引数違反、
 *   `jsAny.unsafeCast<String>()` は receiver 不一致で通らない）。**JS の文字列は external 宣言の
 *   型として `String` と書いて境界で変換させる**のが唯一の通り道（`kotlinx-browser` の
 *   `createElement(tagName: String)` と同じ）
 * - 同じ理由で **`JsArray` の要素を 1 個ずつ `String` で読む方法が無い**。なので**一覧の受け取りは
 *   `JSON.stringify` して 1 本の文字列で受ける**（`jsJsonStringify`。**割るのは呼び出し側**）
 * - **Kotlin 側から JS のオブジェクトリテラルを書けない**（`@JsFun` はこのバージョンに無い）。
 *   ただし **`JSON.parse("{}")` で空オブジェクトを作ってプロパティを代入すれば作れる**（[jsJsonParse]。
 *   K1-5 で実測）。これで `{key, cachedAt, blob}` の行（TS 側と同じ形）が載せられるようになった。
 *   **数値は `Double` で読む**こと（wasm の `Long` は JS の number とinteropしない。epoch ms は
 *   i32 に収まらないので [PhotoRow.cachedAt] も `Double`）
 * - コールバックは `var onsuccess: ((JsAny) -> Unit)?` の形で宣言でき、**Kotlin の lambda がそのまま
 *   JS 側の関数として呼ばれる**（**2026-11-21 の実測で発火を確認**。K0-2 では「コンパイルは通るが
 *   実行時は未実測」だった所の答え合わせ）
 * - **`result` は `onsuccess` を待ってから読む**（待たずに読むと `undefined` で 0 行・実測で出た NG）。
 *   待つ口が [awaitResult] / [awaitDone] / [awaitRow] / [awaitDatabase]（`IdbAwait.kt`）
 * - **同じ JS オブジェクトを別の型で読みたい**（`IDBRequest` → 行を読む口）ときは
 *   [IdbRowResult] のように**もう 1 個宣言して `unsafeCast` する**。`kotlinx-browser` 側の型
 *   （`RenderingContext` など）は `JsAny` を継いでいないので**そこから言い直すことはできない**
 *   （このライブラリ自身が言い直す手は `DomGlue.kt`）
 */

/** `window.indexedDB`（`kotlinx-browser` は未宣言）。 */
external interface IdbGlobal : JsAny {
    /** IDB が無いブラウザ・非 secure context では `undefined` → `null`。 */
    val indexedDB: IdbFactory?
}

/** `IDBFactory`。 */
external interface IdbFactory : JsAny {
    /**
     * DB を開く（`version` を上げると `onupgradeneeded` が走る）。
     *
     * @param name DB 名
     * @param version version（JS 側は `Double`）
     * @return 開くリクエスト
     */
    fun open(
        name: String,
        version: Double,
    ): IdbOpenRequest
}

/** `IDBOpenDBRequest`。 */
external interface IdbOpenRequest : JsAny {
    /** 開けたら呼ばれる。*/
    var onsuccess: ((JsAny) -> Unit)?

    /** 失敗（`VersionError` など）で呼ばれる。*/
    var onerror: ((JsAny) -> Unit)?

    /** 古い version を開いたままのタブに邪魔されて待たされるとき呼ばれる。*/
    var onblocked: ((JsAny) -> Unit)?

    /** 作成・更新の必要なときに呼ばれる。*/
    var onupgradeneeded: ((JsAny) -> Unit)?

    /** 開けた DB。 */
    val result: JsAny?

    /** 失敗理由。 */
    val error: JsAny?
}

/** `IDBVersionChangeEvent`（`onupgradeneeded` に載る）。 */
external interface IdbVersionEvent : JsAny {
    /** リクエスト（`result` に開いている DB が載る）。 */
    val target: JsAny?

    /** 入っていた version（新規は 0）。 */
    val oldVersion: Double?
}

/** `IDBObjectStoreNames`（`DOMStringList` 相当）。 */
external interface IdbStringList : JsAny {
    /**
     * その名前のストアが存在するか。
     *
     * @param name ストア名
     * @return 在れば true
     */
    fun contains(name: String): Boolean
}

/** `IDBDatabase`。 */
external interface IdbDatabase : JsAny {
    /** 今この DB に存在するストア名。 */
    val objectStoreNames: IdbStringList?

    /**
     * ストアを作る（`onupgradeneeded` の中でだけ呼べる）。
     *
     * @param name ストア名
     * @return 作ったストア（**使わずにそのまま捨てる**。後から取る必要が無い）
     */
    fun createObjectStore(name: String): JsAny?

    /**
     * トランザクションを開く。**ストア名は文字列 1 個で渡す**（JS は配列も取るが、
     * wasm 側から JS の配列を作らないので 1 個ずつ開く）。
     *
     * @param storeName ストア名
     * @param mode `readonly` / `readwrite`
     * @return トランザクション
     */
    fun transaction(
        storeName: String,
        mode: String,
    ): IdbTransaction?
}

/** `IDBTransaction`。 */
external interface IdbTransaction : JsAny {
    /**
     * ストアを引く。
     *
     * @param name ストア名
     * @return ストア（**リクエストを投げるだけ投げる**ので、ここで得たものは使い捨て）
     */
    fun objectStore(name: String): IdbObjectStore?
}

/** `IDBObjectStore`（**文字列を読む口**）。 */
external interface IdbObjectStore : JsAny {
    /**
     * 文字列を書く（同じ鍵なら上書き）。
     *
     * @param value 書く文字列（アルバム行は `AlbumCodec` の JSON）
     * @param key 鍵
     * @return 完了リクエスト
     */
    fun put(
        value: String,
        key: String,
    ): IdbRequest

    /**
     * 全行を読む。
     *
     * **要素を 1 個ずつ Kotlin の `String` で読む方法が wasm に無い**ので、まとめて
     * [jsJsonStringify] に通す（上の注）
     *
     * @return 完了リクエスト（`result` は JS の配列）
     */
    fun getAll(): IdbRequest

    /**
     * 1 行消す。
     *
     * @param key 鍵
     * @return 完了リクエスト
     */
    fun delete(key: String): IdbRequest
}

/** `IDBObjectStore`（**Blob を読む口**。同じ JS オブジェクトの別の読み直し）。 */
external interface IdbBlobStore : JsAny {
    /**
     * 値を書く（同じ鍵なら上書き）。
     *
     * **`JsAny` で受けている**のは、`photos` ストアに載せるのが **`Blob` 単体ではなく
     * [PhotoRow]（`Blob` を積んだ行）**だから（K1-5）。TS 側と同じ形にすると LRU の
     * 「いつ入れたか」が行と一緒に残る（`data/IdbPhotoCache.kt`）
     *
     * @param value 書く値（[PhotoRow] など。structured clone できるもの）
     * @param key 鍵
     * @return 完了リクエスト
     */
    fun put(
        value: JsAny,
        key: String,
    ): IdbRequest

    /**
     * Blob 1 行を読む。
     *
     * @param key 鍵
     * @return 完了リクエスト
     */
    fun get(key: String): IdbRequest

    /**
     * 全行を読む（**実体をデシリアライズする**ので掃除のときだけ）。
     *
     * @return 完了リクエスト（`result` は JS の配列 → [jsJsonStringify] で 1 本の文字列に受ける）
     */
    fun getAll(): IdbRequest

    /**
     * 全行の**鍵だけ**読む（実体はデシリアライズしない）。
     *
     * @return 完了リクエスト（`result` は JS の配列）
     */
    fun getAllKeys(): IdbRequest

    /**
     * 1 行消す。
     *
     * @param key 鍵
     * @return 完了リクエスト
     */
    fun delete(key: String): IdbRequest
}

/**
 * `photos` ストア 1 行の形（`{key, cachedAt, blob}`）。
 *
 * **作り方は [newPhotoRow]**（リテラルを書けないので `JSON.parse` を使う）。
 * [key] を行にも持たせるのは、掃除で `getAll()` したとき**鍵を知らない**と削除の指示を出せないから
 * （`getAllKeys()` だと `cachedAt` が読めない）
 *
 * 行に `Blob` を入れると `JSON.stringify` では `{}` になるが、**掃除は鍵と時刻しか見ないので**
 * 実体は写らない（掃除は呼び出し側が鍵を渡して行う）。TS 側は `photoId` / `variant` も行に載せていたが、
 * ここは鍵 `photoId:variant` から読む（余計な 2 個を持つと鍵と食い違う）
 */
external interface PhotoRow : JsAny {
    /** 鍵（`photoId:variant`）。作る側と読む側で同じ組み立てをする。 */
    var key: String

    /** 手元に入れた時刻（epoch ms）。**JS の number なので `Double`**（`Long` は境界を越えない）。LRU 順に使う */
    var cachedAt: Double

    /** 実体。 */
    var blob: Blob?
}

/** `IDBRequest`（完了・結果を待つだけ）。 */
external interface IdbRequest : JsAny {
    /** 完了したら呼ばれる。*/
    var onsuccess: ((JsAny) -> Unit)?

    /** 失敗したら呼ばれる。*/
    var onerror: ((JsAny) -> Unit)?

    /** 結果。 */
    val result: JsAny?

    /** 失敗理由。 */
    val error: JsAny?
}

/** `IDBRequest` の**保存行（[PhotoRow]）を読む読み直し**。 */
external interface IdbRowResult : JsAny {
    /** 完了したら呼ばれる。*/
    var onsuccess: ((JsAny) -> Unit)?

    /** 失敗したら呼ばれる。*/
    var onerror: ((JsAny) -> Unit)?

    /** 読めた行。無い・`Blob` 単体の旧行なら `null`。 */
    val result: PhotoRow?

    /** 失敗理由。 */
    val error: JsAny?
}

/**
 * このブラウザの `IDBFactory`。
 *
 * @return 無いブラウザ（と非 secure context）は `null`
 */
fun idbFactory(): IdbFactory? =
    runCatching { window.unsafeCast<IdbGlobal>().indexedDB }.getOrNull()

/** 空オブジェクトの JSON（[newPhotoRow] の作り皿）。 */
private const val EMPTY_OBJECT_JSON = "{}"

/**
 * 写真キャッシュの 1 行（`{key, cachedAt, blob}`）を作る。
 *
 * **作り置きした JSON を `JSON.parse` して、プロパティを 3 個代入する**（リテラルが書けないので）。
 * 鍵を JSON に埋めないのは、写真 id に `"` が混入したときに JSON を壊すから（代入なら安全）
 *
 * @param key 鍵（`photoId:variant`）
 * @param cachedAtMillis 手元に入れた時刻（epoch ms・[epochMillis]）
 * @param blob 実体
 * @return 作った行。`JSON` が使えない環境は `null`
 */
fun newPhotoRow(
    key: String,
    cachedAtMillis: Double,
    blob: Blob,
): PhotoRow? =
    runCatching {
        jsJsonParse(EMPTY_OBJECT_JSON)?.unsafeCast<PhotoRow>()?.apply {
            this.key = key
            this.cachedAt = cachedAtMillis
            this.blob = blob
        }
    }.getOrNull()
