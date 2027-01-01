# kb: wasm の橋（実 DOM / ブラウザ API）の落とし穴

**この文書は土台（`reactive` / `async` / `dom` / `js`）自身の教訓だけ**を書く。主語は
external 宣言・`unsafeCast`・待ち（Promise）・皿・バージョン。

- **アプリ（Konpetomoide）の使い方・画面・保存・用紙で決まったことはアプリ側に書く**。
  ここにアプリの型名や画面名は出さない
- **相互参照しない**（疎結合）。アプリ側の判断番号（`D-*`）や教訓ファイルの節番号も引かない。
  必要なら「呼び出し側がそうしている」まで書く
- 実測で分かったことは**日付と数値つき**で書く。再測の口はアプリ側で、ここには
  結果だけ写す（土台は画面を持たない）
- 番号 `B-n` は**append-only**。移設・追加で振り直さない（アプリ側からこの番号を指すため）

---

## B-1. **`String` は `JsAny` のサブタイプではない**（`unsafeCast<String>` は落ちる）

`unsafeCast` の型引数は `T : JsAny` なので、Promise の解決値（`JsAny`）を `String` に**言い直せない**
（実測: `Candidate 'fun <T : JsAny> JsAny.unsafeCast(): T' is inapplicable because of a receiver type
mismatch`）。`kotlinx-browser` の external 宣言の中に `String` が現れるので「型として使える」が、
**`JsAny` から下りてこない**。

- `external interface` の**引数・戻り値・コールバック引数**に `String` は書ける（kotlinx-browser が
  そうしている）
- しかし `JsAny` からのキャストは `JsAny` サブタイプにしかできない
- → **文字列を読む場所（`Blob.text()` 等）は `JSON.stringify` して 1 本の JSON 文字列で返す**。
  割り方は呼び出し側に任せる（この土台は JSON の意味を知らない・`ClipboardGlue` の `clipboardText` と
  `IdbGlue` の配列読みが同じ手）

## B-2. `DOMException` は型として受けられない／失敗は `name` で割る

`then(ok, err)` の `err` は `JsAny`。**`name` を引く external 宣言**を作って名前だけ取る
（`JsValueGlue.kt` の `jsErrorName`）。既存の `awaitJs()` は失敗を `null` に丸めるので、
**「失敗の中身で挙動が変わる」場所では使えない**:

| 場所 | 名前で見分けるもの |
|---|---|
| `navigator.share` | **`AbortError` ＝ シートを閉じただけ（失敗ではない）** |
| `navigator.clipboard.read` | `NotAllowedError`（拒否）と `NotFoundError`（空）で文言が違う |
| 画像の `load` / `error` | 白紙を防ぐ（`error` は即失敗） |

→ `awaitOrThrow()`（失敗は `JsReject(errorName)` を上げる）を作って、そこに寄せる。
**失敗名を文字列のまま純関数に渡すと、呼び出し側のテストは JVM で走る**（wasm の口をまたがない）。

## B-3. `querySelectorAll` は `ParentNode` のメソッド（`Element` でも `Document` でも同じ）

`document.querySelectorAll(...)` と `el.querySelectorAll(...)` は**同じ `ParentNode` 宣言**から来る。
なので Kotlin 側で列に写す拡張は **`ParentNode` に受ける**（`Element` にすると `document` で使えない
＝ `Elements.kt` の `querySelectorAllList` が `ParentNode` レシーバなのがこの理由）。
`NodeList` は `item(index)` で 1 個ずつ取り出すもの（`asList()` も有るが `List<Node>` なので `Element` へ
言い直す）。

## B-4. `{ once: true }` は options 形なので、boolean 形（`useCapture`）では表現できない

「1 回だけ」受けたい listener があるが、`kotlinx-browser` の `addEventListener(type, cb, Boolean)` は
capture 段の真偽だけ。**options 形の宣言を自分で足すか**（`DomGlue.kt` の `passiveFalseOptions` がその
形）、**`settled` 印＋手動 `removeEventListener`＋`clearTimeout` の保険**で代用する。どちらでも
**先に着いたほうが 1 回だけ終わらせる**作りが要る（保険側は発火しないブラウザ向け）。

## B-5. **`Promise<void>` の `undefined` 解決を非 null `JsAny` で受けて coroutine がハングする**（2026-11-25 実測）

**エラーも出ない**で待ち続ける。`navigator.share()` が `Promise<void>`（解決値が `undefined`）だった。

- `DomGlue.kt` の `JsPromise.then` の `onFulfilled` / `onRejected` を**非 null の `JsAny`** 引数で
  宣言していた
- Kotlin/Wasm は `undefined` を非 null `JsAny` の引数に渡すと**内部で例外にしてコールバックを止める**。
  なので `continuation.resume` が呼ばれず、**待っている coroutine が永久に復帰しない**（例外すら上がらない）
- 直し: **`then` の引数を `((JsAny?) -> Unit)?`**、`awaitJs` / `awaitOrThrow` の `onOk` / `onErr` を
  `(JsAny?) -> Unit` に。**`undefined` → `null` で素通りする**

**教訓**: void 解決の Promise を待つ口は **nullable 受け取りが必須**。`createImageBitmap`（解決値が実体）や
`clipboard.read` は元から効いていたので、**「待ちの口が壊れている」は void 解決のときだけ顕在化する** ――
既存の待ちが通っているからといって `then` の宣言が正しい証拠にはならない。

**切り分け**: 宿主（WebView）の壁なのか実装なのかは、**ブラウザの dev で同じ症状が再現するかを先に見る**。
再現するなら宿主は無関係。

## B-6. JS の配列・皿は `JSON.parse` で作る（2026-11-22 実測）

`@JsFun` が無い（Kotlin 2.4.21 の wasm-js）ので **Kotlin 側にリテラルが書けない**。

- **`JSON.parse("[]")` / `JSON.parse("{}")` を皿にする**（`newJsArray` / `newSharePayload`）。
  **`push` は呼べるが、要素を読むのはまた別**（読むには `length` 等と同じ言い直し口が要る）
- **共有 payload の `text` / `url` は触らない ―― `undefined` のままにする。**`null` を入れると
  **Safari が `navigator.share` を弾く**（`ShareGlue.kt` の実測）。files だけ渡す共有では
  「空文字も `null` も同じ」ではない

## B-7. `ClipboardItem` は `@JsFun` が無いと作れない（2026-11-22 実測）

クリップボードの**書き込み**は、橋として作れる形が無い:

- `ClipboardItem` のコンストラクタを呼ぶ手が無い（`JsGlue.kt` 実測）ので、**JS shim の追加が前提**
- 読み取り（`clipboard.read`）はユーザー操作・権限・例外名に縛られる
- shim を足すかどうかは、**要求が出てから**判断する（無いものを完コピで作らない）

## B-8. 派生を経由する effect が **1 回の代入で 2 回走る**（`flush` 番号で止める）

- **症状**: 派生を経由する effect が 1 回の代入で 2 回走った（`["2/4", "3/9", "3/9"]`）
- **原因**: 反応は走り直すと**自分の依存をもう一度購読に載せる**。通知は購読者の**写し**を回して
  いるので、派生 → 下流の順で走ったあと、元の写しに残っていた下流をもう一度起こす
- **手**: **代入 1 回を数える `flush` 番号**を持ち、反応が「この流れで既に走った」かを印で見る
  （同じ流れでは 1 回だけ）。**派生が値を変えたら新しい流れにする** ―― 忘れると、先に走った
  下流が**古い派生の値で固まる**（下流がもう走らないので直しに来ない）
- **教訓**: 反応の多重実行は「編集画面で指 1 本に反応が 2 回出る」ように効く。**DOM に触れない所で
  緑を出しておく**（`reactive/Signal.kt` の `claimFlush`。回帰テストを `commonTest` に置いた）

## B-9. **反応の核に DOM を入れない**（純 Kotlin にするとテストの口が残る）

**DOM に触れるのは `effectOf` の中だけ**にして、`reactive/`（`ReadSignal` / `Signal` / `derivedOf` /
`effectOf`）は純 Kotlin の `commonMain` に置く。そうでないと **`jvmTest` が走らず、購読漏れ・
多重実行が無検証になる**（wasm 側のテストは Karma + Chrome が要る・`agents.md`「テストと CI」）。

## B-10. **自分で読んだ signal を書く effect は無限に走ってタブが固まる**（入れ子段で止める）

`claimFlush` は「**同じ流れで 2 回走らない**」だけなので、**流れ番号が増え続ける輪**を止められない。
書き込みは次の反応を**今の反応のスタックフレームの内側**で走らせるので、**入れ子段**を数えて
**100 段で例外**にする。**段で見るのが正しい** ―― 流れ番号のカウントだと「別の signal を書く
正当な鎖」と区別できない。**黙って止めない**（黙って中断すると「効いているのに古い画面」になる）。
Solid も circular dependency は例外。使い手の最深は数段なので 100 段は余裕のある値。

## B-11. 例外のあと**段を 0 に戻さないと全反応が止まる**

`finally` で段を 0 に戻す（実測）。戻していないと**例外のあと全反応が即座に同じ例外で止まる**。
壊れた effect は購読に残す（無限ループの本体を直さずに動かす意味が無い）。例外文に
「自分で読んだ signal を書いていないか」「読むだけなら `untracked`」を出す。

## B-12. **派生は後始末の口を返す**（`derivedOf` が `Dispose` を返す）

派生は作った瞬間から**依存を購読し続ける**（読んでいない間も式が走る）のに外す口が無いと、
**画面を渡るたびに積もる**。`DerivedSignal<T> : ReadSignal<T>` が `dispose` を返し、**依存を離すだけ**
（今の値は読める／下流の購読は下流の寿命に任せる）。`dispose` の意味は「**この派生が**上流を
購読するのをやめる」だけ ―― **dispose 後に下流が反応を作っていたら、その下流が再び購読しに
行く**ので派生が走り直すことはない。**既定の自動後始末は作らない** ―― 派生は親 reaction を
持たないので購読の逆引きが要り、`Observers` より大きい改修になる
（回帰テスト `derivedStopsFollowingAfterDispose`）。

## B-13. **`public` の関数が `internal` 型を引数に出すとコンパイルが落ちる**

実測: `Kotlin compiler error: 'public' function exposes its 'internal' parameter type 'Reaction'`
（`EXPOSED_PARAMETER_TYPE`）。購読者の付け外しを共有する `SignalNode` を内側に置きたかったので、
**外に出す型は `ReadSignal` / `MutableSignal` の interface 2 個にして実体は `internal`** にした。
**公開 API の形を決めるのはコンパイラ**なので、公開型を増やしたくなったら最初にぶつかる壁。

---

## B-14. `paste` イベントの橋: `FileList` は配列ではなく `length` + `item(i)`（2026-12-13 実測）

画像のコピーをペーストすると `clipboardData.files` に `File` が載るが、3 つ構造の罠がある。

- `kotlinx-browser` は `ClipboardEvent` / `DataTransfer` / `FileList` を未宣言 → `PasteGlue.kt` で
  **必要な口だけ言い直す**（`clipboardData` / `files` / `getData` / `length` / `item`）
- `FileList` は **JS 配列ではない**（`JsArray` に cast しても要素が読めない）。安全な口は
  `length` + `item(i)`（DOM の `input.files?.item(0)` と同じ実測済み形）
- `DataTransfer` の中身は **`paste` イベントの最中しか有効でない**（イベント終了後に空になる・仕様）。
  `pasteFiles` / `pasteText` は**同期で呼ぶ**こと。非同期に引き回す設計にしない

背景（iOS 実測・2026-12-13）: `clipboard.read()` は `image/png` を含まないコピー（HEIC / JPEG 由来）から
画像を引けない（WebKit の `Clipboard::getType()` が型名簿に無い型を拒否し、画像変換も `image/png` 分岐
しか持たない）。**編集パイプラインのペースト（長押し → Paste）は HEIC でも通る**ので、`paste` イベントが
唯一の逃げ道になる

---

## B-15. JS クラスは `new` できない ―― `Reflect.construct` が唯一の口（2026-12-29・コンパイル実測）

B-7 の「コンストラクタを呼ぶ手が無い」への答え。**グローバルからクラス実体を引いて
`Reflect.construct(ctor, args)` を呼ぶ**（`JsValueGlue.jsConstruct`）。

- `js()` / `@JsFun` が無い Kotlin 2.4.21 wasm-js では external クラスのコンストラクタを直接呼べない。
  kotlinx-browser が**宣言済みでも同じ**（`EventSource` は external クラス宣言で `new` の口が無い）。
  `EventSource` / `RTCPeerConnection` / `SpeechRecognition` は全部この手で作る
- クラス実体は `window.unsafeCast<…>().EventSource` 形の `JsAny?` 読み（`PointerEvent` と同じ実在確認）。
  **JS クラス名は小文字化できない**（別物を見て常に `null`）
- kotlinx-browser 宣言済みの `getUserMedia` も、constraints 皿（`MediaStreamConstraints`）が
  wasm 側から作れない形なので**言い直し側に寄せる**（`MediaGlue`）。宣言がある＝使える、ではない
- **ブラウザ実測は呼び出し側待ち**（この repo は画面を持たない）。`Reflect` の実在は現代ブラウザで問題ない

## B-16. `String` は `JsAny` 皿に載らない ―― 言い直し側に型付き `push` を置く（2026-12-29）

`Reflect.construct` の args 配列に URL を入れようとして踏んだ（B-1 の続編）。

- `newJsArray()` の `JsArray<JsAny?>` への push は `pushJs(item: JsAny?)` で、**`String` は渡せない**
  （`String` は `JsAny` のサブタイプではない）
- **external 宣言の引数には `String` が書ける**ので、`fun push(item: String)` の言い直し
  （`JsStringPushableArray` / `jsArgsOf`）で文字列だけ通す
- 同款の穴: SDP など**改行と引用符だらけの文字列を JSON 文字列に埋め込むと壊れる** ―― 皿は
  `JSON.parse("{}")` に**プロパティ代入で**載せる（`RtcGlue.DescriptionPlate`）。鍵の値を JSON に
  埋めない `IdbGlue.newPhotoRow` の教訓と同じ

---

## B-17. **`style.display` の表示切替は flex 親を殺す ―― `hidden` 属性を使え**（2026-12-30・プレゼン参加画面実測）

React 移植で `form.style.display = "block"`（非表示 `"none"`）を出しかたにしていたら、
**インラインスタイルはスタイルシートより強い**ため `.pad-form { display: flex; gap: … }` が
起動から永遠に `block`（gap 無効）だった。子要素は全部 0px で詰まり、ボタンが大きくなるまで
露見しなかった（React 版も同じ書き方だったので latent）。

- 出しかた・隠しかたは **`hidden` 属性**（`el.hidden = true/false`）。UA の `display:none` が
  効いて、解除すればスタイルシートの display がそのまま復活する
- 詰まったら CSS を疑う前に **computed style とインライン style をCDPで実測**する
  （`getComputedStyle` と `getAttribute("style")` を並べて見る）。matched rules に勝ちルールが
  無いならインライン/`!important` の疑い
- デフォルトが `block` の要素（`p` など）への `style.display="block"` は無害だが、
  **flex/grid を組んでいる要素の子**では触らない方が無難

## B-18. **hidden タブでの CDP 撮証: transition は凍り、スクショは永遠に移動前**（2026-12-30 実測）

`document.visibilityState === "hidden"`（バックグラウンドタブ）の Chrome は **transition を進めない**。

- `translateX(100%)` を inline に設定済みでも、1.5s 待っても `getComputedStyle` の transform は
  始点値（identity）のまま。`Page.captureScreenshot` も移動前の姿を返す（強制ペイントはされるが
  transition のタイムラインは動かない）
- 「ピルが動かない部品バグ」と誤認して 30 分溶かした。** animation 要素が動かないときはまず
  `visibilityState` を見る**
- 最終位置の検証は `el.style.transition = "none"`（即座に最終値へ飛ぶ）か、タブを前面に出して撮る
- DOM の inline style・layout 自体は正常（`getAttribute("style")` に値は入っている）。
  疑う順序: inline style 有無 → visibilityState → transition 凍結

---

## B-19. **SW は origin(ポート)単位で残る。dev 差し替え検証が全部旧表示になる**（2026-12-30 実測）

`localhost:8080` で一度本番（`sw.js` あり）を配信した origin には、**Service Worker の登録と precache が
居座る**。同じポートに SW なしの dev を立てても、ブラウザのページは SW に制御されたまま =
**precache された旧 CSS/旧 wasm を返し続ける**。`Network.setCacheDisabled` も HTTP キャッシュの無効化で
**SW は素通りしない**。

- 検証前に必ず: `navigator.serviceWorker.getRegistrations()` を全 unregister + `caches.keys()` を全 delete
  してから reload（CDP スクリプトなら `Runtime.evaluate` で 1 発）
- **ポートを変えるのも手**（SW は origin 単位なので新ポートは無垢。ただし使い回すとまた汚れる）
- 見分け: `curl` は新しいうちにブラウザだけ古い → SW 疑い（HTTP キャッシュなら curl も古い）
- 類似の罠 3 兄弟: ①HTTP キャッシュ（`setCacheDisabled` で解消）②hidden タブの transition 凍結（§B-18）
  ③SW precache（本項）。**「反映されていない」を見たらこの順で疑う**

---

## 移設の記録（append-only）

- **2026-11-26**: アプリ側 `doc/kb-kmp-webview.md` **§17（出力で踏んだ JS 口）の橋部分**
  （17-1〜17-5 / 17-8 / 17-9）を移設 → §B-1〜§B-7。**アプリ側には旧番号のポインタを
  残してある**ので既存の `§17-x` 参照はそこを辿る。アプリに残ったのは 17-6 / 17-7 / 17-10
  （画面とメモリ運用）
- **2026-11-26**: 同 **§1-3（自作シグナルで踏んだ多重実行）と §1-2 の API 設計の穴**を移設
  → §B-8〜§B-13
- **未移設（アプリ側の `doc/kb-kmp-webview.md` に残っている橋の穴）**: §1（interop の形 /
  kotlinx-browser の宣言範囲）、§2（canvas・画像）、§4（IndexedDB を wasm から叩く口）、
  §6（visualViewport・pinch）、§12（`createElementNS` / CSS 変数 / `NodeList` 不在）、
  §13（klib 宣言の穴・リスナ lambda の同一性）、§14（`org.w3c.files`）、§16（`querySelectorAll`）、
  §18（`ByteArray`↔`Blob` 橋・Base64・`Blob.size`）。**この文書の番号は append-only なので、
  移設は B-14 以降に足す**


---

## 出典: konpetolin P6.5（2026-12-29）— package rename の記録

- 以上条目中的 package `app.konpeto.konpetomoide.webapp.{reactive,async,dom,js}` は
  **`app.konpetolin.{reactive,async,dom,js}` へ改名した**（決定 D-P6j・射程は土台のみ。
  アプリ本体の同名空間（例 Konpetomoide の `app.konpeto.konpetomoide.webapp.screens.*`）は
  アプリ固有型の住処としてそのまま）。条目本文の旧 package 表記は**歴史事実として書き換えない**。
- 改名はソース移動 + import 一括置換のみ（API の増減なし）。バージョンは 0.2.0 → **0.2.1**
  （読む側 KP / KM と同じ日に上げる・`serve-gradle` の既定バージョンも対）。

---

## B-20. **ブラウザテストの口は明示 opt-in。「実ブラウザ挙動」の部品だけ走らせる**（2026-12-31 実測）

D-12 の実態は「wasm にテスト実行の口が無い」でなく「**Karma + Chrome を毎 build で走らせない**」
だった。口自体は普通に動く: `location.hash` / `hashchange` にしか触れない konpetolin-ui の
`HashRouter` を `wasmJsBrowserTest` の opt-in で実 ChromeHeadless 159 に走らせ、6 件緑を出した。

- **opt-in の形**: `wasmJs { browser { testTask { enabled = プロパティ } } }`。既定 false のまま
  （build / CI は Chrome 無しで緑・D-12 の意図は維持）、明示実行だけ
  `-Pkonpetolin.browserTests=true`。毎 build に Chrome を要求しないのが要点
- **何を testing し/しないか**: ブラウザが非同期に配信する hashchange 自体は KBR の仕事。
  `js()` で `new HashChangeEvent('hashchange')` を自前に発火して購読口を**同期に**起こし、
  1 JS ターンで observable な契約（起動時 hash・`#` 正規化・同一場所の描き直し回避・
  未購読なら動かない）だけを固める。テストに coroutines も Promise 待ちも要らない
- **歯の確認**: `sync()` を空実装にする mutation → `dispatchedHashChangeSyncsRoute` だけが赤。
  テストが飾りでないことを実測で確認（単一 JS ターン内なので非同期イベントに汚染されない）
- **道具コスト**: node/yarn/karma は Kotlin/Wasm tooling が自前で用意（システム node 不要・
  初回のみネットワーク）。Gradle lockfile とコミット済み yarn.lock は**漂移ゼロ**
  （`browser {}` 宣言時点で解決済みだった）
- **開く条件**: 実ブラウザ挙動が射程の部品を持つモジュールだけ。`reactive` / `geom` のような
  純ロジックは jvmTest のまま（B-9）。便乗で commonTest もブラウザで走るのは無害
- 環境: `CHROME_BIN` は macOS の既定インストールパスなら明示無くても可（実測では指定した）

出典タスク: browser test opt-in（2026-12-31・konpetolin-ui `HashRouter`・branch `add/test`）

---

## 出典: konpetolin P6（2026-12-29）— 移行・吸収の判断記録（§B-21〜）

### B-21. 吸収の源と版本の扱い（wasm-dom → `:konpetolin-dom`）

- **吸収の源は wasm-dom 現 working tree の 0.3.0 内容**（D-P6a）。0.3.0 は 0.2.1 の**追加のみ**と
  見てKP 互換を保つ（崩れたら同日に源を 0.2.1 へ切替・切替 1 行）
- **中身が変わったら版本も同日一括で上げる**（D-P6b）: 0.1.0 のまま配るのは
  「効いているのに古いのが出る」の温床（B-1 系）。konpetolin 0.2.0 + KP/KM カタログ +
  plugin 既定バージョンを同じ日に揃える（AGENTS「バージョンの約束」の実行例）
- **座標差替と package rename は 2 段階分離**（D-P6c）: ①import ゼロで座標だけ差替→実機 →
  ②rename を**機能変更と分離した commit** で（親計画 §5 の教訓）。rename 射程は
  **吸収した土台のみ**で、アプリ本体の package は固有型の住処として残す（D-P6j・境界）
- **SW cache 名移行は自己洗浄される**: KM を `konpetomoide-dom-<version>` 系へ移しても、
  activate 時に旧名の cache を全消しするため旧世代は残らない（D-P6g）

### B-22. KM dev ループを単一 dist に寄せた記録（D-P6d）

konpetolin-serve は dist 1 ルート前提なので、KM に **`syncWebDist`**（app/ のコピー +
開発版コンパイル成果物の集積）を作り `serveDev` が 1 つの dist だけを見張る形にした。
dev→通知は `/__changed`（1 秒ポーリング・自動リロードなし）。再取得が「rebuild 後に通知」で
continuous compile 見張りより一手増えるが、サーバ 1 本・挙動統一の方が値打ち上。
運用が重ければ watch タスク化は事後判断（入れていない）。ポート慣行は `doc/kb-serve.md` §2

## 出典: konpetolin P14（2026-12-31）— フレーム束ね `effectOfFrame`（§B-23）

### B-23. **既定の即時 scheduler は `schedule()` の内側で task を走らせる** ―― 走り済み予約 handle を載せ戻すと以後の予約が止まる

フレーム束ね（`FrameEffect.kt`）は「予約中は再予約しない」を `frameTask = scheduler.schedule(task)` の
代入で持たせていた。rAF なら task は後で走るのでこれで正しく、予約は tick 開始で外れる。
だが**既定の scheduler は即時実行**（未インストールで `effectOfFrame` = `effectOf` と等価にする設計）で、
`schedule()` が**返る前に task を走り切る**。走り切った `runFrameBatch` が予約を解いた**あとに**
代入が走り済み handle を予約状態へ載せ戻すので、次の書き込みから `frameTask != null` が嘘になって
**永遠に予約されない**（effect がフレーム待ちのまま沈黙）。

- 対策: 予約に**身分 token** を持たせ、`schedule()` から返ったあと `frameTask === token` が
  偽なら「内側で走り済み」とみなして handle を捨てる（`FrameEffect.kt scheduleFrameBatch`）。
- `commonTest` の `effectOfFrameIsImmediateWithDefaultScheduler` がこの口を固定
  （既定 scheduler で tick という概念無く同期版と同じ動き）。
- 教訓の核: **「予約する側」と「走る側」が同じコールフレームに入り得る scheduler を許すなら、
  予約状態の解除が予約側の代入より後に必ず来るとは限らない**。

## 出典: konpetolin P9-c（2026-12-30）— ローダ統一 `.booting`/`.boot-error`（§B-24）

### B-24. **起動行を常備すると「#root 空」ガードが死ぬ。付録マウントは clearChildren を通らない**

プレゼン（konpetools）に `<p class="booting">` 起動行を常備したときの実罠 2 つ:

1. **`__konpeFail` は「#root 空」を条件に失敗行を出すガード**だった。index.html に booting 行を
   常備すると #root が二度と空にならず、**失敗行が一度も発火しない**。→ 「booting 行のみなら
   差し替え、それ以外には触らない」に修正
2. **`noPage`（404 画面）だけが append 型**で、4 mount 共通の `clearChildren()` を通らなかった。
   → 404 画面に「読み込み中…」が居座る。→ clearChildren を先行させてから append する順に修正

教訓の核: **起動状態の表示は「初期 HTML の常備要素」を入れると、空を条件にするガードと
クリア機構の両方を壊す**。常備するなら「自分の後継（失敗行・本画面）が必ず自分の居場所を
奪う」契約を先に作る。検査は check-browser の契約 §5 ソースレベル 4 件
（`<script nomodule>` / `__konpeFail`+10 秒旗 / `p.no-wasmgc` 文言凍結 / `.booting` 行の存在）。
