# kb-color-ui — 色指定 UI 統一の決定と落とし穴（P15）

append-only。出典: konpetolin P15（2027-01-01・plan-p15 は完了廃棄・git 履歴）／
Konpainter issue #54（B2）／Konpetomoide issue #24（B3）。
色値指定は **iOS 標準カラーピッカー（`<input type="color">`）へ全委託**し、色指定 UI は
「ピッカー入口 + お気に入り/履歴チップ」のみに統一した（2027-01-01 ユーザー方針・実機 OK 済）。

## 1. 決定（D-P15a〜f・2027-01-01 ユーザー）

- **D-P15a**: RGB 数値入力を**完全撤去**。KM 側 `doc/kb-editor-color.md` の「ピッカーが開けない
  環境の保険として RGB 数値入りを必ず併設」教訓は**改訂**（受け皿はピッカー + お気に入り/履歴へ委譲）
- **D-P15b**: KM のプリセット 4 色（墨 `0xFF26241F` / 白 / 黄 / 水色）は**お気に入りのシード**
  として初回起動（favorites 空）時に注入。静的スォッチ行は消える
- **D-P15c**: 共通の色表現は `Long` 0xAARRGGBB。KP は境界拡張で `Int` RGBA packing と変換
- **D-P15d**: 履歴の記録タイミングは **KP=塗りコミット時 / KM=決定時（外側タップ含む）**。
  live 適用中は履歴に載せない
- **D-P15e**: ピッカー行は**横幅いっぱい + 同列右に☆**（ユーザー sketch）。チップ行は別行。
  KP は太さ/許容/ブラシを色 UI の上へ入れ替え、チップ行が最下段
- **D-P15f**: **alpha 0 =「無し/消しゴム」**を統一規則とする（KP の ERASER と KM の
  `COLOR_NONE` が同値化）。alpha 0 は favorites/recents に入れない

## 2. 落とし穴・契約（実測）

- **RGBA→ARGB の恒等化の罠**: disk CSV は RGBA 順 8 桁 hex・カンマ区切り（KP の localStorage
  既存形式をそのまま正書とした → KP はアップグレード後も既存のお気に入り/履歴が引っ越し不要）。
  チャンネルを摘み替えて A を最上位へ移すとき、摘み替えを誤ると**恒等変換になって静かに壊れる**。
  `172126ff ⇄ 0xFF172126` を `ColorPaletteTest` で固定（実測で赤くなって検出した）
- **壊れた localStorage で起動を止めない**（KP PAL-2 からの契約）: 読めない項目は黙って捨て、
  生トークンは `decodePaletteCsv(raw, onGarbage)` の診断フックで最後に 1 回受け取れる（既定無動作）
- **ピッカー表示中のオーバーレイ隠しは `opacity:0` のみ**（KM K24/#22 実測・出典 Konpetomoide #22）。
  `visibility`/`display` は blur を往復してピッカーが壊れる。生存機構は「透過 + 100ms poll・
  外側タップ=決定・Escape=キャンセル」。**プレビュー帯と画面上端 live 帯は撤去着地**
  （KM 実機 FB 2027-01-01・シートは「全幅ピッカー+☆」「お気に入り→履歴チップ」「操作行」の 3 行。
  色が変わるフィードバックの役目は live 適用の**編集中の実物**が担う）
- 永続化キーは**アプリ所有**: KP は既存 2 キー（`kp.palette.favorites` / `kp.palette.recents`）流用、
  KM は新設（`LocalStorageGlue` 使用）

## 3. 共有の形（YAGNI 教訓・B3 射程改訂）

- 共有するのは **`app.konpetolin.ui.ColorPalette`（純ロジック・konpetolin-ui commonMain）** と
  **CSS 正書語彙**（`.color-pick-row` / `.color-picker`（全幅）/ `.palette-fav` / `.palette-row` /
  `.palette-chip(.is-active/.is-fav)`・`css/components.css`）だけ
- モーダルシートの部品化（`mountColorSheet` / `renderPaletteRow` を konpetolin-ui へ）は**中止**。
  モーダルを消費するのは KM だけで KP はインライン行のため、共有ライブラリに置く意味がない。
  **シートは KM 所有の `webapp/components/ColorSheet.kt` のまま**その場改造した。
  作りかけの konpetolin 側差分（`feat/p15-b3-color-sheet-parts`）は破棄済
- KM の `.swatch` は編集メニューと共用 → chip 行への一本化はメニュー側と突き合わせが必要
