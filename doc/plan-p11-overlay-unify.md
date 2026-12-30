# plan P11: オーバーレイパネルの統一（KM+KP・基準=KM アルバム作成 sheet）

起票 2026-12-30（ユーザー依頼）。「オーバーレイパネルの見た目が統一されていない。
konpetomoide のアルバム作成画面のものがマージン的にもよいのでそれに統一したい。
保守の簡易化と見た目の統一をしたい」。把握済み: KM=レイヤー編集画面 / KP=色値・線画 Parameter。
「ほかにもあるかもしれない」→ §1 で全数を洗い出す。

## 1. 現状洗出し（2026-12-30 実測読解）

### KM（`webapp/app/styles.css` + konpetolin `overlays.css`）

| 用途 | 構造 | 生成箇所 |
|---|---|---|
| **アルバム作成**・リネーム・削除確認・設定・印刷出力・色・テキスト・選択・完了（＝**基準**） | `.sheet-backdrop` > `.sheet`（`sheet-title/-message/-error/-actions/-options`） | `AlbumListDialogs.kt`・`ConfirmDialog.kt`・`DoneDialog.kt`・`ColorSheet.kt`・`TextSheet.kt`・`ChoiceSheet.kt`・`PrintPreviewOutputSheet.kt`・`SettingsScreen.kt` ほか |
| レイヤー編集画面 | `.layer-backdrop`(+`.is-scrubbing` E-10) > `.layer-panel` | `LayerPanel.kt`・`LayerScrub.kt` |
| 挿入メニュー | `.insert-menu-backdrop` > `.insert-menu`（行=`.insert-menu-item`） | `MenuLayer.kt` |

### KP（`webDom/src/wasmJsMain/resources/styles.css`）

| 用途 | 構造 | 生成箇所 |
|---|---|---|
| **色値パネル・線画 Parameter** | `.sheet-scrim.is-open` > `.sheet`（`sheet-header/-title/-hint/-actions`・`slider-row`） | `AppUiBottom.kt`（`openColorPanel()`・Parameter カード Open） |
| 保存完了ダイアログ | `.dialog-overlay.is-open` > `.dialog-card`（中央寄せ z40） | `AppUiDialogs.kt` |
| （対象外） | `layers-panel`/`project-panel` は下部スタック内の card（ scrim 無しの常駐）。`paint-overlay`/`selection-overlay` はキャンバスの描画用オーバーレイで「パネル」ではない | `AppUiBottom.kt` |

### 正書の現状（2 経路に分裂している＝今回の構造的犯人）

- `components.css` `.sheet`/`.dialog-card` … KP 系経路（560/82dvh 系几何）
- `overlays.css` `.insert-menu`/`.layer-panel`/`.sheet` … KM 系の**肌のみ**（面板地・暗幕・押下）。
  **几何は今も KM 自前**（P9-d 判定表の但し書き「キーボード inset/shift・sticky 操作行・面板不透明は
  KM の実測バグ修正の構造で、正書の 82dvh/半透明几何では壊れる。正書に吸収できる日が来たら載せる」）

## 2. 基準（KM アルバム作成）と KP sheet の差分

| 項目 | KM 基準 | KP |
|---|---|---|
| 暗幕色 | `--kl-scrim-strong` | `--kl-scrim`（薄い） |
| 配置 | grid `end center` + `grid-template-rows:100%` | flex `end/center` |
| backdrop padding | `calc(16px+safe-top+--keyboard-shift) 16px calc(16px+--keyboard-inset)` | 0（sheet の `margin-bottom: calc(28px+env(safe-bottom))`） |
| sheet 幅 | `max-width:420px` | `max-width:560px` |
| 高さ | `max-height:100%`（overflow auto） | `max-height:82dvh` |
| 角丸 | 18px | `32px 32px 28px 28px` |
| 内側 | `padding:18px 18px 0`・`gap:14px` | `padding:20px`・`gap:14px` |
| 面板地 | `--surface`（不透明） | `--kl-surface` |
| 操作行 | sticky bottom・地继承・自然幅 space-between（正書 `flex:1` への逆上書き） | `button flex:1` 全幅 |
| キーボード | `--keyboard-inset`/`--keyboard-shift`（KeyboardInset.kt）で上溢出・操作行隠れ対策済み | 対策なし（入力欄あるのに未対応） |

**統一値 = KM 基準**。KP 側の見た目は変わる（細くなる・角丸が立つ・暗幕が濃い・操作行 sticky）—
それが依頼の目的。KM は差分ゼロで正書へ移す（CDP 前後突合で証明）。

## 3. 実施方針（バッチ）

- **B1（konpetolin）**: `overlays.css` に「bottom sheet」幾何正書を新設 — 基準の backdrop/sheet/
  actions 構造 + **KM のキーボード変数（inset/shift）を吸収**（P9-d の butし書き「吸収できる日」の
  実行。変数はアプリ側 JS が載せる约定のまま `KeyboardInset.kt` 由来を明記）。KM の逆上書き
  （`.sheet-actions>button flex:none`）は正書の既定にするか議論（§5 決定②）。
  KM は自前 `.sheet` 幾何を削除して正書へ（**見た字节一致**・CDP diff 0 ゲート）
- **B2（KP）**: 色値・線画 Parameter の `.sheet-scrim/.sheet` を正書へ載せ替え（見た目変更の
  before/after スクショ提示）。KP にキーボード変数が必要か（色値パネルに RGB 入力欄あり）調査・導入
- **B3（パネル系）**: KM レイヤー編集画面（`.layer-panel`）を基準の暗幕語彙（scrim-strong or 薄幕の
  ままか）含む「面板系」として整理。E-10 scrub の薄幕特例は維持。**挿入メニューは形状別**
  （ドロップダウン）なので対象外の案（§5 決定③）
- **B4（dialog）**: KP `.dialog-card`（中央モーダル）と KM `ConfirmDialog`（基準 sheet 系）の系統を
  どちらに寄せるか決定してから実装（§5 決定①）

ゲート（全バッチ共通）: 各リポジトリ build 緑 → KM/B1 は **CDP 前後突合 diff 0**、KP/B2 は
before/after スクショ → 実機（KM・KP の iOS ホーム画面版。キーボードを出したときの操作行が
埋もれないことの確認を含む）。契約: プレゼンは対象外（プレゼンの dialog は C-4 で native 維持決定済み）。

## 4. 境界と所有

KM・KP はこれまで「ユーザーのリファクタ領域」扱いだった。本次元はユーザー依頼だが、
**実装を私が触ってよいか**は承認時に明示確認する（§5 決定④）。KP には `AppMountTest`（wasmJsTest）
という既存ゲートがある。

## 5. 決定記録（2026-12-30 ユーザー回答）

1. **dialog も下出し sheet 系へ寄せてよい**。「もし意味合い的に変えたくなったらクラスを復活、
   もしくはオプション新設」（→ B4 で中央ダイアログを sheet 化。後で別語彙が要ったときは
   `.dialog-card` 復活か `variant` オプションで対応する約束）
2. 操作ボタンの正書既定は **KM の自然幅+space-between で試す**。**確定前にコミットせず、
   見た目で判断する**（作者意見: KM 賛成 — `flex:1` 全幅が P9-d の「`.sheet-actions>button
   flex:none` 逆上書き」地雷の発生源。正書を自然幅にすれば地雷が構造的に消える）
3. 挿入メニュー（`MenuLayer.kt`=タップ位置に出る「挿入」「アイテム操作」ポップアップ。
   下出しシートではなく**指の根元に固定配置するメニュー**）は**本次元の射程外**を推奨
   （面板地・暗幕・押下は overlays.css で既に共有済み。幾何は「画面内へ寄せる固定配置」で
   別物）。ユーザー再確認待ち
4. **リファクタリング完了。以後 KM・KP をいじることを許可**。ただし実装は **kotlin-code-style
   skill 準拠**（日本語 KDoc・拡張関数・runCatching・400 行分割）。コードスタイル整理自体は
   別計画として起票 → **plan-p12-km-kp-code-style.md**

## 6. バッチ実施記録（2026-12-30・**試用中=未コミット**。見た目で判断してから確定）

### B1（konpetolin+KM）— **KM 差分ゼロ証明済み**

- `overlays.css` に「bottom sheet 幾何正書」新設（基準=KM アルバム作成の実測 computed を字节等価で昇格。
  キーボード inset/shift・sticky 操作行・自然幅ボタン `flex:none` を正書の既定に＝P9-d の逆上書き地雷が構造的消滅）
- KM styles.css の `.sheet-backdrop/.sheet/.sheet-actions(+button)` 幾何を削除（実測バグ教訓コメントは正書側へ継承）。
  固有修飾（title/error/options/色）のみ残置。**z-index は正書に置かない**（このファイルの約束=積み順はアプリ所有。
  KM=10 を自前 1 行に戻した）
- 突合: CDP `cdp_km_sheet.mjs` before(8080=HEAD dist)/after(8081=devDist 新 CSS) **computed JSON diff 0**
  （preview/p11/km_sheet_*.json）。`components.css` の KP 系 `.sheet-scrim/.sheet/.sheet-actions` 几何は削除し、
  語彙ポインターへ（560/82dvh/flex:1 の時代はここで終わり）

### B2（KP）— **KM 基準に一致。見た目の意図的変化あり**

- KP はすでに konpetolin-ui `BottomSheet` 読みと判明（色値/Parameter/移動先）。**部品側正書で統一**する形
- KP `index.html` に `overlays.css` link（styles.css の後ろ）。KP styles.css の sheet 几何削除・
  `z-index:30` だけ残す。`Main.kt` に `installKeyboardInset()`（RGB 入力欄のキーボード対策が KM と同じ口で有効に）
- 突合: `cdp_kp_sheet.mjs` before(9086=HEAD 静的+新 wasm)/after(9085)。after は backdrop grid/padding16/scrim .25・
  sheet 358(=390-32)px/420 cap/角丸18/padding 18 18 0/sticky+space-between/ボタン自然幅（`flexGrow 0`）で
  **KM と同一値**。スクショ 4 枚 preview/p11/kp_{color,param}_{before,after}.png
- **意図的変化**: 暗幕 0.4→0.25（KM の「面板ごし確認」設計）、面板 85% 半透明（キャンバスの透け是認か要確認）、
  幅 560→420、角丸 32→18、操作行 sticky+自然幅、REQ-7 の `margin-bottom 28px` は KM 基準（backdrop padding 16px）へ

### B3（KM レイヤー編集画面）— **実質ほぼ基準と同値。着底か浮动かユーザー判断待ち**

- `.layer-panel` は既に 420・角丸 18（上）・padding 18・暗幕 .25（E-10 scrub 特例 .12）で基準と共有範囲大。
  残差分=**画面底に着き幅 16px ギャップなし・下角丸なし**（safe-area は panel 内 padding）。
  浮动（sheet と同じ 16px ギャップ+全角丸）へ統一するかはスクショdeep-path 撮beforeにユーザー目視判断でよい

## 7. 試用中にユーザー目視待ち（2026-12-30）

0. **高さの窓半分ルール（ユーザー要求・実装済）**: 正書 `.sheet` の `max-height: 100%` を
   **`min(50dvh, 100%)`** に（超えたら全画面に伸ばさず中でスクロール。`min(...,100%)` で
   キーボード圧縮時は可用高優先＝溢出再発防止）。実測: KP Parameter（長内容）=390px（=50dvh）に
   収まり内部スクロール・操作行 sticky 常時可視／KP 色値・KM 作成（短内容）は無変化（**KM diff 0 維持**）。
   **留意**: sticky 操作行の下地が 85% 透過なので、スクロール内容が薄く透ける（スクショ param_after の
   Reset 下の「Edge fade」）。下地を不透明（`--kl-surface`）にするのは正書の変更として要判断
1. **KP シートの半透明（85% `--kl-sheet`）** — キャンバスアプリなので地が透けて文字の読みやすさが KM より課題。
   不透明寄りがよければ「シート不透明オプション」を正書に置く話（決定①のオプション新設延長）
2. **レイヤー編集パネルの着底**（B3）— 浮动（16px ギャップ+全角丸）に統一するか現状着底のままか
3. OK なら全バッチ分をコミット（3 リポジトリ）→ B4（dialog sheet 化）へ

