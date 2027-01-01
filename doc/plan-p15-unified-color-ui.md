# plan-p15 — 色指定 UI 統一（ピッカー + お気に入り/履歴）

出典: 2027-01-01 ユーザー依頼「Konpetomoide の ColorSheet.kt の色指定オーバーレイ機能と、
Konpainter の色つけツールの機能を統一したい。**色値指定は iOS 標準のカラーピッカーへ移譲**し、
色指定 UI は カラーピッカー（ピッカー表示中はオーバーレイを透明）と お気に入り/履歴 UI のみにする」。

## 1. 目的・方針

- **色値の指定口は iOS 標準カラーピッカー（`<input type="color">`）へ全委託**する。
  自前の RGB オーバーレイ（KP 色値パネル）や RGB 数値入力（KM シート）は作らない・置く
- 共通の色指定 UI は 2 つだけ:
  1. **ピッカー入口**（開いたらオーバーレイを `opacity:0` で透過 — KM K24/#22 の実機済み実装を継承）
  2. **お気に入り + 最近使ったチップ**（KP PAL-1/2/3 の知見を正書化）
- 純ロジックと部品は **konpetolin に吸収**し、KM・KP が同一ソースを読むようにする

## 2. 現状突合（2027-01-01 実測）

| | Konpetomoide `webapp/components/ColorSheet.kt` | Konpainter 色つけ |
|---|---|---|
| 形 | モーダルシート（`mountColorSheet`） | インライン（ツールバー行 + 「色値」オーバーレイ） |
| 選び口 | プリセットスォッチ / ネイティブピッカー / RGB 数値入力 | ネイティブ swatch / 「色値」RGB オーバーレイ（REQ-4 v2） |
| 固有の知見 | ピッカー操作中 `opacity:0` 透過 + 画面上端 live 帯 + 100ms poll（K24・#22 実機 OK）。外側タップ=決定。「無し」= alpha 0 | お気に入り⭐ + 最近 LRU + localStorage CSV（PAL-1/2/3。`ColorPalette.kt` 純ロジック） |
| 色表現 | `Long` 0xAARRGGBB | `Int` RGBA packing |

ピッカー操作の知見は KM 側に、お気に入り/履歴の知見は KP 側にあり、どちらも相手に無い。

## 3. 設計

### 3.1 konpetolin への配置

- **純ロジック**（B1・本 PR）: `konpetolin-ui` commonMain `app.konpetolin.ui.ColorPalette`
  （favorites / recents・LRU・CSV 符号化）+ commonTest（jvmTest で緑）。KP `ColorPalette.kt` の吸収
- **UI 部品**（B3）: `konpetolin-ui` wasmJsMain に
  - `mountColorSheet`（モーダル。KM ColorSheet.kt を移植し、プリセット行と RGB 入力をチップ行へ差し替え）
  - `renderPaletteRow`（★ + お気に入り→履歴チップの共有レンダラ。KM シート内と KP ツールバーが同一ソース）
- **CSS 正書**（B1）: `css/components.css` に `.color-pick-row` / `.color-picker`（全幅）/ `.palette-fav` /
  `.palette-row` / `.palette-chip(.is-active/.is-fav)`。シート内プレビュー帯
  （`.color-preview` / `.color-live` / `.color-preview-hex`）は B3 で部品とともに昇格
- **永続化はアプリ所有のまま**（ストレージキー名はアプリが持つ）: KP は既存 2 キー流用、
  KM は `LocalStorageGlue`（konpetolin-dom・既有）で新規キー

### 3.2 色表現と_disk 互換

- 共通 API の色は **`Long` 0xAARRGGBB**（D-P15c）。KP は境界で `Int` RGBA packing ↔ 変換
- **alpha 0 =「無し/消しゴム」**を統一規則とする（KP の ERASER と KM の `COLOR_NONE` が同値化）。
  alpha 0 は favorites/recents に**入らない**
- localStorage CSV は **KP の disk フォーマット（RGBA 順 8 桁 hex・カンマ区切り）を維持** →
  KP はアップグレード後も既存のお気に入り/履歴が引っ越し不要で読める（テストでフォーマット固定）

### 3.3 レイアウト

**KP（インライン・ツールバー。太さ/許容/ブラシを色 UI の上へ入れ替え・D-P15e）**:

```
[色つけ | 拡張 | 選択]
太さ ────────────
許容 ────────── → IMG_7726
ブラシ [単純 | ぼかし]
[🎨 カラーピッカー（横幅いっぱい）][☆]     ← 1 行（ユーザー sketch 2027-01-01）
★お気に入り… │ 履歴…                      ← チップ行（PAL-2 のまま最下段）
```

- 「色値」ボタンと RGB オーバーレイ（`openColorPanel` / `rgbRows` / 色値 `BottomSheet`）は退役
- ツールバーの `color-swatch` は正書 `.color-picker` へリネーム（全幅化）

**KM（モーダルシート）**:

```
見出し「文字色」                    [Close]
[プレビュー #172126]      ★
カラーピッカー [🎨 全幅]              ← 開いている間シートは opacity:0・live 帯 + poll（K22/#24 継承）
お気に入り ★●●● │ 履歴 ●●●●●        （allowNone のとき ×チップ =「無し」）
[キャンセル]                 [決定]   （外側タップ=決定・Escape=キャンセル）
```

- プリセットスォッチ行・RGB 数値入力は削除。履歴・お気に入り・ピッカーが最後の受け皿になる

## 4. 手順と完了条件（D-U3: KP 実機 → KM 実機）

| バッチ | 内容 | 完了条件 |
|---|---|---|
| B1（本 PR・konpetolin のみ） | palette 純ロジック昇格 + jvmTest + CSS 語彙昇格 + 辞書更新 | `./gradlew build` 緑。既存アプリ挙動に影響なし（加算のみ） |
| B2（KP） | 色値オーバーレイ退役・行入れ替え・全幅ピッカー + ☆・palette を konpetolin 座標へ | KP 実機で色つけ・お気に入り/履歴（**既存 localStorage がそのまま読める**こと）・undo をユーザー確認 |
| B3（KM） | `mountColorSheet` / `renderPaletteRow` を konpetolin-ui に実装。KM 載せ替え（プリセット/RGB 削除・お気に入りシード・localStorage 永続化）。`kb-editor-color.md` 教訓改訂 | KM 実機で 4 箇所（文字色/敷き/背景/線）+ ピッカー透過・スポイド・外側タップ=決定 + 履歴決定時記録をユーザー確認 |

✅ はユーザー実機確認 OK を受けてから付ける。

## 5. 決定記録（2027-01-01・ユーザー「残りの決定は推奨でよい」+ ピッカー行要望）

- **D-P15a**: RGB 数値入力を**完全撤去**。`doc/kb-editor-color.md` の「ピッカーが開けない環境の
  保険として RGB 数値入りを必ず併設」教訓は**改訂**（受け皿はピッカー + お気に入り/履歴に委譲）。
  B3 で kb に改訂を記録
- **D-P15b**: KM プリセット（墨/白/黄/水色）は**お気に入りのシード**として初回起動（favorites 空）時注入。
  静的スォッチ行は消える
- **D-P15c**: 色表現は `Long` 0xAARRGGBB（KP は境界拡張で Int RGBA packing と変換）
- **D-P15d**: 履歴の記録タイミングは **KP=塗りコミット時（既存）/ KM=決定時（外側タップ含む）**。
  live 適用中は履歴に載せない
- **D-P15e**: ピッカー行は**横幅いっぱい + 同列右に☆**（ユーザー sketch）。チップ行は別行
- **D-P15f**: alpha 0 =「無し/消しゴム」共通規則で favorites/recents に入れない

## 6. リスク

- **focus/blur/poll ライフサイクルの移植破れ**（K24 教訓: 隠し方は `opacity` のみ。`visibility`/
  `display` は blur 往復する）→ B3 は `ColorSheet.kt` の機構を**そのまま移植**し、書き直さない
- **境界変換（Int RGBA ↔ Long ARGB）のチャンネル順間違い** → CSV フォーマットテストで固定
- **KP の disk 破壊＝ユーザーのお気に入り消失** → 既存 localStorage 文字列をテストに埋めて固定
- KM はピッカーが開けない環境で受け皿が減る（D-P15a で許容済み）
- KM の `.swatch` は編集メニューと共用 → B3 でチップ行への一本化の可否を menu 側と突き合わせる
- KM は `konpetolin-ui` 依存がまだ無い → B3 で dependency 追加（klib 互換: kotlin バージョン同一の約束はAGENTS のとおり）
