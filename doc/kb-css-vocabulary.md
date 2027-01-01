# kb-css-vocabulary — クラス語彙辞書と KP→KL 写像

出典タスク: P3（2026-12-29）。進捗は `doc/PROGRESS.md`。正書は `css/components.css`（konpetolin）。
P4 以降、アプリの inline 部品をこの語彙へ置換してゆく**基準表**として使う。

## 1. 語彙の由来

INV-0 で実測した両アプリ共通語彙（9 個: button-primary / button-ghost / sheet / sheet-actions /
sheet-title / is-selected / is-active / layer-row / kt）を出発点に、
KP 実 DOM 版（DOM-3/4 の skiko 1:1 翻訳）が持つ部品を正書として取り込んだ。
クラス名は**変えない方向**で集約する（アプリの Kotlin を動かさないため）。

**読む順の約束**（P3・cascade 事故防止）: `tokens.css → base.css → fields.css → components.css → (overlays.css) → アプリ styles.css`
（fields.css は P9-b 新設・KM の実測 link 順で確認済 2027-01-01。overlay 系 `overlays.css` はアプリ本体の後・`touch.css` の前）。
konpetolin の素ファイルは**常にアプリ styles.css より前**に `<link>` する（アプリ固有の上書きが最後に勝つ。
バンドル禁止・素ファイルのまま）。

| クラス | 出典 | 備考 |
|---|---|---|
| `button-primary` / `button-ghost` / `wide` | KM・KP 共通 | primary=黄緑地・枠線タン・文字茶（kb-theme-palette 変更2/3） |
| `button-danger` | KP（2026-12-29 実機レビュー） | 破棄・削除の主張ボタン。**赤地 + 白抜太字**（薄い赤文字では主張不足だった場所から）。KP の「削除」がこれ。`layer-chip-danger`（赤文字版）は選択操作の「キャンセル」に残存 |
| `sheet-scrim` / `sheet` / `sheet-header` / `sheet-title` / `sheet-hint` / `sheet-actions` / `is-open` | KP（KM にも sheet 系あり） | 下から出るシート |
| `dialog-overlay` / `dialog-card` / `dialog-title` / `dialog-message` | KP | 中央ダイアログ |
| `toggle-row` / `toggle-thumb` / `toggle` / `is-selected` | KP（SegmentedToggle・DOM-9） | ピルが動くセグメント |
| `layer-row` / `layer-name` / `layer-chip` | KM・KP 共通（`layer-row` は共通 9 語彙のひとつ） | 選択は ink 縁 + 黄緑地 |
| `slider` | KP | `--slider-accent` で行ごと色を上書き可 |
| `booting` / `boot-error` | KP/KM 共通（P9-c 2026-12-30・両 index.html の起動行が `.booting` 正書） | 起動中/失敗の 1 行（base.css） |
| `is-active` / `is-hidden` | KM / KP | 状態接頭辞は `is-*` で統一 |
| `color-pick-row` / `color-picker` / `palette-fav` / `palette-row` / `palette-chip`（`is-active` / `is-fav`） | KM / KP（P15・2027-01-01） | 色ピッカー行（全幅 input + ☆）とお気に入り/履歴 chip（`components.css`） |

注: `layer-row` は**同名で別物の危険株**（P9-d 実測）。KM のはドラッグ行（横線）で正書（KP 由来の
縦リスト行）とは別物。KM 側が display/padding/border/地/角丸を全部打ち消して正書 base は実質
不活性（CDP 回帰確認済み）。同名語彙を「共通」安心で流し込まないこと。

未集約（現況 2027-01-01）: KM の `pill-group` / `choice-sheet` / `color-sheet` / `text-sheet` /
`done-dialog` / `page-surface` / `insert-menu` / `item-menu` / `trim-layer` / `paste-catcher`・
KP の `tool-bar` / `history-row` / `import-row` / `project-row` / `sel-actions-btns`・キャンバス幾何
（`zoom-layer` / `preview-*` / `*-overlay` 等）。消えたもの: `color-swatch` は B2 で `.color-picker` へ
リネーム済。シート内プレビュー/live 帯（`.color-preview` / `.color-live`）は正書へ昇格せず
**KM 実機 FB で撤去着地**（2027-01-01・`doc/kb-color-ui.md`）。

## 2. KP→KL 変数写像（P3 手術で使った対応・**foreground と surface を混同しない**）

| 旧（KP・暗地前提） | 新 | 意味の変化 |
|---|---|---|
| `--kp-paper`（明るい文字色） | `var(--kl-text)` | 明地化したので文字は ink |
| `--kp-card`（カード地…だが**文字色としても使用されていた**） | `var(--kl-text)` | KP の使用箇所はすべて文字色役だった |
| `--kp-mist`（dim 文字） | `var(--kl-text-dim)` | |
| `--kp-accent` | `var(--kl-accent)` | 柿 → 黄緑 |
| `--kp-card-float`（`#172126` の alpha） | `var(--kl-surface-float)` | 暗浮き → 白浮き |
| `--kp-ink`（地。dialog-card の background のみ） | `var(--kl-surface)` | |
| `rgba(23,33,38,α)` / `rgba(16,22,24,α)` | `rgba(0,0,0,α)`（影・shade）または scrim トークン | 影は黒由来で統一 |

**温存した変数（色ではない）**: `--kp-top-card-h`（JS が計測高さを流す幾何変数。**`--kp-` のまま
KP ローカルで生存**・2027-01-01 実測。rename 予定は取り消し）、
`--slider-accent`（パラメータごとの機能色・Kotlin がセット）。

## 3. 現行の制約（残っているもの）

- `--kl-danger` 白地 約 3.6:1（AA 4.5:1 未達）→ 枠・アイコン・大文字専用。本文文字に使わない。
  （黄緑地上の文字は `--kl-on-accent` 茶・太字専用。市松は `.checker` 着地・§4 末尾）

## 4. P3 実機レビューの反映（2026-12-29・ユーザー指摘）

- **枠線をタン / 文字を茶 / トグル枠なし**に変更（詳細とトークンは `doc/kb-theme-palette.md` §2 の変更記録）。
- **教訓: アプリ側に部品の皮膚（枠線・地・文字）の上書きを残すと、konpetolin 側の変更が cascade で
  埋もれる**（「プロジェクト読み込み」ボタンがタン枠に変わらなかった原因）。KP styles.css の
  `.button-*` / `.wide` 皮膚ブロックは削除し、**配置フック（`.history-row .button-ghost` 等の
  組み合わせセレクタと `.layer-chip` のサイズ上書き）だけ**残した。P4 の部品置換では同じ型を踏まないこと。
- **教訓2: 明地化は「元から無かった余白」を可視化する**。編集パネル `.tool-bar` は縦向き base が
  ブロック積み（行間 0）で、暗地の inset ピル背景が行を分けて見せていたため気づかれなかった。
  白-card 化で「マージンが 0」という実機報告に。→ base で `.layers-panel` とおなじ flex column +
  gap 10px を宣言（横長 media と同じ結論）。**行間を持たせる意図の無い要素は base で列化を宣言する**こと。
- \`.checker\`（components.css・P10 共通化 2026-12-30・KP プレビュー市松由来）: 透明を表す市松地。地=var(--kl-surface)（テーマ自追随）、目=空 45% リテラル（白地/灰地どちらでも成立）。KP \`.preview-pane\` は幾何だけ残り \`.checker\` と 2 クラスがけ
- `.field-input`（**`fields.css`**・P9-b 2026-12-30・KM `.field-input` の正書移管）: 入力欄（input/textarea 兼用）。地=`--kl-bg`・枠=タン 1px・角丸 10・`font:inherit`・min-height 62。**components.css に畳まず薄い 1 ファイルにした**——KM は `.sheet`/`.button-danger` 等が既存画面に衝突するため（2026-12-30 実測）。アプリ側の約束: **地は「器と 1 段違う」面を選ぶ**（白カード上=空色。空ページ上なら surface 側へ寄せる。プレゼン実測の教訓）
