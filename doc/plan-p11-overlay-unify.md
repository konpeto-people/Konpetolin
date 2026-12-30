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

- `components.css` `.sheet`/`.dialog-card` … KP 系経路（560/82dvh 系幾何）
- `overlays.css` `.insert-menu`/`.layer-panel`/`.sheet` … KM 系の**肌のみ**（パネル地・暗幕・押下）。
  **幾何は今も KM 自前**（P9-d 判定表の但し書き「キーボード inset/shift・sticky 操作行・パネル不透明は
  KM の実測バグ修正の構造で、正書の 82dvh/半透明幾何では壊れる。正書に吸収できる日が来たら載せる」）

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
| パネル地 | `--surface`（不透明） | `--kl-surface` |
| 操作行 | sticky bottom・地继承・自然幅 space-between（正書 `flex:1` への逆上書き） | `button flex:1` 全幅 |
| キーボード | `--keyboard-inset`/`--keyboard-shift`（KeyboardInset.kt）で上溢出・操作行隠れ対策済み | 対策なし（入力欄あるのに未対応） |

**統一値 = KM 基準**。KP 側の見た目は変わる（細くなる・角丸が立つ・暗幕が濃い・操作行 sticky）—
それが依頼の目的。KM は差分ゼロで正書へ移す（CDP 前後突合で証明）。

## 3. 実施方針（バッチ）

- **B1（konpetolin）**: `overlays.css` に「bottom sheet」幾何正書を新設 — 基準の backdrop/sheet/
  actions 構造 + **KM のキーボード変数（inset/shift）を吸収**（P9-d の但し書き「吸収できる日」の
  実行。変数はアプリ側 JS が載せる約束のまま、`KeyboardInset.kt` 由来を明記）。KM の逆上書き
  （`.sheet-actions>button flex:none`）は正書の既定にするか議論（§5 決定②）。
  KM は自前 `.sheet` 幾何を削除して正書へ（**見たバイト一致**・CDP diff 0 ゲート）
- **B2（KP）**: 色値・線画 Parameter の `.sheet-scrim/.sheet` を正書へ載せ替え（見た目変更の
  before/after スクショ提示）。KP にキーボード変数が必要か（色値パネルに RGB 入力欄あり）調査・導入
- **B3（パネル系）**: KM レイヤー編集画面（`.layer-panel`）を基準の暗幕語彙（scrim-strong or 薄幕の
  ままか）含む「パネル系」として整理。E-10 scrub の薄幕特例は維持。**挿入メニューは形状別**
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
   （パネル地・暗幕・押下は overlays.css で既に共有済み。幾何は「画面内へ寄せる固定配置」で
   別物）。ユーザー再確認待ち
4. **リファクタリング完了。以後 KM・KP をいじることを許可**。ただし実装は **kotlin-code-style
   skill 準拠**（日本語 KDoc・拡張関数・runCatching・400 行分割）。コードスタイル整理自体は
   別計画として起票 → **plan-p12-km-kp-code-style.md**

## 6. バッチ実施記録（2026-12-30・**試用中=未コミット**。見た目で判断してから確定）

### B1（konpetolin+KM）— **KM 差分ゼロ証明済み**

- `overlays.css` に「bottom sheet 幾何正書」新設（基準=KM アルバム作成の実測 computed をバイト等価で昇格。
  キーボード inset/shift・sticky 操作行・自然幅ボタン `flex:none` を正書の既定に＝P9-d の逆上書き地雷が構造的消滅）
- KM styles.css の `.sheet-backdrop/.sheet/.sheet-actions(+button)` 幾何を削除（実測バグ教訓コメントは正書側へ継承）。
  固有修飾（title/error/options/色）のみ残置。**z-index は正書に置かない**（このファイルの約束=積み順はアプリ所有。
  KM=10 を自前 1 行に戻した）
- 突合: CDP `cdp_km_sheet.mjs` before(8080=HEAD dist)/after(8081=devDist 新 CSS) **computed JSON diff 0**
  （preview/p11/km_sheet_*.json）。`components.css` の KP 系 `.sheet-scrim/.sheet/.sheet-actions` 幾何は削除し、
  語彙ポインターへ（560/82dvh/flex:1 の時代はここで終わり）

### B2（KP）— **KM 基準に一致。見た目の意図的変化あり**

- KP はすでに konpetolin-ui `BottomSheet` 読みと判明（色値/Parameter/移動先）。**部品側正書で統一**する形
- KP `index.html` に `overlays.css` link（styles.css の後ろ）。KP styles.css の sheet 幾何削除・
  `z-index:30` だけ残す。`Main.kt` に `installKeyboardInset()`（RGB 入力欄のキーボード対策が KM と同じ口で有効に）
- 突合: `cdp_kp_sheet.mjs` before(9086=HEAD 静的+新 wasm)/after(9085)。after は backdrop grid/padding16/scrim .25・
  sheet 358(=390-32)px/420 cap/角丸18/padding 18 18 0/sticky+space-between/ボタン自然幅（`flexGrow 0`）で
  **KM と同一値**。スクショ 4 枚 preview/p11/kp_{color,param}_{before,after}.png
- **意図的変化**: 暗幕 0.4→0.25（KM の「パネル越し確認」設計）、パネル 85% 半透明（キャンバスの透けを容認するか要確認）、
  幅 560→420、角丸 32→18、操作行 sticky+自然幅、REQ-7 の `margin-bottom 28px` は KM 基準（backdrop padding 16px）へ

### B3（KM レイヤー編集画面）— **実質ほぼ基準と同値。着底かフローティングかユーザー判断待ち**

- `.layer-panel` は既に 420・角丸 18（上）・padding 18・暗幕 .25（E-10 scrub 特例 .12）で基準と共有範囲大。
  残差分=**画面底に着き幅 16px ギャップなし・下角丸なし**（safe-area は panel 内 padding）。
  フローティング（sheet と同じ 16px ギャップ+四隅角丸）へ統一するかはスクショdeep-path 撮beforeにユーザー目視判断でよい

## 7. 試用中にユーザー目視待ち（2026-12-30・**第 2 ラウンド**）

**固定した修正（ユーザー FB により試用内に反映済）**:
- **B3 レイヤー編集パネルフローティング化**（FB:「マージンが古い状態で統一感が無い」）: 正書の暗幕幾何に
  `.layer-backdrop` を参加（左右 16px ギャップ）。パネルは四隅角丸 18・padding 18 フラット・
  地は正書 skin の 85% に統一（着底/下角無しの旧形状を退役）。E-10 scrub の touch-action/薄幕特例は
  アプリ側のまま。実測 panel box=[16,546,374,764]（他シートと同一の収まり）
- **KP 色値の下マージン**（FB:「OS の操作と重なる再発」）: 原因は構造——「シート padding-bottom 0 +
  操作行の 18px が下端を覆う」設計は**操作行の無いシートだと下余白ゼロ**だった。正書に
  `.sheet:not(:has(> .sheet-actions)) { padding-bottom: 18px }`（操作行がある KM 基準は 1px も不変）。
  実測: 色値の内容下端=746（画面下から 34px 離れる）
- 教訓: origin 単位の SW precache で検証が旧表示になる罠（kb-wasm-bridge §B-19）

**目視待ち（第 2 ラウンド）→ 2026-12-30 ユーザー OK（確認環境。全ゲート緑: konpetolin/KM/KP build+プレゼン 57/0/0+embed 一致でコミット）**
1. **KM アルバム作成シートも「半分ルール」で中でスクロールするようになった**（内容 422px>半分の 390px の
   ため。ルール自体の要求どおりだが KM の見た目の変更なので確認を）
2. **レイヤー編集パネルのフローティング**（スクショ preview/p11/km_layerpanel_float.png=モック DOM。実物の行の見た目は
   KM 実機で）
3. **KP 色値の下余白**（スクショ kp_color_fix.png）
4. **操作行下地の透け**（Parameter のようにスクロールするシートで Reset/Process の下を内容が通るとき透ける。
   下地を不透明 `--kl-surface` にするか）
5. **KP シート全体の透け感**（85%。キャンバスが透ける。不透明寄りオプションを正書に足すか）

## 8. B4（dialog 下出し化）+ SW 更新バー sheet 化（2026-12-30・ユーザー「OK完璧」→ **P11 完了 ✅**）

- **dialog 下出し化（決定①の実行）**: `Dialog`（konpetolin-ui）は DOM 語彙（`dialog-overlay/dialog-card`）
  そのまま、ボタンを `.sheet-actions` 操作行へ遅延格納（`BottomSheet` と同パターン）。`overlays.css` 正書に
  `.dialog-overlay`（暗幕幾何・`is-open` 開閉も `BottomSheet` と共通）と `.dialog-card`（`.sheet` と同一幾何）
  を参加させた。`components.css` の中央配置幾何は退役（見出し/本文の肌のみ残置）。
  **KP styles.css の中央配置幾何も退役、`z-index:40`（積み順=アプリ所有）のみ残留**
- **実バグ 1 件をスクショで発見・修正**: 全幅クラス `.wide`（components.css `width:100%`）が横並び操作行と
  衝突し「キャンセル」がカード外へ → dialog ボタンから `wide` 除去（決定②自然幅に合流）+
  正書 `.sheet-actions` に `flex-wrap:wrap`（3 ボタン行の折り返し。1 列に収まる行=KM 基準は表示不変）
- **縦積みオプション**（ユーザー要求「取り込み方法 3 択は横一杯の縦並び」）: 正書
  `.sheet-actions.is-stacked`（column+stretch=全幅縦積み）+ `Dialog.stackActions()`。
  採用は KP の取り込み方法のみ。実測 3 ボタン全幅 320px 縦積み
- **SW 更新バーの sheet 化**（ユーザー質問「同じオーバーレイにできるか」→できます）: `sw-client.js` のバーを
  フローティング sheet カード（左右/下 16px・角丸 18・`--kl-sheet` 地・細縁）へ。**暗幕なしの非ブロッキング**
  （「あとで」放置で作業続行できるのが存在理由）、**自動 reload 禁止不変**、**インライン自己完結**
  （バーは更新前の旧ページに描かれ旧ページは正書 CSS を読めないため幾何値の写し。教訓 kb-pwa-shell 相当）。
  CDP 実更新 E2E: 新版 sw.js 焼成→`update()`→バー box [16,692,374,764]・「あとで」で消える・無再読 ✓。
  **注意（仕様）**: バーはページ上の sw-client が描くので、新フォームは「1 回リロードした後」の更新から
- **検証**: CDP（`preview/tools/cdp_kp_dialog.mjs`/`cdp_kp_bar.mjs`）— 保存ダイアログ box [16,541,374,764]
  （他シートと同一の収まり）・裏タップ閉／取り込み方法 3 ボタン fits:true・スクショ
  `preview/p11/kp_dialog*_b4.png`/`kp_sw_bar_b4.png`。ゲート: konpetolin build/publish・KM sync・
  KP dist・プレゼン checkEmbeddedDist 全緑（プレゼンは dialog 語彙も overlays.css も使わないため差分 0 確認）
- **P11 締め**: B1（KM 幾何移管 diff0）/B2（KP 正書一致）/B3（レイヤーフローティング+下余白）/B4（dialog 化）済。
  挿入メニュー（`.insert-menu`）は決定③どおり**射程外**（MenuLayer 独自のまま）。透過系オプション
  （#4/#5）は現状維持（要望が出たら正書にオプション）



