# kb-pwa-shell — PWA の殻の統合判断と教訓（P2）

出典タスク: P2（2026-12-29）。進捗は `doc/PROGRESS.md`。旧 plan md は知見集約済み（削除・git 履歴に保存）。
Konpetomoide / Konpainter の 2 本の実証構成を統合した記録。**挙動を変えたらここに戻る**。

## 1. 統合の採用判断（2 本の差の実測）

| 論点 | KM | KP | 統合 |
|---|---|---|---|
| install 時 skipWaiting | なし（D-144 自動で新旧を混ぜない） | あり（次の reload で即反映） | `BUILD.skipWaiting` パラメータ（既定 false） |
| navigation 応答の shell 書き戻し | なし | あり | **KP 版採用（上位互換）**。iOS は **Cache Storage だけ消して SW 登録は生存**することがあり（2026-12-23 実機事故）、install 時 precache だけだと shell が永久に空になる経路が残る。書き戻すなら **検索キー `SHELL` で書く**（navigation の URL で書くと `caches.match(SHELL)` に当たらない） |
| fetch / precache / activate | 同一 | 同一 | そのまま |
| 更新の伝え方 | waiting バー + SKIP_WAITING | controllerchange → dialog・自動 reload 禁止 | `sw-client.js` が両経路吸収（下表） |

## 2. 継承した生きた教訓（出典付き）

- **バージョンは sw.js 内に焼く**。manifest に分離すると新 SW がインストールされず古い殻を配り続ける（KM D-141。ブラウザが navigation 時にバイト比較するのは sw.js だけ）。
- **ファイル名ハッシュにしない**。生成 wasm ローダが `.wasm` / `.mjs` を実名で結ぶ（KM D-140）。
- **`ok` でない応答も「死んでいる」扱い**で shell に落とす。Tailscale Serve は backend 死に時に **502 を正常応答として返す**ので `catch` だけだと空ボディ 502 が画面に出る（KM D-150 実測 2026-12-06）。
- **自動 reload 禁止**。iOS Safari はセッション中にも sw.js を更新するため、controllerchange 自動 reload は作業中の状態を無断で食う（KP 2026-12-28 実バグ）。reload はユーザーのボタンタップのみ。`hadController` が無い初回制御取得ではバーを出さない。
- **dev は構造的に SW なし**（sw.js を配らない / 無ければ登録が黙る。KM D-143）+ `http(s)` 限定（`konpe://` 自前 scheme と非 secure context は SW を持てない）。
- **SKIP_WAITING はユーザーが押したときだけ送る**（KM D-168。D-144 の自動踏み込み不採用は保つ）。

## 3. sw-client.js の更新フロー（1 本で両設定を吸収）

| SW 設定 | 検知 | ボタン動作 |
|---|---|---|
| `skipWaiting: false`（KM 型） | `registration.waiting` / `updatefound → installed`（controller 在りのとき） | `SKIP_WAITING` を送り `controllerchange` で **1 回だけ** reload |
| `skipWaiting: true`（KP 型） | `controllerchange`（登録前に controller が在ったときだけ） | 通常 reload |

「あとで」はバーを閉じるだけ（旧世代は cache 完結で動き続ける）。様式は `--kl-*` 変数 +
inline style フォールバックで、konpetolin CSS 有無どちらでも自己完結。

## 4. `app.konpetolin.pwa`（pwa-gradle）の約束

- `generateServiceWorker` は **dist を入力にしない**（生成物循環）＋ `upToDateWhen { false }`。
  dist の張り替えで消えても finalizer が必ず焼き直す。
- **黙ってバージョンなしを配らない**: マーカー欠落 / dist 不在・空 / `index.html` 不在は check で落とす。
- **sw-client.js は走査の前に dist へコピー** → precache 一覧とバージョンの材料に入る（後コピーだと一覧外）。
- バージョンは「URL+ハッシュ一覧」の SHA-256 の 12 桁切り（Safari の表示で読める長さ・衝突は実用上無視）。
- テンプレの navigation 無条件 shell 書き戻しは**マルチページ化したら content-type で絞る**
  （KP の ponytail 注記そのまま・単一 index.html の間は不要）。

## 5. kotlin-dsl / 設定キャッシュ実測メモ（pwa-gradle）

- `tasks.register(name) { task -> }` の**引数ラムダは解決が噛み合わない**（kotlin-dsl は
  `Task.() -> Unit` の receiver ラムダを求める）。`{ ... }` の `this` スタイルで書く（実測コンパイルエラー）。
- タスクアクションからのログは **`Logging.getLogger(...)`（静的アクセサ）** を使う。
  クロージャでタスクの `logger` を掴むと設定キャッシュのserialize対象に引っかかる懸念があるため
  （ドキュメント化された CC 安全パターン）。

## 6. 配線（アプリ側の最小設定・実装済み実例: Konpainter `feat/konpetolin-pwa-shell`）

```kotlin
// settings.gradle.kts
pluginManagement { includeBuild("../konpetolin/pwa-gradle") /* ... */ }

// webDom/build.gradle.kts
plugins { id("app.konpetolin.pwa") }
konpetolinPwa {
    swTemplate.set(layout.projectDirectory.file("../../konpetolin/pwa/sw/sw.js.template"))
    distDir.set(layout.buildDirectory.dir("dist/wasmJs/productionExecutable"))
    cachePrefix.set("konpainter-dom")   // 旧 cache 世代と混ぜないための接頭辞はアプリ毎に固定
    skipWaiting.set(true)               // KM 系は false
    swClient.set(layout.projectDirectory.file("../../konpetolin/pwa/shell/sw-client.js"))
}
tasks.matching { it.name == "wasmJsBrowserDistribution" }.configureEach {
    finalizedBy("generateServiceWorker")
}
```

index.html は `<script src="./sw-client.js" defer></script>` 1 行だけ。inline の SW 登録を書かない。


## 7. 更新バー回帰の実機切り分け（出典: P5・2026-12-29・KP tailscale 実機）

- **決め手は precache の連なり**: アクセスログで `GET /sw.js` 単発の後続に
  **precache アセットの一括取得（19 本）が続かない = 新 SW はインストールされていない**
  （スマホが「変更なし」と判定、または**既に黙って取り込み済み**）。
  続けば install 成功。`/sw.js` が来ているかだけ見ても誤診する。
- **tailscale serve は発信元を flatten する**: リバースプロキシが Mac ローカルで立つため
  remoteHost は実機経由でも常に `localhost`。発信元アドレスではスマホ/Mac を区別できない。
  区別はリクエスト系列（navigation + precache バースト）で読む。
- **「バーが出ない」の最有力メカニズム（未確定・要注意）**: `skipWaiting=true` の冷起動で、
  sw-client が listener を付ける前に新 SW が install→activate するとバージョンが**黙って飲み込まれ**、
  以後同じバージョンではバーが出ない。更新バーの実機検証は必ず**全新バージョンを焼いてから**開くこと
  （同一バージョンで開き直しても「出ない」が正しい）。
- **結果**: Ktor 版 serveProd・新バージョン `4980363f3897` で home screen PWA 実機確認 OK。
  ログ系列 `/sw.js → / → precache 19 本 → /（リロード）→ /sw.js（変化なし）` を目視。
  JDK 自作サーバは正式に退役（`doc/kb-serve.md` §3）。

## 8. 更新バーは「旧ページの CSS 文脈」で描かれる（P10 派生 FB・2026-12-30）

- **事実**: 更新バーは定義上**更新前の（古い）ページ**に出現する。バーの inline style の
  `var(--kl-*)` は**そのページの古い tokens.css** で解決される。
- **実測**: 旧版 sw-client の「リロード」ボタンは `color:var(--kl-text)` 参照で、
  ①旧ページのライト text は `#000`（P3 系譜）→ 黄緑地に**黒文字**（ユーザー実機 FB「茶じゃない」）
  ②新トークンのダークでは星黄 `#f8f088` が黄緑地になり P10 約定違反。
- **対策**: 部品地が `--kl-accent` の文字は `--kl-on-accent` を使う（P10 正書）。しかも
  **fallback は茶リテラル `#a55f33`** にする — `--kl-on-accent` を知らない旧ページでは
  fallback が発火するため、`#fff` 等の汎用 fallback を置くと旧ページでかえって読めない。
  （出典: sw-client.js・2026-12-30 修正。両テーマ CDP 実測 地#d0e898/文字#a55f33）
- **更新バーは「旧ページの sw-client」が描く**（P11 B4・2026-12-30 実測）。sw-client.js の様式を変えても、**そのページのバーは読み込まれた時点の旧 sw-client**が描くので新フォームは「1 回リロードした後」の更新から。同様にバーは自己完結 inline style を維持（**旧ページは新しい overlays.css を読んでいる保証が無い**）。CDP で実更新 E2E するときは `skipWaiting:true` の環境だと更新が即座に有効化されてループしやすい（KP は true・KB §-B-18 の「1 タブで update して reload しない」を厳守）
