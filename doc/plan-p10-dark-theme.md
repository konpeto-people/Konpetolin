# plan-p10 — konpetolin テーマ体系: ダークモード相当のテーマ追加と各アプリの追随

立案: 2026-12-29（ユーザー依頼「今はライトモードに相当するテーマしかないが、ダークモードに
相当するテーマを作成してそちらも移行したい」）。
現物: konpetolin `css/tokens.css` は**ライト 1 本**（マスコット 6 色・`:root` 直書き・
`color-scheme: light`）。KP/KM は「一旦ライトで統一」で確定済（P3/P6.6）。
プレゼンフロントは既にダーク既定＋`html.light` 1 枚の**変数集約パターンが本番稼働中**
（konpetools `Resources/PresentationWeb/assets/styles.css`・`Theme.kt`。テーマ真実は
サーバ SSE `theme` / 参加者は `prefers-color-scheme`）。

## 1. 目的

- konpetolin に**テーマ機構**を入れる: 変数名はそのままに、**濃色版トークン 1 枚**を
  `[data-theme=dark]`（または `prefers-color-scheme` 自動）で被せられる形にする。
  「`<link>` 素読み・バンドル禁止・新色を作らない（明度/alpha 派生のみ）」の約束は不変
- ダーク版カラーは**マスコット 6 色の明度派生**で作り、**見本ページでユーザー目視承認**を得て
  正式値にする（ライト版と同じ手続き: ピクセル実測→表→目視）
- 適用 API を konpetolin 側（ui/shell）に 1 個置く: `data-theme` の設定/トグルと
  `prefers-color-scheme` 追従（プレゼンの `prefersLight()/onThemeChange()` 橋は既にある）

## 2. 手順

### P10-① ダーク パレット設計（実装前に目視ゲート）

1. `doc/kb-theme-palette.md` の表に**濃色列**を追加する案を作る（6 色 + 派生: bg/surface/ink/
   text/accent/highlight/danger/muted/scrim*/chip/sheet の濃版。例: 空色は明度を落として深夜空、
   茶文字は明度を上げて濃地可読、白シャツ面は濃灰…）。**新色相を増やさない**
2. konpetolin に `css/theme-preview.html`（無ければ簡易見本 1 本・dist 非積載）を作り、
   ライト/ダークを並べて**ユーザー目視確認**。数値はここで詰める
- **完了条件**: 濃色表が確定（出典: 6 色明度派生 + 実測コントラスト比。トークン全項目の比を表に）

### P10-② tokens.css への組込み

- `:root` は現行のまま（=ライト既定・**KP/KM の今の見た目は 1 ドットも変わらない**）
- `html[data-theme=dark] { …濃版… }` を tokens.css 内に 1 枚追加（素ファイル 1 本のまま）。
  `color-scheme` も `dark` に切替。`prefers-color-scheme` 自動追随を有効にするかは
  アプリ側の opt-in（`html[data-theme=auto]`… は作らず、アプリが media query を読む形を提案）
- 部品 css（base/components/overlays）は**トークン参照のみ**であることを監査
  （リテラル濃淡が残っていたらトークンへ寄せる。P6.6 と同じ掃討）
- **完了条件**: `build`・audit 緑、KP/KM の computed スタイルが `data-theme` 不在時に完全不変

### P10-③ 適用ヘルパ（konpetolin-ui/shell）

- `applyTheme(dark: Boolean)` と `watchSystemTheme(cb)` を konpetolin 側へ（プレゼン `Theme.kt` の
  汎用化。class ではなく `data-theme` 属性を使う）。テストは純ロジック側のみ（属性文字列生成）
- **完了条件**: jvmTest 緑・KM/KP から呼べる

### P10-④ 各アプリの追随（順序はユーザーと相談。入口は P8 完了後のプレゼンが自然）

- プレゼン: front 固有パレット（`styles.css` の `--bg/--accent` 群）を konpetolin tokens の
  語彙に寄せるか、front 固有パレットのまま機構（`data-theme`）だけ揃えるか → 洗い出し時に決める
  （ステージ映えの黄色 accent は**別パレット維持**が妥当とみる。テーマ機構の統一までをスコープ候補）
- KM/KP: 既定は**ライト維持**（既存のユーザー決定）。ダークの入口（設定トグル / システム追随）は
  追随開始時にユーザー裁定。「両アプリ実機確認」をゲート
- **完了条件**: 追随したアプリそれぞれで実機 OK

## 3. リスク

- **コントラストの逆転**: 茶文字 4.9:1（白地）の約定が濃地では成立しない。濃版 text の比を
  WCAG 4.5:1 以上で表に持ち、シート `--kl-sheet` 相当（76%→濃版 alpha）も地色前提で引き直す
- プリント（KM `@media print`）は紙=白が正。ダーク設定でも印刷はライトトークンのままにする
  （print 節で `data-theme` を打ち消す 1 枚）
- 見本の目視ゲートを飛ばすと「後から全アプリの文句」になる（P3 の教訓: 配色は必ず目視 1 回を
  経由させる）
