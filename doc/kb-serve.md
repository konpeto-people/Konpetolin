# kb-serve — dev/prod 配信サーバ `konpetolin-serve` の契約と教訓

出典タスク: P5（2026-12-29）。進捗は `doc/PROGRESS.md`。旧 `doc/plan-p5-serve-unify.md` は
知見移管済み（git 履歴に保存）。**挙動を変えたらここに戻る**。

## 1. 契約（機能の全集・KP `:webServer` の上位互換 + KM の規律）

- 配る物は **dist 1 ルート**（`wasmJsBrowserDistribution` + konpetolinPwa 焼き済み）。
  KM の旧 dev 2 ルート（app/ + compileSync）モデルは持たせない — dev も dist を配るが正
- dev: 全レスポンス `no-store`（Safari ヒューリスティック対策・kb-wasm-dom W-5）+
  `index.html` へ更新通知ダイアログ注入（`/__changed` 1 秒ポーリング・**自動リロードしない**）
- prod: `index.html` と `sw.js` のみ `no-cache`（Safari に旧 sw.js を止められない対策・kb-pwa-ios）
- 全レスポンス COOP/COEP。MIME は明示表（既定テーブルに当てにしない — KM 実測で `.map` が
  `x-navimap` になった）。`.wasm` は `application/wasm` 必須（でないと `instantiateStreaming` が落ちる）
- `__BUILD__` マーカーへ dist 最終更新 ms を焼く（デバッグ用基盤）
- **ポートは実バインド値を必ずログに出す**（KM「黙って 8080」教訓）。使用中なら +1 で最大 `--attempts` 回
- **引数は明示必須、打ち間違いは起動せずに死ぬ**（KM 判断 D-118）:
  `--dev | --prod`、`--dir <dist>`、`--port <n>`、任意 `--lan`（既定 loopback のみ）、`--attempts <n>`
- 配り方: `:konpetolin-serve`（JVM 1 本・Ktor CIO）を mavenLocal 配給、`serve-gradle` の
  convention plugin `app.konpetolin.serve` が `serveDev` / `serveProd` を登録（別ビルド）

## 2. ポートの慣行（衝突事故の継承）

- **dev を 8080 に立たせない**。8080 は Tailscale Serve の本番入口と衝突する
  （KM 実測 2026-12-14 白画面）。慣行: KM `serveDev`=8081 / `serveProd`=8080、
  KP dev 9082 / prod 9080（tailscale serve 9301 経由の運用そのもの）。
  plugin 側設定（`devPort`/`prodPort`）で表現する
- serve-gradle と konpetolin-serve の**バージョンズレ**防止: extension `serveVersion` の
  convention を plugin 定数に一致させ、上げる日は両方同じ commit で

## 3. Ktor 回帰の実測（旧 JDK 自作サーバ退役の記録）

- 当初 Ktor をやめ JDK `com.sun.net.httpserver.HttpServer` へ降ろした（依存ゼロ・OSV 網が痩せる）。
  → iOS 実機で「更新バーが出ない」回帰（prod・tailscale 経由）→ 実装内部のみ Ktor 式へ revert
  （KP `:webServer` の実機証明済み移植: Ktor CIO + `LocalFileContent` + 自前静的配信）。
  CLI・座標・タスク名・KM 規律は無変更
- **初期容疑は否定された**: 「JDK 版に `ETag`/`Last-Modified`/304 が無いのが原因」の仮説で
  自作実装を書いたが、移植後の **curl 実測で Ktor の `LocalFileContent` も既定ではこれらの
  ヘッダを出さない**ことを確認（2026-12-29）。旧 webServer も同じだった＝**バー回帰の真因は未確定**。
  切り分けはアクセスログ（`[serve] <remoteHost> <uri>`）で precache 連なりを見る
  （方法の詳細: `doc/kb-pwa-shell.md` §7）
- 依存の増減: ktor 3.5.0 / logback 1.5.34 が入った（KP 実証済みバージョン・audit No issues）。
  **coroutines は JVM ツールの推移依存であり、アプリの klib 網には一度も載らない**
  （AGENTS「ライブラリは coroutines を引かない」は klib の約束・serve は適用外と明記）
- 結末: Ktor 版 serveProd・新バージョン `4980363f3897` で home screen PWA 実機 OK。
  JDK 自作サーバは正式退役。前回の「何も出ません」は**前バージョンが黙って飲み込まれた**疑い
  （race・未確定・kb-pwa-shell §7 の「全新バージョンを焼いてから開く」の由来）
