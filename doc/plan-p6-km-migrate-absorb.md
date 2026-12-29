# plan-p6 — KM 移行 + 土台吸収（wasm-dom → `app.konpetolin.*`）

対象: Konpetomoide（`~/github/Konpetomoide`・branch `feat/konpetolin-migration`）と
wasm-dom（`~/github/wasm-dom`）。親計画 `doc/plan-konpetolin.md` §3 P6・決定 D-U1=C / D-U2 の実行計画。

**完了条件（親計画より）**: KM が konpetolin 座標で立ち、wasm-dom リポジトリはアーカイブ。両アプリ実機確認。

## 1. 調査で確定した事実（2026-12-29 実測）

- KM モジュールは `:shared` / `:webapp` / `:devserver` の 3 個。wasm-dom は
  `app.konpeto.konpetomoide:wasm-dom:0.2.1`（mavenLocal + GitHub Packages・`GPR_TOKEN`）を引くだけ。
- KM webapp は 55 kt / 1.26 万行。package `app.konpeto.konpetomoide.webapp.*`。
  wasm-dom の `dom/reactive/async/js`（約 150 宣言）を 20 ファイル超で import。
- **ルータは KM の中に有る**: `webapp/.../router/Router.kt`（57 行・hash ルータ・D-11）と
  `nav/AppRoute.kt`（161 行・純ロジック・テスト済）。wasm-dom には無い（境界どおり）。
- KM の SW: `webapp/sw/sw.js` テンプレ（`__PRECACHE__` 焼成・skipWaiting 不使用=D-144・cache 名=版本=D-141）
  ＋ **index.html inline** の登録・更新オーバーレイ（K23/D-167/D-168）。
- KM 配色: `webapp/app/styles.css`（1,338 行・完コピ凍結教訓あり）`:root` の生名前変数
  （`--bg #111316` 等・ダーク基調）+ `touch.css`/`probe.css` + index.html inline `<style>`。
- KM devserver（380 行・Ktor CIO）: **dev 既定 8081・`--dist` 既定 8080**。
  dev を 8080 に立つことは明示拒否（Tailscale Serve の本番入口と衝突・2026-12-14 白画面実測）。
  静的 2 ルート（`webapp/app/` + compileSync）+ `/__changed` + 注入。**`:server` モジュールは既に旧削除済**（D-83）。
- wasm-dom: 単一モジュール KMP（wasmJs+jvm・package は `app.konpeto.konpetomoide.webapp.*` の名残）。
  **working tree（branch `feature/present-bridge-apis`）は 0.3.0 内容**（fetch POST/localStorage/SSE/
  Media/RTC/Speech 等の橋追加・~/.m2 に publish 済）だが **KM は 0.2.1 ロック**（未消化）。
  テストは commonTest→jvmTest のみ（SignalTest 248 行）。

## 2. 判断

- **D-P6a 吸収の源は 0.3.0 内容**（wasm-dom の現 working tree）。0.3.0 は 0.2.1 の**追加のみ**と
  見て KP 互換を保つ（実測で崩れたら同日修正）。吸収先は konpetolin 新モジュール **`:konpetolin-dom`**
  （package は第一阶段 `app.konpeto.konpetomoide.webapp.*` のまま無改変コピー・後段で rename）。
- **D-P6b 版本 0.2.0 へ同日一括**。吸収で klib の中身が変わるのに 0.1.0 のまま配るのは
  「効いているのに古いのが出る」の温床（B-1 の教訓系）。konpetolin を **0.2.0** に上げ、
  KP/KM 両カタログと plugin の既定版本を同じ日に揃える（AGENTS の版本の約束）。
- **D-P6c 座標差替と package rename は 2 段階分離**。①import ゼロで座標だけ
  wasm-dom → `app.konpeto.konpetolin:konpetolin-dom`（実機確認）→ ②rename を**機能変更と分離した
  commit** で（親計画 §5 の教訓）。
- **D-P6d KM の dev ループを単一 dist に寄せる**。konpetolin-serve は dist 1 ルート前提（P5）。
  KM の現行 dev は「app/ + compileSync の 2 ルート」なので、**`syncWebDist`（app/ のコピー +
  開発版コンパイル成果物の集積）を作って serveDev が 1 目录を待つ**形にする。
  dev→通知は konpetolin-serve の `/__changed`（1 秒ポーリング・自動リロードなし）が担う。
  再取得は「rebuild 後に通知」で現行（continuous compile 見張り）より一手増えるが、
  サーバ 1 本・挙動統一の方が値打ち上（判断）。
- **D-P6e ポートは KM 慣行を konpetolin の設定で維持**: `serveDev`=8081 / `serveProd`=8080。
  「dev を 8080 に立たせない（Tailscale 本番入口）」はポート設定で表現する（KM 教訓の継承）。
  **実機確認は常に 8080 の serveProd**（ユーザー運用: tailscale 9301→…ではなく KM は 8080 直）。
- **D-P6f ルータ**: 汎用機構（hash 読書 + signal 化 + navigate）だけを `app.konpetolin.ui.router.HashRouter`
  （konpetolin-ui・reactive の Signal 使用）へ抽出。**AppRoute（アプリの画面型）は KM に残す**
  （「土台はアプリの型を知らない」境界）。KM の Router.kt は AppRoute を渡す薄い配線になる。
- **D-P6g SW**: KM は `webapp/sw/sw.js` 自前テンプレと inline 登録を廃し、konpetolin の
  `app.konpetolin.pwa`（テンプレ 1 本 + 焼成）+ `sw-client.js` へ。`skipWaiting=false`（D-144 の精神は
  設定で維持）。cache 名は別体系（`konpetomoide-dom-<version>`）になるが、activate 時に旧名の cache を
  全消しするので移行は自己洗浄される。上様はバー（オーバーレイは廃止・統一）。
- **D-P6h boot 足場**: KM `Main.kt`（15 行）は `konpetolinBoot` へ。`App.kt` 以降は KM のまま触らない
  （コンポーネントの konpetolin-ui 化は P6 のスコープ外・YAGNI）。

## 3. 手順（各段で緑 → 指定地点で 8080 実機）

1. **P6.1 吸収**: wasm-dom の src を `konpetolin/konpetolin-dom/` へコピー（package 無改変）。
   konpetolin-shell/ui と `:konpetolin-serve` の wasm-dom 依存を project 依存へ。konpetolin を
   0.2.0 に（`gradle.properties` + serve/pwa plugin の既定版本）。build・audit・publishToMavenLocal。
   **KP を 0.2.0 へ追随**（catalog・`--write-locks`・dist 再焼成・serveProd スモーク）。
2. **P6.2 KM 配線**: KM に plugin ポータル + `mavenLocal()` + konpetolin catalog 追加。
   `app.konpetolin.pwa` 適用（cachePrefix `konpetomoide-dom`・skipWaiting false・finalizedBy）+
   `syncWebDist` 新設 + `app.konpetolin.serve` 適用（devPort 8081/prodPort 8080）。
   index.html の inline SW 登録・オーバーレイ削除 → `<script src="./sw-client.js" defer></script>`。
   Main.kt → konpetolinBoot。wasm-dom 依存を konpetolin-dom へ差替（import 無改変）。`:devserver` 削除。
   → **実機依頼: `./gradlew serveProd`（8080）**。見るもの: 起動・更新バー（新版を焼いてから開く）
   ・リロード・「あとで」・オフライン起動・全画面一通り。
3. **P6.3 dev ループ**: `serveDev`（8081）で編集→rebuild→通知→再読込の循環を確認。KM 文書更新。
4. **P6.4 ルータ抽出**: `HashRouter` を konpetolin-ui へ（jvmTest で純片割れを緑）。KM Router.kt を薄い配線へ。
5. **P6.5 package rename（独立 commit）**: `app.konpeto.konpetomoide.webapp.{dom,reactive,async,js}` →
   `app.konpetolin.*`（konpetolin-dom/shell/ui + KM import 一括 + KP import 一括）。両アプリ build・実機。
6. **P6.6 配色（U-P6-1 の承認後に実施）**: styles/touch/probe の `:root` を tokens.css へ置換
   （`--bg` 等 → `--kl-*`）、色値は統一パレット、Kotlin 側 inline 色（`setStyle` の hex/rgba）を grep 総ざらい。
   全画面 + **印刷プレビュー/`@media print`** の実機レビュー必須。
7. **P6.7 終結**: wasm-dom README に退役注記（アーカイブはユーザーが GitHub で）。KM agents.md 更新
   （兄弟 wasm-dom → konpetolin）。konpetolin AGENTS/親計画の更新（wasm-dom 版本突合の記述を収束）。
   両アプリ最終実機 → 親計画 P6 ✅。

## 4. 実機チェック（ユーザー確認事項）

- P6.2 完了時: **8080 serveProd**（dev を 8080 に立てない約束は plugin 設定で担保）。
  更新バー検証は**必ず全新版本を焼いてから**開く（`doc/kb-pwa-shell.md` §7）。
- P6.5・P6.6 完了時も両アプリ（KP は 9080 / KM は 8080）。

## 5. リスク

- **0.3.0 橋の吸収**: 追加のみ假设。KP が壊れたら同日に源を 0.2.1 ベースへ切り替える（切替は 1 行）。
- **KM 完コピ凍結 CSS**: 置換でなく「変数名だけ `--kl-*`・値は tokens 由来」の外科手術。 literals 残存は
  grep レポートを出してから触る（P3 の手順踏襲）。印刷 CSS の退行が最難所。
- **rename commit**: 履歴が粗くなるのは織り込み（分離済み）。
- **dev ループの手間増**（D-P6d）: 運用が重ければ watch タスク化は事後判断（今のところ入れない）。

## 6. 未決（2026-12-29・ユーザー判断待ち）

- **U-P6-1**: KM のダーク→明色（統一パレット）化は D-U2 の文字どおりなら実施。ただし影響は
  styles.css 1,338 行 + 印刷系で KP の比でなく、**見た目の印象が大きく変わる**。
  「P6.6 として実施」か「色統一は別ブランチ/別 PR に切り出し P6 は機構だけで完了とする」か。
- **U-P6-2**: D-U1 の「package 統一 app.konpetolin.*」の射程。推奨は**吸収した土台のみ** rename
  （KM アプリ本体の `app.konpeto.konpetomoide.webapp.*` はアプリ固有型の住処として残す＝
  「土台はアプリの型を知らない」境界と整合）。アプリ本体まで rename するか。
