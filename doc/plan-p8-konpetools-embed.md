# plan-p8 — konpetools 参入（内蔵=embed モード）とプレゼン機能の konpetolin 化

立案: 2026-12-29（ユーザー依頼「konpetools も konpetolin を用いたプロジェクトとしたい。
プレゼン機能も konpetolin 化したい。内蔵用途なのでそういう使い方の追加開発が必要かも。まずプラン」）。
対象外: **P6.7（wasm-dom README 退役・親計画終結作業）は別作業として残る** ―― ただし本計画の
P8-④ と合同でやると効率がよい（wasm-dom の最終利用者が konpetools なので、退役の完了条件がここで閉じる）。

## 1. 目的

- konpetools のプレゼンフロント `Kmp/web`（Kotlin/Wasm・4,525 行・wasm-dom 0.3.0 =
  ブランチ `feature/present-bridge-apis` の mavenLocal ローカルリリース依存）を
  **konpetolin 座標に移す**。wasm-dom への最後の依存を消し、土台を konpetolin 1 本に閉じる
- konpetolin に **「内蔵（embed）モード」を追加開発する**: PWA/SW を使わず、ビルド成果物を
  ホスト（konpetools は K/N .app バンドル）に同梱し、配信もホスト自身のサーバ
  （`--lt-serve`）が担う使い方。konpetolin 現状は PWA 経路（pwa-gradle/serve-gradle/sw/css）しか
  知らないので、これを第 2 の配り方として framework の一級市民にする

## 2. 現物（2026-12-29 実測）

- **橋のparity**: wasm-dom `feature/present-bridge-apis` の追加橋 9 ファイル
  （Fetch/LocalStorage/Media/MediaQuery/Rtc/Speech/Sse/JsValue/Js 各 Glue）は
  **konpetolin-dom `app.konpetolin.js` とコメント/package 名を除きバイト一致**（機械突合済・0 行差）。
  → 移植作業は実質ゼロ。残るのは package 読替だけ
- konpetools `:web` の import 実測: `webapp.async.*` / `webapp.dom.*` / `webapp.js.*` →
  konpetolin-dom の `app.konpetolin.{async,dom,js}` へ 1:1 対応（rename 規則は P6 と同じ）
- 内蔵経路の現状（konpetools 手作業）: `:web:wasmJsBrowserDistribution` の flat dist を
  `check-web-artifact.sh` が「index.html 直下 + assets/**」へ正規化して照合、
  `Resources/PresentationWeb` は**コミット済み成果物**（SOURCE.txt 来歴・決定的ビルド実測済）。
  SW・manifest・konpetolin-serve なし。mime（`wasm → application/wasm`）はホスト側で対応済
- バージョン: konpetools kotlin **2.4.21** = konpetolin と同じ（AGENTS「上げる日は全部同じ日」網に合流）。
  konpetolin-dom 0.2.4 に橋は既に入っている（embed プラグインは includeBuild 配給で **klib のバージョン据え置き 0.2.4 がそのまま使える**）
- 検査台: `:contract` golden・`check-web-artifact.sh`・`scripts/lt-check`（check-api/check-start/
  check-browser）・実機 F-KJS §5-5 の 10 項目（M26 P3 でユーザー通過済）

## 3. 決定（ユーザー承認事項。デフォルト提案つき）

| # | 決定 | 提案 |
|---|---|---|
| D-P8a | 橋の置き所 | 新モジュールを作らず **konpetolin-dom `app.konpetolin.js` のまま**（吸収済。§2 の一致が根拠） |
| D-P8b | embed モードの実装形 | `embed-gradle/` 規約プラグイン **`app.konpetolin.embed`**（pwa-gradle/serve-gradle と同格の別ビルド）。仕事は 2 つだけ: ① flat dist を「index.html 直下 + assets/**」へ正規化して**ホスト指定ディレクトリへ Sync** ② **SOURCE.txt 来歴自動生成**（座標・バージョン・kotlin・生成コマンド）。serve/PWA/css は一切絡ませない |
| D-P8c | プレゼンフロントの UI 部品 | **P8 本体は DOM 出力契約（konpetools `doc/web-dom-contract.md`）完全不変**（基盤切替の回帰網として）。konpetolin-ui 部品への載せ替えは**否定せず段階移行** ―― 洗い出し表からユーザー選別で `plan-p9-konpetools-ui-cutover.md` が担う（2026-12-29 ユーザー方針「まず konpetolin 使用、その後 UI 段階移行」）。`:web` の場所・モジュール名は不変 |
| D-P8d | 配給 | konpetools の mavenLocal は維持し、供給元を **wasm-dom → konpetolin** に切替（konpetools DESIGN の D-26 改訂として記録） |

## 4. 手順（ stages は P6 と同じ鉄則: 土台 → 移行 → 実機。アプリを壊さない ）

### P8-① konpetolin: embed モード追加（**完了 2026-12-29**）

1. `embed-gradle/` に規約プラグイン `app.konpetolin.embed` を新設（pwa-gradle の型を流用）。
   DSL: `konpetolinEmbed { distDir/outputDir/provenance/excludes }`
   （既定: `outputDir` 必須・assets は "assets"）。タスク `syncEmbeddedDist`:
   `wasmJsBrowserDistribution` → 正規化コピー + SOURCE.txt 生成。`checkEmbeddedDist`:
   同一内容なら上書きせず差分を検出したら非 0（konpetools の check-web-artifact が照合専用に痩せる）
2. ドキュメント: `doc/kb-embed-mode.md`（内蔵モード契約: SW なし・mime/配信はホスト責務・
   アセット名は wasm モジュール名由来で安定・決定的ビルド・SOURCE.txt 来歴）+ 親計画 P8 行 +
   AGENTS コマンド欄に `./gradlew -p embed-gradle build`
3. ~~バージョン 0.2.5 に上げて publishToMavenLocal~~ → **実装で不要と判明**: プラグインは serve/pwa と同じ
   **includeBuild 配給**（publish しない）で、klib 変更ゼロなので konpetolin バージョンは 0.2.4 のまま。
   konpetools は `konpetolin-dom 0.2.4`（公開済・橋を含む）で足ります
- **完了条件と実績**: `./gradlew -p embed-gradle build` 緑・STRICT ロック・audit 緑。
  **konpetools 実データのスモーク通過**（sync→手作業コピーと SOURCE.txt 以外完全一致 /
  check→OK 4 files / 改竄注入→内容差で FAILED・E-1〜E-3 を kb に記録）

### P8-② konpetolin: 橋パリティの記録（実作業ゼロ・記録だけ）

- 本 plan §2 のバイト一致突合結果を kb に表で残す（wasm-dom 橋 9 ファイル →
  `app.konpetolin.js` 対応・「feature/present-bridge-apis は吸収済」宣言）→ wasm-dom の
  退役条件（P6.7）に「最終利用者 konpetools の離脱」が完了として書き込めるようにする

### P8-③ konpetools: :web を konpetolin へ切替（実機ゲート）

1. catalog: `wasm-dom = "0.3.0"` 削除 → `konpetolin = "0.2.4"`（dom klib）。embed プラグインは includeBuild（バージョン参照なし）。
   settings の pluginManagement に konpetolin プラグインの mavenLocal 経路（KP/KM と同じ書式）
2. `:web` の import 読替 `app.konpeto.konpetomoide.webapp.{async,dom,js}.*` →
   `app.konpetolin.{async,dom,js}.*`（機械的・契約不変）。`PresentationServe.contentType()` は不変
3. `app.konpetolin.embed` を適用し、`syncEmbeddedDist` で `Resources/PresentationWeb` 再生成 →
   SOURCE.txt 来歴を「konpetolin-dom 0.2.4・kotlin 2.4.21・生成コマンド」へ更新。
   `check-web-artifact.sh` は照合専用へ更新（手コピー手順を廃止）
4. ゲート: `:contract`/`:core` テスト緑 → `check-web-artifact` 一致（橋バイト一致のはず＝
   成果物 diff は SOURCE.txt のみ）→ lt-check 一式 → **ユーザー実機 10 項目**（F-KJS §5-5）
- **完了条件**: 実機 OK。`Kmp/` に wasm-dom 座標が残らない（lockfile 含む）。
  konpetools AGENTS/DESIGN に D-26 改訂（供給元 konpetolin）を記録

**P8-③ 実施記録（2026-12-29・実機確認待ち 🔵）**

- konpetools `feature/presentation-wasm`・コミット `e80037a`（切替配線・成果物・docs）。
  import 読替（15 ファイル `app.konpetolin.*` 化）は前コミット `a6986aa` に取り込み済み。
  catalog `konpetolin = "0.2.4"`・settings に embed-gradle includeBuild・
  `konpetolinEmbed` 配線（excludes `*.map`）・`check-web-artifact.sh` は `checkEmbeddedDist` へ委譲
- 成果物漂移は想定どおり: wasm ハッシュ `aedaf30b…`→`98489029…`・**-1411B**
  （座標文字列 `app.konpetolin.*` が旧 `app.konpeto.konpetomoide.webapp.*` より短い＝実体同一の傍証）
- ゲート実測（konpetools lt-serve debug・8791・headless Chrome）: macosArm64Test 緑・
  `checkEmbeddedDist` OK（4 ファイル）・`check-api` **180/0**・`check-browser` **51/0**。
  初回の「参加 QR」FAIL 1 件は再実行緑 + curl 200 + CDP で `naturalWidth=150` 実測 →
  **非再現（一時的）・本切替起因でなし**と切り分け記録（konpetools plan「実測」節）
- 残: ユーザー実機 10 項目（F-KJS §5-5）→ **✅ 2026-12-29 ユーザー実機 OK → P8-③ 完了**

### P8-④ 終結（P6.7 と合同可）

- wasm-dom リポジトリ退役（README 退役宣言 → archive。README の「読む側」表から konpetools を外す）
- konpetolin PROGRESS 更新（P8 ✅）、AGENTS 配給節に embed モード 1 行

**P8-④ 実施記録（2026-12-29・✅）**

- wasm-dom `main` に退役宣言 README を push（`8610574`。後継=Konpetolin・橋吸収のバイト一致
  突合記録リンク・新規依存禁止）。Konpetolin が **private** と判明したため宣言の URL を
  テキスト表記に修正（`f5d2bb9`・public repo から private リポジトリ名/404 を漏らさない）
- **GitHub archive 確認済み（2026-12-29・ユーザー実施）** — Public archive・読み取り専用。
  → P6.7（wasm-dom 吸収終結）も同時に閉じ、P6/P8 ともに ✅
- 副次決定: **Konpetolin は private 維持**で全経路成立することを確認（配給 mavenLocal +
  includeBuild のローカル経のみ・GitHub をビルドが見ない）。CI 配給（P7）実施時も
  private+PAT 構成が可能

## 5. リスク

- **kotlin バージョンの四重約束**: konpetolin/KP/KM/wasm-dom(消える)/konpetools が全て 2.4.21。
  P8 で wasm-dom が網から外れると**約束は 3  repo になる**（P7 の機械突合宿題の射程も縮む）
- **bridge の実走未検証部分**: 橋のブラウザ実走は M26 P1 で konpetools 側済・実機 10 項目も通過済。
  本計画はバイト一致の座標読み替えなので実走リスクは低いが、**RTC/SSE/Speech の実機再確認は
  ゲートに含める**（§4-P8-③）
- embed プラグインの正規化がホスト側レイアウト（assets/ 配下）とズレると差分地獄 →
  `checkEmbeddedDist` で「上書きしない・差分を出す」を先に作る（konpetools の教訓「勝手に上書きせず」）
- konpetools の lock/publish 経路は別網（教訓 B-1）: 切替時は `--write-locks` を build と
  publish 両経路で揃える

## 6. 未決

- embed プラグインに `serveEmbeddedDev`（ブラウザ計測用の簡易配信）を足すか → **当面足さない**
  （konpetools は lt-check/CDP と `--lt-serve --lt-webroot` で計測済。必要になったアプリが現れた日に P7 宿題行き）
- SOURCE.txt に git rev を載せるか（来歴の厳密化）→ P8-① 実装時に決定（載せる方が機械検証に強い）
