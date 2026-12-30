# plan-p3-css-unify — CSS 統一基盤と Konpainter 配色統一（P3）

作成: 2026-12-29。親計画: `doc/plan-konpetolin.md`（決定 D-U2 配色完全統一 / D-U5 パレット）。
進捗: `doc/PROGRESS.md` P3。パレット実測値: `doc/kb-theme-palette.md`。

## 1. 目的

見た目の統一化の土台を konpetolin の**素の CSS 3 枚**（バンドル禁止・`<link>` 素読み）として置き、
Konpainter を統一パレット（マスコット由来・黄緑主役）に乗せる。部品の**構造**（クラス語彙）も
この 3 枚で正書化する。KP の部品を components.css に置換する手術は Kotlin 側の改造を伴うため P4 に回す。

## 2. 作るもの（konpetolin `css/`）

| ファイル | 中身 |
|---|---|
| `tokens.css` | `:root` の `--kl-*`（実測パレット）+ 重み/浮き派生（`--kl-surface-float` / `--kl-scrim` / `--kl-scrim-strong`）+ `--kl-font` + `color-scheme: light` |
| `base.css` | reset（box-sizing / margin）・body（地・文字・font stack）・`button/input { font: inherit }`・`button:disabled` グレーアウト・`.booting` / `.boot-error` |
| `components.css` | 部品正書（cartoon: ink 2px 輪郭 + 角丸）: `button-primary/button-ghost/wide`・`sheet-scrim/sheet/sheet-header/sheet-title/sheet-hint/sheet-actions`・`dialog-overlay/dialog-card/dialog-title/dialog-message`・`toggle-row/toggle-thumb/toggle/is-selected`・`layer-row/layer-name/layer-chip`・`slider` |

クラス語彙の辞書と KP→KL 変数写像は `doc/kb-css-vocabulary.md`（P4 以降の置換の基準表）。

## 3. Konpainter 移行（配色統一の手術）

- **dist への乗せ方**: `:webDom` の `wasmJsMain.resources.srcDir(../../konpetolin/css)` で 3 枚が
  resources として dist に乗り、SW のバージョン材料にも自動で入る（コピー手順を作らない）。
- **index.html**: `<link>` を `tokens.css → base.css → components.css → styles.css` の順で先頭に足す
  （アプリ固有 styles.css が最後に勝つcascade順）。`theme-color` を `#A8D8F8` に。
- **styles.css 手術（色だけ・レイアウト不変）**:
  - `:root`（`--kp-*` パレット定義）削除、`html,body` は幾何（height/width/overflow）だけ残す。
  - `var(--kp-*)` → `--kl-*` 写像（foreground→text、mist→text-dim、card→text、accent→accent、
    card-float→surface-float、ink→surface）。
  - ハードコード hex / rgba をトークンまたは**インク由来の半透明**（`rgba(0,0,0,α)`）へ。
    影・scrim・shade はインク半透明（黒由来）で統一。
  - 機能色は触らない: `--slider-accent`（Kotlin が行ごとに設定）、`--kp-top-card-h`（幾何変数・P4 で rename）。
- レイアウト・サイズ・z-index・touch-action は 1 行も変えない（1:1 再実装の骨格保全）。

## 4. 完了条件

- KP が統一パレット（空 bg + 白フローティング + 黄緑アクセント + ink 輪郭）で**動く**（ビルド緑・dist 焼き込みに 3 枚が入る）。
- クラス語彙辞書が kb にある。
- **実機目視（ユーザー）**: KP 全画面（プレビュー / トグル / シート / ダイアログ / レイヤーパネル / ツールバー / 市松）。
  特に「黄緑 accent が白紙キャンバス上の機能要素（破線枠・chip 縁）で弱い」見立て → 実機で確認し
  必要なら機能用の別トークン（例: ink 境界）を P4 で追加。

## 5. リスク

- **KP の機能可読性**: 暗地前提だった要素（破線枠・診断 pill・chip 縁）が明地化で見えなくなる恐れ（§4 の見直し条項で吸収）。
- cascade 事故防止: 3 枚は styles.css より**前**に読む。KP の `is-hidden` 等の順序依存コメント（後勝ち）は.styles.css 内で完結しているため不変。
- Konpetomoide は P6 まで触らない（styles.css 完コピ凍結の教訓）。
