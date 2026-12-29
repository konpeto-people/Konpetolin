# plan-p5-serve-unify — dev/prod サーバ統一 `konpetolin-serve`（P5）

作成: 2026-12-29。親計画: `doc/plan-konpetolin.md` §3 P5（D6）。進捗: `doc/PROGRESS.md` P5。

## 1. 目的

KP の `:webServer`（Ktor 2 本 + logback + OSV 除外抱え）と KM の `:devserver`（Ktor・旧式
自動リロード）が**同じ仕事を別実装**している。1 本に統一し、KP から `:webServer` を消す。
（KM の `:devserver` 除去は P6 — 順序は D-U3。）

## 2. 設計判断

- **Ktor をやめ JDK 標準 `com.sun.net.httpserver.HttpServer` に降ろす**。静的ファイル + ヘッダ
  制御だけなら十分。得るもの: 依存ゼロ（coroutines 非依存の約束に.build ツールで波風を立てない）、
  OSV 網から ktor/logback/httpclient5 が消える、配付 jar が小粒。失うもの: なし（使っていた機能は
  ヘッダ・MIME・静的配信のみで両実装とも Ktor の範囲のごく一部）。
- **配る物は dist 1 ルート**（`wasmJsBrowserDistribution` + konpetolinPwa 焼き済み）。KM の dev
  2 ルート（app/ + compileSync）モデルは持たせない — KP の実測運用（dev も dist を配る）が正。
  KM が P6 でこの口に移るときに足りなければ、そのとき判断する（YAGNI）。
- **機能は KP webServer の上位互換 + KM の規律**:
  - dev: 全レスポンス `no-store` + `index.html` へ**更新通知ダイアログ注入**（`/__changed` 1 秒
    ポーリング。**自動リロードしない** — 作業中の絵を食べる方針転換は KP 2026-12-28・P2 の
    sw-client と同じ思想。語彙 `dialog-overlay/dialog-card` は components.css 由来）
  - prod: `index.html` と `sw.js` のみ `no-cache`（Safari ヒューリスティック対策・kb-pwa-ios）
  - 全レスポンス COOP/COEP。`.wasm` = `application/wasm` 等の明示 MIME 表（既定テーブル当てにしない）
  - `__BUILD__` マーカーへ dist 最終更新 ms を焼く（KP 由来・デバッグ用基盤）
  - **ポートは実バインド値を必ずログに出す**（KM「黙って 8080」教訓）。使用中なら +1 で最大 N 回
  - **引数は明示必須、打ち間違いは起動せずに死ぬ**（KM 判断 D-118）:
    `--dev | --prod`、`--dir <dist>`、`--port <n>`、任意 `--lan`（既定 loopback のみ）、`--attempts <n>`
- 配り方: **`:konpetolin-serve`**（konpetolin 内 JVM module・依存ゼロ・純関数テスト付き）を
  mavenLocal 配給し、**`serve-gradle/`**（pwa-gradle と同じ別ビルド convention plugin
  `app.konpetolin.serve`）が `serveDev` / `serveProd`（JavaExec・dist ビルド依存付き）を登録する。

## 3. 手順

1. `:konpetolin-serve` 実装（parseArgs / mimeFor / injectNotifyScript / resolveWithin を
   純関数にして jvmTest・サーバ本体は JDK HttpServer 1 ハンドラ）。
2. `serve-gradle` plugin（extension `konpetolinServe { distDir / distTaskName / devPort / prodPort /
   serveVersion }`・タスク 2 本）。ルート spotless / audit の網に両者を追加。
3. `publishToMavenLocal`（0.1.0・B-1 の 3 本セット）。
4. **KP 移行**（`feat/konpetolin-pwa-shell` 継続）: settings に serve-gradle includeBuild、
   ルートに plugin 適用 + extension 設定（dev 9082 / prod 9080・tailscale 運用不変）、
   `:webServer` モジュール削除（settings・catalog の ktor/logback/httpclient 系統・OSV 除外があれば）。
5. 検証: konpetolin `build`/`audit` 緑 + `-p pwa-gradle build` + `-p serve-gradle build`、
   KP `build` 緑、`./gradlew serveDev` / `serveProd` で起動ログ（実ポート）と配信を目視。

## 4. 完了条件

- KP に `:webServer` が無い。`./gradlew serveDev`（dev・通知バー）と `serveProd`（本番相当 9080、
  tailscale serve 9301 経由の実機 PWA 更新が前回同様動く）が立って、**表示ポートが実バインドポート**であること。
- **実機確認（ユーザー）**: tailscale serve 経由で PWA 起動・更新バーが従来どおり。
- KM は触っていない（P6 で `:devserver` を消す前提の注記をここに残す）。

## 5. リスク

- **JDK HttpServer の挙動差**: URI デコード・HEAD 等の細部。KP の用途（GET のみ・素の静的）では
  問題にならないが見積り根拠は実機確認（§4）。
- **ポート番号の约定**: KP 本番 9080 は tailscale serve が借りている運用そのもの。plugin 経由でも
  同じ番号を渡す（運用変更なし）。
- detachedConfiguration 解決は mavenLocal 前提（KP settings に mavenLocal() あり・B-1 と同じ前提）。
- serve-gradle と konpetolin-serve の**版本ズレ**（plugin が古い 0.1.0 を要求し続ける）→
  extension の `serveVersion` convention を plugin 定数に一致させ、上げる日は両方同じ commit で。
