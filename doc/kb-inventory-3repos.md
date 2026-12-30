# kb-inventory-3repos — Konpetomoide / Konpainter / wasm-dom 現状棚卸し実測

出典タスク: INV-0（2026-12-29 実測）。進捗は `doc/PROGRESS.md`、計画は `doc/plan-konpetolin.md`。

## 1. 3 リポジトリの階層

```
Konpetomoide (アプリ)          Konpainter (アプリ)
  :shared  :webapp  :devserver    :webDom  :webServer
        \                /
     app.konpeto.konpetomoide:wasm-dom 0.2.1
     （別リポジトリ・Maven Local 配給・Kotlin 2.4.21 一致が命）
```

- **wasm-dom**: `reactive`（Signal・commonMain・jvmTest 緑）/ `async`（launch）/
  `dom`（Elements / Styles / BrowserPinch / KeyboardInset）/ `js`（IDB・clipboard・share・
  download・canvas・fetch・file・paste・storage・visual viewport の橋）。
  依存は `kotlinx-browser` と stdlib のみ（coroutines / serialization 不入り）。
  package に `konpetomoide` が残るのは「import を動かさない」決定的名残（README 明記）。
- **Konpetomoide**: `webapp/components/` に UI 部品 14 個、hash ルータ
  （`router/Router.kt` + 純 Kotlin の `nav/AppRoute`・テスト済）、SW 殻キャッシュ
  （`webapp/sw/sw.js`）、CSS 3 本（styles 1338 + touch 196 + probe 101 行）、`doc/kb-*.md` 16 本。
- **Konpainter**: `webDom`（App.kt 1918 行の単画面 + SegmentedToggle）、
  SW は「Konpetomoide 実証構成の移植」と明記された `sw/sw.js.template`、
  CSS 931 行 + M PLUS Rounded 1c フォント同梱、`docs/kb-*.md` 群。

## 2. 重複の実測（フレームワーク化の根拠。D-n 番号）

| # | 重複物 | 実測 |
|---|---|---|
| D1 | SW テンプレ | 両者ほぼ同一（install precache / activate 世代捨て / fetch 同一 origin GET のみ）。差は cache 接頭辞と skipWaiting 方針のみ |
| D2 | SW バージョン焼き Gradle | `generateServiceWorker` が両者ほぼコピペ（SHA-256 → `__PRECACHE__` 差し替え・12 桁バージョン・index.html 存在 check） |
| D3 | index.html 殻 | viewport / theme-color / manifest link / apple-touch-icon / 初期暗色 style / 起動中 1 行 / SW 登録＋更新オーバーレイ |
| D4 | 起動 Main.kt | `elementById("root")` + `runCatching { mountApp }` + 失敗時 `appendPre` 1 行（KP 側が「KM と同じ判断」と明言） |
| D5 | dist 収集 | `syncDist` / dist 1 ディレクトリ / 最適化後 `optimized/` を積む / webpack 無効化 |
| D6 | 静的サーバ | Ktor 製 2 本（KM `:devserver` / KP `:webServer`）が同じ仕事（wasm MIME・dev no-store・リロード注入・dist 配信）。機能差: port 自動退避（KP）vs tailscale 用 port 分離（KM・白画面実測教訓） |
| D7 | UI 部品語彙 | CSS class 共通 9 個（button-primary / button-ghost / sheet / sheet-actions / sheet-title / is-selected / is-active / layer-row / kt）。KP は sheet / dialog を App.kt に inline 建設、KM は components/ 分離済み |
| D8 | CSS 基礎 | `:root` custom properties・box-sizing reset・tap-highlight 消す・overscroll 止める・safe-area padding の型が共通。**パレットは別物**（KM 暗色+シアン `#111316`/`#40c4ff` / KP 和紙+柿 `#fffcf5`/`#ca7842`） |
| D9 | ビルド作法 | kotlin 2.4.21 / kotlinx-browser 0.5.0 / spotless 8.7.0 / ktlint 1.8.0 / dependencyLocking STRICT + lockfile / osv-scanner.toml / wasm browser test 無効化 + jvmTest で純ロジックを出す型。全リポジトリ同型 |
| D10 | 運用 | mavenLocal 配給（`publishToMavenLocal`→バージョン上げ→`--write-locks`）・doc/kb+plan+PROGRESS 慣習・agents.md |

## 3. 重複でないもの（アプリ側に残す）

ドメイン型・IndexedDB スキーマ・`.konpe` / プロジェクト保存・編集ジェスチャ・画像 codec・
probe 画面・印刷。→ konpetolin の範囲外（wasm-dom の「アプリを知らない」境界を継承）。

## 4. 継承すべき既存教訓（アプリ側 kb からの参照）

- KM `doc/kb-offline-sw.md`: バージョンは sw.js 内に焼く（D-141）・ファイル名ハッシュにしない（D-140）・
  dev は構造的に SW なし（D-143）・自動 skipWaiting 不採用（D-144）・dev/dist の port 分離（§6-1 白画面実測）。
- KM `doc/kb-kmp-webview.md`: バンドル/minify 不要（CSS は `<link>` 素読み）・`.map` の MIME 罠。
- wasm-dom `docs/kb-wasm-bridge.md`: 橋の穴（B-n 番号）。kotlin バージョン一致が命（klib metadata）。
- KM D-12: wasm にテスト実行の口が無いので、純ロジックは jvm target を置いて jvmTest で緑を出す。
- KP `docs/kb-pwa-ios.md` / `docs/kb-semver-release.md`: iOS 追加 PWA の挙動・リリース運用の材料。
