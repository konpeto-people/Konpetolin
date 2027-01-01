# plan-konpetolin — Kotlin/Wasm WPA フレームワーク化 親計画

作成: 2026-12-29。ステータス: **確定（Phase ごとの子計画 md は各着手前に書く・PROGRESS.md にfileName 予約済）**。
現状実測（INV-0・2026-12-29）は棚卸しの役目完了につき md 廃棄（git 履歴）。進捗は `doc/PROGRESS.md` のみで管理する。

## 1. 目的

Konpetomoide / Konpainter に重複して実在する「Kotlin/Wasm + 実 DOM + Service Worker の WPA の殻」
と「UI 部品・CSS」を konpetolin に集約し、アプリは**ドメインと画面の組み立てだけ**
書けばよい状態にする。見た目の統一化を konpetolin 側で担保する。

## 2. 目標構成

```
アプリ（Konpetomoide / Konpainter / 新アプリ）
 ├─ :konpetolin-pwa   … SW テンプレ・バージョン焼き・dist・index 殻・更新オーバーレイ（JS + Gradle 規約）
 ├─ :konpetolin-shell … 起動足場・SW 更新 UI・hash ルータ
 ├─ :konpetolin-ui    … Sheet / Dialog / Button / PillGroup / Toggle / LayerRow …
 ├─ :konpetolin-css   … design token + reset + 部品スタイル（素の CSS 配付）
 └─ 土台              … 現 wasm-dom。Phase 2 までは依存、後段で吸収（決定 D-U1=C）
```

原則（既存リポジトリの教訓を継承・詳細は kb-inventory §4）:

- バンドルも minify もしない。CSS は `<link>` の素ファイル、SW はテンプレ＋生成 1 行差し替え。
- ライブラリが coroutines / serialization を引かない方針は新層も同じ（必要時は層ごとに明示判断）。
- kotlin バージョン一致が命（klib metadata）。突合の自動化は P7。
- 配給は mavenLocal のまま（決定 D-U4）。
- 教訓は `doc/kb-*.md`（append-only）、進捗は `doc/PROGRESS.md`。

## 3. 手順（Phase 一覧・完了条件）

各 Phase の詳細手順は、着手前に子計画 md（下表のファイル名）へ目的/手順/完了条件/リスクを書く。

| Phase | 内容 | 主要な抽出対象（kb-inventory §2 の D 番号） | 完了条件 |
|---|---|---|---|
| P1 | konpetolin 骨格（KMP・catalog・spotless・locking・audit・publishToMavenLocal・doc 慣習） | D9 | `app.konpeto.konpetolin:*` が `~/.m2` に出る。`./gradlew build audit` 緑 |
| P2 | PWA の殻（SW テンプレ 1 本＋パラメータ化・Gradle 規約プラグイン・index 殻・manifest/アイコン棚） | D1 D2 D3 D5 | KP を移行し、dist 配信で現物 SW 挙動（ precache/更新フロー）が崩れないことを実機確認。KP の build.gradle.kts から SW コピペが消える |
| P3 | CSS 統一基盤（token・reset・部品 style・**統一パレット**） | D7 D8 | KP が konpetolin CSS で動き、統一パレットが目視確認。クラス語彙辞書が kb にある |
| P4 | Kotlin 層（shell 起動足場・hash ルータ・UI 部品） | D4 D7 | KP の inline sheet/dialog/toggle が konpetolin 部品に置換され App.kt が痩せる。KM の Router がテストごと移動 |
| P5 | dev/prod サーバ統一 `konpetolin-serve` | D6 | KP の `:webServer` が消え、同一機能を konpetolin-serve が担う（port 退避・dev 注入・dist 配信） |
| P6 | KM 移行（大物での汎用性確認）＋土台吸収（package を app.konpetolin.* へ） | 全 D | KM が konpetolin 座標で立ち、wasm-dom リポジトリはアーカイブ。両アプリ実機確認 |
| P7 | 宿題（CI 配給・semver・バージョン突合自動化） | D10 | 各宿題の子計画で定義 |
| P8 | konpetools 参入（内蔵=embed モード）・プレゼンの konpetolin 化 | 2026-12-29 ユーザー依頼 | 契約は `doc/kb-embed-mode.md`（plan md は完了・削除済）。`Kmp/web` が konpetolin 座標で立ち、`app.konpetolin.embed` プラグインで内蔵成果物。実機 10 項目 OK。wasm-dom 退役の完了条件がここで閉じる |
| P9 | プレゼンフロント UI の段階載せ替え（流用部品洗い出し表からユーザー選別） | 2026-12-29 ユーザー依頼 | `plan-p9-konpetools-ui-cutover.md`。P8 が入口。載せ替えごとに DOM 契約検査＋実機 |
| P10 | konpetolin テーマ体系: ダークモード相当トークン 1 枚＋適用ヘルパ | 2026-12-29 ユーザー依頼 | 完了済（plan は廃棄・知見 `doc/kb-theme-palette.md` §6／進捗 PROGRESS P10 行）。パレット目視ゲート→tokens.css→追随（KP/KM 既定はライト維持） |

移行の順序（決定 D-U3）: **Konpainter で検証 → Konpetomoide 追随**。

## 4. 決定記録（2026-12-29 ユーザー決定）

- **D-U1 = C（段階的吸収）**: P2〜P5 は wasm-dom に依存して上位層だけ作る。P6 で吸収し、
  package を `app.konpeto.konpetomoide.webapp.*` → `app.konpetolin.*` へ統一。
  ただし**新層の package は最初から `app.konpetolin.*`** で書く（rename を前提）。
- **D-U2 = 配色も完全統一**: 全アプリが同一パレット。KP の和紙+柿パレットは廃止
  （既存の `--kp-*` 変数名は移行時に `--kl-*` へ）。
- **D-U3 = KP → KM の順**で移行検証する。
- **D-U4 = mavenLocal 据え置き**。CI 配給は P7 の宿題。
- **D-U5 = 統一パレットはマスコット画像由来**（黄緑主役・ink 輪郭の cartoon 基調）。
  トークン写像と検証予定は `doc/kb-theme-palette.md`。

## 5. リスク

- **バージョン突合**: konpetolin（klib）とアプリの kotlin バージョン一致は機械的でない（wasm-dom と同じ穴）→ P7。
- **mavenLocal の限界**: 別マシン / CI でビルドできない状態は当面続く（D-U4 の許容範囲）。
- **CSS 置換の破壊半径**: KM styles.css は「完コピ凍結＋`@media print` 対応」の教訓あり。
  上書きでなく新層追加＋段階置換で触る。KP の 931 行も inline class と1:1 対応で置く。
- **配色完全統一の意図せぬ退行**: KP は紙（明色）前提のコントラスト設計。統一パレット採用時は
 KP 全面を目視レビューする工程を P3 の完了条件に含める。
- **package rename（P6）**: 両アプリの import 一括置換。git 履歴が粗くなるため、
  rename は機能変更と分離した commit にする。

## 6. 未決

なし（U1〜U5 は §4 の D-U1〜D-U5 として決定済。残る検証項目は
`doc/kb-theme-palette.md` §3 に P3 向けとして残置）。
