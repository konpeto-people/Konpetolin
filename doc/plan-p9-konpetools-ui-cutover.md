# plan-p9 — プレゼンフロントの UI 載せ替え（段階移行）と流用可能部品の洗い出し

立案: 2026-12-29（ユーザー依頼「UI 載せ替えも検討したい。まず konpetolin を使用するようにした後で
段階的な移行を考えていきたい。流用可能部品の洗い出しもタスクに入れたい」）。
前提: **P8（契約 `doc/kb-embed-mode.md`）の基盤切替完了が本計画の入口**。テーマ（dark）は
P10 として分離し完了済・廃棄 plan の代わりは `doc/kb-theme-palette.md` §6 と PROGRESS P10 行
（UI 載せ替えと直交するため）。

## 1. 目的

- konpetolin-ui の部品（シート・ダイアログ・トグル・ボタン・キーボード inset 等）と、
  プレゼンフロント `Kmp/web` が自前で持つ UI（Pad/Host/Display/Mic の DOM）の**重複を洗い出し**、
  番号付き一覧表からユーザーが選んだものだけを**段階的に載せ替える**
- 載せ替えのたびに **DOM 出力契約（konpetools `doc/web-dom-contract.md`）と検査台
  （check-browser.ts・`:contract` golden）をゲート**として通す。契約は「載せ替えの副产物で
  静かに動かない」ための唯一の網

## 2. 手順

### P9-0 洗い出し（実装ゼロ・表だけ。ユーザーが選べる状態までが完了）

1. `Kmp/web` の画面別 DOM 棚卸し: 画面（Pad/Host/Display/Mic/Url 共有シート）ごとに
   「自作 UI パターン」を列挙（ボタン・リスト行・シート/モーダル（native `<dialog>`）・トグル・
   入力欄・QR 表示・弾幕ステージ・字幕行・カーソル行…）
2. konpetolin-ui 側の実部品と突合し、各行を **①そのまま流用可 / ②クラス語彙の橋渡しで流用可 /
   ③契約が先（DOM 出力が検査台に凍結されており変えられない）/ ④該当なし（プレゼン固有）** に分類
3. 番号付き一覧表を本 plan の追記セクション（または kb 化）に置く。行には
   「現 DOM（契約セレクタ）・載せ替え後の DOM・検査台の該当検査・リスク」を添える
- **完了条件**: 一覧表完成 → ユーザーが「この番号をやる」と選ぶ（ここで首次実装着手）

### P9-1〜n 選別された載せ替え（1 部品 = 1 作業単位）

- 1 部品ずつ: 載せ替え → `:contract`/`:web` ビルド緑 → `check-web-artifact` 一致 →
  `check-browser.ts`（実セレクタ検査）緑 → lt-check → **ユーザー実機**。次へ進むのは OK 後
- 契約を崩す載せ替え（③に該当）は原則やらない。やる場合は**契約側の更新を先にユーザー承認**
  （検査台のセレクタ更新と実機確認がセット）

## 3. 完了条件（計画全体）

- 洗い出し表の「やる」と指名された行すべてが実機 OK。指名されなかった行は「③契約が先」等に
  理由が明記されたまま残ってよい（**全載せ替えが目的ではない。契約と実機が常に上位**）

## 4. リスク

- 載せ替えは DOM 出力を変えうる = 検査台の網から漏れると「動くが壊れる」になる。
  検査台に無いセレクタ（新部品の markup）は**載せ替え前に契約表へ追記**してから入る
- konpetolin-ui は PWA アプリ（KP/KM）前提の部品（safe-area・キーボード inset・SW 更新バー連動）が
  混在する。プレゼンは WebView/ブラウザ全屏・ホストサーバ配信なので、依存する CSS 変数
  （`--keyboard-inset` 等）が無い環境でも壊れないことの確認が流用評価の基準になる

## 5. P9-0 流用部品洗い出し表（2026-12-29・実装ゼロ・ユーザーが番号を選ぶまでが完了）

棚卸しの出典: konpetools 側 5 画面の実コード + `doc/web-dom-contract.md`（★=check-browser が
アサート）+ `scripts/lt-check/check-browser.ts` の検査行。konpetolin 側は `css/` 4 本
（tokens/base/components/overlays）と `app.konpetolin.ui` の部品（BottomSheet/Dialog/SegmentedToggle）。

分類記号: **①そのまま流用可 / ②橋渡しで流用可（DOM・契約は触らず肌だけ寄せる）/
③契約が先（DOM 出力を変えると検査台が落ちる。契約+検査台更新+ユーザー承認が先）/ ④プレゼン固有**

前提として **DOM ヘルパ・Signal・async は P8-③ で流用済み**（`app.konpetolin.*` import 化済み・
表外）。以下は CSS 肌と UI 部品の行。

| # | パターン | 現 DOM（契約セレクタ） | 載せ替え先（konpetolin） | 分類 | 検査台 | リスク・備考 |
|---|---|---|---|---|---|---|
| 1 | **配色トークン 2 枚** | `styles.css` の `:root`（dark 既定）+ `html.light`（`--bg --fg --accent…` 13+13 変数）。Theme.kt は `html.light` 付け外しのみ | `css/tokens.css` の `--kl-*`（既定=ライト）。プレゼン dark は P10 の `data-theme=dark` 1 枚と同機構に寄せる | ② | テーマ検査なし（契約外） | **P10 と同一の土台**。先にやると P10 が楽。`state.theme`（SSE）追随は維持 |
| 2 | **フォント** | `--font` = システムスタック | `--kl-font`（M PLUS Rounded 1c→フォールバック。@font-face はアプリ側） | ② | なし | KP/KM と見た目統一の主役。バンドル禁止・`<link>` 素読み前提を embed 側に合わせる |
| 3 | **標準ボタン** | `button.btn`（`.mini .primary .warn .down`）＝契約 §4/§4.1・検査 :114,:141,:163,:238 | `.button-primary/.button-ghost/.wide/.button-danger`（components.css） | 肌だけ **②**（`.btn` の地を `--kl-accent` 等に）。クラス置換は **③** | :114-115,141,163-171,238 | `.btn` は契約 frozen。フル置換は「btn 追放」契約改訂として承認必須 |
| 4 | **大ボタン** | `button.pad-send`（★§2）・`button.mic-toggle.on`（★§3）・`.host-burger.down`（§4） | 同上（`.button-primary.wide` の肌） | 肌だけ **②**。ラベル・クラス名は frozen | :314,325,341-350 | ラベル文言も契約。肌寄せだけなら安全 |
| 5 | **セグメントトグル** | `div.mode[role=group]>button`（active=`on`+`aria-pressed`）＝★§2・:322-329。狭窓 `.host-tabs` も同系 | `SegmentedToggle.kt` + `.toggle-row/.toggle/.toggle-thumb`（動くピル） | DOM 載せ替えは **③**。色だけ ② | :322-329 | konpetolin 版は DOM が別物（ピル・is-selected）。載せ替えるなら契約 §2 書き換え+実機 |
| 6 | **モーダル（URL/QR）** | `dialog.urls`（native `<dialog>`・`showModal`・`:modal`・★§4.1）+ `::backdrop` | `Dialog.kt`（`.dialog-overlay/.dialog-card`・native でなく div オーバーレイ） | DOM 載せ替えは **③**。肌だけ **②**（地=`--kl-surface`・backdrop=`--kl-scrim-strong`） | :121-122,211-213,217-227 | **native dialog + Esc/backdrop 挙動が契約そのもの**。載せ替えると Esc 衝突検査の設計が変わる。非推奨寄り |
| 7 | **スクリム・パネルの肌** | `.host-scrim`（黒35%）・`dialog::backdrop`（黒62%）・パネル地 `--surface` | `--kl-scrim/--kl-scrim-strong/--kl-sheet`（85% fix 済み）+ `overlays.css` のパネル縁 | ② | :217-227（背景閉じは挙動検査・色無関係） | 透明度の唯一のツマミ `--kl-sheet` にプレゼンも乗せる。KP/KM と menu 透明度統一 |
| 8 | **一覧行・リスト** | `ul.rows[role=listbox]`・`li.row(.sel/.is-onair/.quiet/.is-hidden)[data-sel="true"]`・`.row-text/.row-sub/.fresh`＝§4/§7・check-dom-diff | `.layer-row/.layer-name/.layer-chip`（components.css） | 肌だけ **②**。行 DOM 載せ替えは **③** | check-dom-diff・:124-137 | `data-sel="true"` と ↑↓+Enter ピッカーが契約。行 markup の載せ替えは副作用大 |
| 9 | **バッジ・件数・接続灯** | `.badge.{kind}`（★§1）・`.n` pill・`.dot.up/.down`（★§1）・`.share-tag/.share-bad/.idle-tag/.mic-engine` | 色は `--kl-accent/--kl-danger/--kl-chip` 等に。専用クラス語彙は konpetolin に無し | 色だけ **②** | :271,292 | 形（pill/灯）はプレゼン固有。流用実体は色トークン |
| 10 | **入力欄** | `textarea#text.pad-input`（★§2）・`#nick`・`.url-text`（★§4.1 value マスク）・`.note-input`・`.host-add input` | **KM の `.field-input`**（Konpetomoide `webapp/app/styles.css:334-344`・textarea/input 兼用・TextSheet/ColorSheet/AlbumList で使用実証）→ **konpetolin `components.css` へ移管**（overlays.css 移管 P6.6 の前例）→ プレゼンは DOM 不変で肌だけ寄せる | 移管あと **②**（P9-0 当初の「④ 対応なし」は不正確。対応は konpetolin 本体でなくアプリ側に存在した） | :301,312,134-137,237-243 | 移管は konpetolin+KM（KP の `.project-name-input` は独自のまま触らない）+プレゼンの 3 repo を跨ぐ。DOM 不変の橋渡しなので契約は傷まない |
| 11 | **空状態・トースト代替** | `p.pane-empty`・`p.mic-old`・`p.onair-detail`。トーストは無く footer 1 行形式（`.host-foot/.pad-foot/.urls-err`） | 対応なし | **④** | :303,351 | 文言と 1 行形式がプレゼンの作法 |
| 12 | **QR 表示** | `img.qr(.huge)`（★§1）・`img.qr-img`（★§4.1） | 対応なし（サーバ生成 SVG） | **④** | :274,139 | 契約 frozen。触る理由なし |
| 13 | **弾幕・字幕・共有レイヤー** | `.danmaku-area/-stage/-item/-nick`・`.subtitle-band/-final/-interim`・`.share-layer>video.share-video`＋`--travel` style | 対応なし | **④** | :280-288 | 契約 §1 の核。載せ替え対象外 |
| 14 | **起動行・ローダ** | `RES/index.html` の起動行・`p.no-wasmgc`（§5・検査未配＝宿題）・`p.no-page` | base.css `.booting/.boot-error` + `Boot.kt`（色は `--kl-*`） | ②（小） | §5 は検査なし | embed の index.html 正規化と合わせる。no-wasmgc 検査追加は P9 の隙間で可 |
| 15 | **ルーティング** | path ベース `/p /d /h /m/<token>`（ホストサーバ契約） | `HashRouter.kt`（hash ベース） | **④** | サーバルーティング（check-api） | hash にするとサーバ URL 契約が壊れる。不採用 |
| 16 | **Sheet（下シート）** | プレゼンに下シート無し（モーダルのみ） | `BottomSheet.kt`+`.sheet` 語彙 | ①（ただし**新規導入**は契約表追記が先） | 新 markup＝検査台に無い | 載せ替えではなく新 UI 追加。やるなら契約 §追記＋検査追加→実機 |

### ギャップ記録（流用先が無くて見えた konpetolin の空き）

- ~~フォーム入力欄部品なし~~ → **訂正（2026-12-29・ユーザー指摘）**: KM 側に `.field-input` として
  実在（#10）。konpetolin へ**移管**すれば埋まる。KP の `.project-name-input` は独自一点もの
- `.sr-only` ユーティリティなし（base.css に無い）→ ① 相当の小物として追加候補
- dark 既定テーマなし（#1 と P10 で解消予定）

### 選別結果（2026-12-29・ユーザー決定「基本、①②を移行したい。③は reject で OK」）

- **移行対象（②・DOM 不変の橋渡し）**: #1 配色トークン / #2 フォント / #3,4,8 の**肌だけ** /
  #7 スクリム・パネル / #9 色 / #10（KM `.field-input` の konpetolin 移管 → 肌寄せ）/ #14 ローダ起動行
- **reject（③=契約を書き換える載せ替え）**: #5 セグメントトグルの DOM 置換 / #6 native dialog →
  `Dialog.kt` 置換 / #3,4,8 のクラス置換系。理由: 契約・検査台・実機の承認コストが
  「見た目の統一」という便益に見合わないとユーザー裁定
- **見送り（④）**: #11,12,13,15（現行維持）
- **#16 下シート**: 「載せ替え」の対象 DOM がプレゼンに存在しない（新規 UI の追加）。選別の
  「①」ではあるが移行ではないため**本選外の別提案**として保留
- `.sr-only` の base.css 追加は #1 パスに便乗してkonpetolin へ小追加してよい（契約外・無傷）

### 実行バッチ案（1 バッチ = 1 作業単位・ゲート: ビルド緑→checkEmbeddedDist→check-browser→実機）

- **P9-a テーマ統一パス**（#1 #2 #3肌 #4肌 #7 #8肌 #9 + `.sr-only` 小追加）: プレゼン
  `styles.css` が konpetolin `tokens.css` を読む形へ（`<link>` 素読み・バンドル禁止は embed
  正規化で対応済）。DOM 不変。プレゼン実機（ライト/ダーク切替含む）でゲート
- **P9-b 入力欄部品の移管**（#10）: `.field-input` を konpetolin `components.css` へ移管 →
  KM が自前定義を消して konpetolin 定義を読む（KM 実機）→ プレゼン入力欄に肌寄せ（プレゼン実機）。
  3 repo を跨ぐので単独バッチ
- **P9-c ローダ統一**（#14）: `index.html` 起動行を `.booting/.boot-error` に + no-wasmgc 検査追加。小
- 順番: a → b → c（a が P10 ダークテーマの土台）

### P9-a 実施記録（2026-12-30・自動ゲート緑・ユーザー実機待ち）

実装（すべて DOM 不変・契約不変）:

- konpetools `Kmp/web/build.gradle.kts`: `copyKonpetolinCss`（隣接 `../../konpetolin/css/tokens.css` を
  dist 直下へ。`sync/checkEmbeddedDist` の前に走るよう dependsOn。実体の repo 複製を避けるため
  同梱時は `index.html` の `<link>` 先頭読み）
- konpetools `index.html`: `/assets/tokens.css` を styles.css の**前**に追加（konpetolin の読む順の約束）
- konpetools `styles.css`: `html.light` 13 変数のうち 8 を `--kl-*` へ写す（bg=空色・fg/text=茶・
  accent=黄緑・surface=白・line=タン・sel/onair/fresh=accent/highlight の alpha 派生）。
  映写機可読性優先の `--question/--error/--warn` はパレット外の中深色のまま維持。
  新ツマミ `--panel`（dark=`--surface` 従来 / light=`--kl-sheet` 85%）を ☰ パネルと URLs モーダルに適用、
  backdrop と host-scrim は `--kl-scrim-strong/--kl-scrim` へ（fallback 値で単体も可）
- konpetolin `css/base.css`: `.sr-only` 共通化（§5 ギャップの ① 小物）
- **実測バグ修正（light 再検証中に見つかった既存バグ・プレゼン側）**: 司会画面は boot の
  snapshot GET が `setState` を通らず `state = base` 直代入のため `paintTheme` が走らず、
  **サーバが light でも再読込すると暗いまま**だった（React の「mount 時 theme 初期値 dark」の系譜）。
  Host.kt の boot GET と SSE `snapshot` の 2 箇所へ `paintTheme(base.theme)` を追加。
  Display 側は `setState` 経路で元から安全（実測: 修正前も上映画面は light で塗れていた）

ゲート実測: `:web:syncEmbeddedDist` 緑 → 同梱 `tokens.css` は konpetolin 実体と diff 一致・
serve 200 → `checkEmbeddedDist` 緑 → **check-browser 51/0**（修正前後とも）。CDP スクリーンショットで
light 司会/☰ パネル/上映と reload-起動 light を目視（塗れ確認）。**残=ユーザー実機**（ライト/ダーク
切替・☰ パネル・URL モーダル・入力欄の見た目）。

**dark 肌のユーザー要求（2026-12-30・実機確認中のフィードバック）**: 黒背景をやめ、①背景を灰色
`#2e3237`、②パネル `--panel` を灰の 85% 半透明（light の `--kl-sheet` と同じ透明感の約束）、
③通常文字を mascot 星黄 `--kl-highlight`、④黄緑ボタン（accent を `--kl-accent` に統一）の文字を
light と同じ茶 `--kl-text` に変更。sel/onair は黄緑の alpha 派生へ寄せた。可読性維持組
（question/error/warn・dim・弾幕 shadow）は不変。DOM・契約不変のまま check-browser 51/0 再走、
司会/☰ パネル/URL モーダルの CDP スクリーンショットで塗れ目視確認済み。

### 選び方

- ~~番号を複数指定~~ → 2026-12-29 選択済（上の「選別結果」）。**P9-0 完了**

### P9-b 実施記録（2026-12-30・自動ゲート緑・KM+プレゼン実機待ち）

- 正書を KM `.field-input`（`styles.css:334`）から **`konpetolin/css/fields.css` 新設**へ移管。
  **components.css には畳まない**——KM は `.sheet`/`.button-danger`/`.button-primary` 等が既存画面に
  多数あり、components.css 全体を後から読むと肌が変わる（実測調査で確認）。薄い 1 ファイルで
  「入力欄だけ」を配る。読む順は tokens → fields（KM index に link 追加・コピーは syncDist/syncDevDist）
- KM: 自前 `.field-input` 定義を削除（`.color-rgb` 等の個別調整は残す）。CDP 実測で
  **light=空/タン枠/茶文字/角丸 10・dark=灰/タン/星黄**（移管前とバイト一致）
- プレゼン（DOM 不変・クラスはそのまま）: 枠をタン 1px・大入力欄の角丸 10 へ。教訓を 1 つ得た——
  `.field-input` の「空色の地」は**白カードの上**の約束で、空ページ上にそのまま置くと同色になる。
  そこでプレゼンは「**地は器と 1 段違う面**」で選択（ページ上の pad/note/host-add=`--surface`、
  パネル内の url-text=`--bg` の空色＝KM のカード上実例と同じ関係）。約定として kb-css-vocabulary に登記
- ゲート: konpetolin `build` 緑（CSS のみ・**publish/lock 不要**）。プレゼン sync/check/
  **check-browser 51/0**。KM `syncDist` 緑（8080 配信中）。KM の Kotlin は無変更
  → **KM の作業ツリーはリファクタ解禁状態**（この記録以降、私は KM を触らない）

## 6. 後回しプラン: クラス名置換など「契約改訂ルート」の統一候補（③④・2026-12-29 ユーザー決定で計画作成のみ・着手しない）

解禁する場合の大原則（1 候補 = 1 バッチ。ゲートは §2-P9-1 と同じ）:

1. **契約が先**: `konpetools/doc/web-dom-contract.md` の更新 → `check-browser.ts`（と必要なら
   `check-dom-diff.ts` の構造シグネチャ）のセレクタ・検査更新 → **ユーザーが契約改訂を承認** →
   実装。実装から先に触る変更は無効
2. 載せ替え後の新 markup に対する検査が無い状態での実装禁止（§4 の「検査台に無いセレクタは
   契約表へ追記してから」の continuation）
3. 実機はプレゼン 10 項目（F-KJS §5-5）+ 載せ替えた画面の操作回帰

| C-n | 候補（§5 の行） | 載せ替え後 DOM | 契約・検査の動き | リスク評価 |
|---|---|---|---|---|
| C-1 | #3 標準ボタン `.btn` 追放 | `.button-primary/.button-ghost/.wide/.button-danger`（components.css） | 契約 §4/§4.1 の `.btn` 語彙を書き換え。検査 :114-115,141,163-171,238 のセレクタ変更。`btn mini` の「mini」相当（`.layer-chip` か新 token）を先に決める | 中。波及が Host/Urls の全ボタン。`kbd` 内包と disabled 肌の移行確認 |
| C-2 | #4 大ボタン | `.button-primary.wide` 等 | 契約 §2/§3 は**ラベル文言 frozen**（クラスだけ変更なら検査の textContent アサートは無傷。セレクタのみ :314,325,341-350） | 小〜中。C-1 とセットだと 1 バッチで軽い |
| C-3 | #5 セグメントトグル → `SegmentedToggle.kt` | `.toggle-row/.toggle/.toggle-thumb`（動くピル・`is-selected`） | 契約 §2 書き換え（`div.mode>button.on` → トグル語彙）。`role=group`/`aria-pressed` の載せ先を konpetolin 側に決める（部品側の改造含む）。ピルの動作検査を追加 | 中。konpetolin 部品側の修正が先。プレゼンの「質問/コメント」切替は SSE ラベル連動なので `sync()` 経路の確認 |
| C-4 | #6 モーダル native → `Dialog.kt` | div オーバーレイ（`.dialog-overlay/.dialog-card`） | 契約 §4.1 の `:modal`/Esc/backdrop 検査が**設計ごと**書き換え。`:modal` で無くなるため `aria-hidden`/`inert` 管理を自前で検査化 | **高・非推奨**。native dialog のアクセシビリティと Esc 体系を自分で再実装する価値があるか怪しい。残すなら「native 維持・肌だけ」で十分（P9-a で達成済み） |
| C-5 | #8 一覧行 → `.layer-row/.layer-name/.layer-chip` | components.css の行語彙 | `data-sel="true"`・`role=listbox/option`・↑↓+Enter ピッカーの搬入元が決まっていない（konpetolin にピッカー無し）。check-dom-diff の構造シグネチャ全面更新 | 大。ピッカーロジックが konpetolin に無い＝新部品開発が内包。C-1 より下位 |
| C-6 | #9 バッジ/件数/灯の統一 | konpetolin に `.kl-badge/.kl-dot` 等を**新設**してから | 新部品=新契約（§追記+検査追加） | 小。ただし形状がプレゼン固有（kind 色・blink）で統一便益は薄い |
| C-7 | #11 空状態・フッター 1 行 | konpetolin に `.kl-empty/.kl-statusline` 新設 | 同上（§2/§4 の status 行 frozen の中身だけ差し替え） | 小。便益も小 |
| C-8 | #12 QR・#13 弾幕/字幕/共有 | （konpetolin に対応概念なし） | 契約 §1 の核。検査は実動作系 | **不推奨**。統一便益ゼロ・リスク最大 |
| C-9 | #15 ルーティング → `HashRouter` | hash ルート | サーバ URL 契約（`/h/<token>`・QR・通知 URL）が壊れる。check-api のルーティング検査含む | **不採用で確定推奨**。移行メリットなし |

着手順の目安（もし解禁するなら）: **C-2 → C-1**（ボタン一掃を 1 バッチ）→ C-3 → C-6/C-7（新部品）
→ C-5。C-4/C-8/C-9 は「やらない」側の判断材料を表に残す。前提として P9-a/b/c と P10 が
先に済んでいること（トークンが統一された後にやると C-n ごとの差分が色だけでなくなる）。

## 7. 解禁実施計画（2026-12-30 ユーザー決定「やる価値がありそうなところをやりたい。C-5 は実装後に議論」）

対象 = C-1・C-2・C-3・C-6・C-7。**C-4/C-8/C-9 は不採用確定**（§6 の評価どおり）。
C-5 は本計画の実装完了後に別途議論（ピッカー新部品の要否とセット）。
ゲートは §6 大原則どおり: 契約更新 → 検査更新 → **ユーザー承認** → 実装 →
`syncEmbeddedDist`/`checkEmbeddedDist` → check-browser 全網 → 実機（プレゼン 10 項目+載せ替え画面）。

### バッチ 1（C-1+C-2 セット）: ボタン一掃 — `.btn` 語彙の追放

クラス名写像（契約 §2/§3/§4/§4.1 の書き換え対象）:

| 現（契約） | 載せ替え後 | 備考 |
|---|---|---|
| `button.btn` | `button.button-ghost` | Host tools・モーダル行ボタン・取消し ほか全 15+ 箇所 |
| `button.btn.primary` | `button.button-primary` | 黄緑地・茶文字（`--kl-on-accent`） |
| `button.btn.mini` / `btn primary mini` | `button.button-ghost.mini` / `button-primary.mini` | **`.mini` を components.css に新設**（`padding:5px 11px; font-size:13px; white-space:nowrap; border-radius:10px` — `btn mini` の系譜で名が直結。サイズはプレゼン現状肌に近い値。ユーザー要求「司会画面のボタンは前の見た目どおり小さく」で 2026-12-30 `.compact` 案から差し替え。KM の自前 `.compact` と同系譜 — KM は将来一本化できる）。**司会画面の toolbar/行内/モーダルのボタンはすべて `.mini` を付ける**（大ボタンは §2/§3 の `wide` のみ） |
| `.btn.warn` | `.button-ghost.warn`（`.warn` は**プレゼン固有修飾として凍結維持**） | warn 色は既存のPresenter 色そのまま。新色を作らない原則 |
| `.btn.clap` / `.btn.host-burger[.down]` | `.button-ghost.clap` / `.button-ghost.host-burger[.down]` | 固有名（契約 §4）は修飾として維持 |
| `button.pad-send` / `button.mic-toggle`（§2/§3 大ボタン・文言 frozen） | `button.button-primary.wide.pad-send` / `…wide.mic-toggle` | クラス**追記**・ラベル文言不変。`.wide` は既存 |

- **見た目の変化（意図的）**: 白地 1px 枠・角丸 0.45rem の React 系譜肌 → konpetolin 正書
  （枠 2px タン・角丸 14・primary 黄緑地茶文字・ghost 透過→プレゼンは地がパネルなのでそのまま）。
  ライト/ダーク両対応・新色なし
- 検査: `check-browser.ts` の `.btn` セレクタ 8 箇所（`OPEN_URLS` helper・:114-115・URL 行・
  表示ボタン・QR 拡大等）→ `.button-ghost/.button-primary` 基準へ。textContent アサートは無傷
- konpetolin: `components.css` に `.mini` 1 個の追記のみ（CSS のみ・publish 不要）
- プレゼン: `components.css` link + `copyKonpetolinCss` include 追加。`.warn/.clap/.host-burger` の
  固有肌だけプレゼン `styles.css` に残す

### バッチ 2（C-3）: Pad のコメント/質問切替 → `SegmentedToggle`

- `div.mode[role=group]>button.on` → `div.toggle-row[role=group]>.toggle-thumb+.toggle[.is-selected][aria-pressed]`
  （konpetolin-ui `SegmentedToggle.kt` を使用・N=2・ピル JS 幅計算済み）
- `role=group` は**アプリ側で row に付与**（部品改造=0.2.6 publish を挟まない。KP/KM の次回
  publish 時に部品側へ寄せるかは別論）
- **Host の `div.mode.host-tabs` は今回対象外**: ボタン内に `span.n` 件数ラベルを内包し
  `SegmentedToggle(labels: List<String>)` API が足りない。件数付きタブの形は **C-5 議論で扱う**
- 契約 §2（Pad 行 48）書き換え + 検査追加: ピルの存在・`is-selected` 切替・`aria-pressed` 整合、
  既存の「質問トグルで placeholder/送信ラベル」検査はセレクタのみ追随（SSE ラベル連動は不変）

### バッチ 3（C-6）: バッジ/灯 — 肌のみ正書化（**クラス名不変**）

- `p.badge.{kind}`・`span.badge.small.{kind}`・`span.dot.up/.down` は**契約 DOM のまま**。
  `components.css` に `.badge`（小 pill 地）と `.dot`（灯 2 色）の基本肌を新設し、プレゼンは
  自前肌を削除して kind 色・blink などの固有修飾だけ残す
- 契約は「§2/§1 の該当行に**正書参照**の注記」のみ（DOM 差分ゼロ・検査不変）。
  新色なし（up=accent/down=danger・既存マスコット色）

#### バッチ 3 実施記録（2026-12-30・実機待ち）

- `components.css` に `.badge`（large・letter-spacing・accent——プレゼンの実測肌をバイト等価で昇格）と
  `.dot`/`.dot.down`（up=`--kl-accent`・down=`--kl-danger`）を新設。KM/KP は `.badge/.dot` 自前定義なし
  （衝突調査済み・P9-b と同じ手順）
- プレゼン: 旧 `.badge` 地と `.dot` 地を削除（kind 色 `question`/`toc` pill・`.screen.sharing` 縮小・
  blink は固有修飾として残置）。契約 §1 2 行 + §4 額に正書参照の注記のみ（検査不変）
- 意図的な見た目変化は**灯の色のみ**（#5cd685/#ff6b6b → accent/danger・§7 承認済み）。
  実測: dot up=rgb(208,232,152)・badge 24px/4.32px の地は不変
- ゲート: embed 一致 → **check-browser 57/0/0** → 実機待ち

### バッチ 4（C-7）: 空状態・ステータス行 — クラス名保持の追記方式

- 原案の `.kl-empty/.kl-statusline` 新設改名は**取り下げ**、`components.css` に `.empty`（淡 1 行）と
  `.statusline`（status 行の淡字）を新設し、既存クラスに**追記**（`p.pane-empty.empty`、
  `p.pad-foot.statusline`、`p.host-foot.statusline`、`footer.status.statusline`）
- 契約は追記の記載のみ（既存セレクタ検査はすべて無傷）。便益は「将来 KP/KM が同じ正書を読める」こと

### バッチ 1 実施記録（2026-12-30・実機待ち）

- 見た目の検討経緯（ユーザー承認プロセス）: スクショ比較を `konpetolin/preview/batch1/` にて実施。
  ①`btn` 正書化で toolbar 大きすぎる → **`.mini` 策定**（全司会ボタン付与）②ghost を半透明案も
  試す → 最終判断 **白地維持**（KM 前例どおり。プレゼン `styles.css` に `.button-ghost{background:var(--surface)}`）
- 契約: `web-dom-contract.md` 冒頭に例外 1 件の注記 + §4 ボタン語彙注記 + §2/§3 の大ボタンクラス。
  check-browser の `.btn` セレクタ 8 箇所を `button`/コンテナ基準へ（不文律 1 のラベル検索は不変）
- 実装: konpetolin `components.css` に `.mini` 追記。プレゼン link/include + Host.kt 全ボタン +
  Urls.kt 6 箇所 + Pad/Mic 大ボタン併記 + `styles.css` 旧 `.btn` 系廃止/`.warn`/`.clap` リネーム/
  `button{cursor:pointer}` 追加（正書 base 側に無いのでプレゼン側）+ 大ボタン 2 個は寸法皿化
- 教訓: **`__konpeFail` 型の「DOM 空」ガードと同じ罠が `mic-toggle.on` に無し**（`.mic-toggle.on` は
  2 クラス指定で正書より常に強い。白地維持は `.on` にも効く）
- 検査台の穴: `check-dom-diff.ts` の React ベースライン（`baseline-dom/`）はクラス名が変わるため
  **ボタン語彙分は構造的に古くなる**（手動調査ツールでゲートではない。再台帳するなら新 markup で
  取り直し）。`doc/plan-p9` §7 記録としてここに明記
- ゲート: `syncEmbeddedDist`→`checkEmbeddedDist` 緑（7 files）→ **check-browser 55/0/0** → 実機待ち

### バッチ 1 ✅（2026-12-30 ユーザー実機 OK）— 実機 FB  Follow-up 5 件

実機で出た見た目の指摘を同じゲート（embed 一致+check-browser 55/0/0）で順に解消した:

1. **大ボタンの 2px タン枠**が `.pad-foot` の区切り線と重なり「太くはみ出す線」→ 枠を従来の皿に
   戻す（`pad-send`=0・`mic-toggle`=細枠 1px）。教訓「**大ボタン（wide）に 2px タン枠は重ねない**」（konpetools `5df57a8`）
2. `.pad-foot` の区切り線を**廃止**（ユーザー決定「要らなくない」。余白は残し文字だけ下に）（`dfd79d3`）
3. **参加画面の上下マージン**問題: 犯人は `.pad` の **safe-area-inset-top 漏れ**（ホーム画面 PWA で
   カードがノッチに直撃。下は有ったので上が漏れ・KM K3-1 教訓の再発）（`3ce18a3`）。
   ※取り違えて司会余白を変えた変更は revert（`2f35b78`）
4. **flex 殺し latent bug**: P2 React 移植時の `form.style.display="block"`（インラインスタイル）が
   `.pad-form` の flex+gap を永遠に殺していた（実測 名前欄→送る 0px）。`hidden` 属性へ（`cf9930e`）
   → 知見を konpetolin `doc/kb-wasm-bridge.md` **§B-17** に移管
5. 列余白の着地: flex 復活後の 0.85rem は目視「無い」に等しく、拡大→広げすぎ→**konpetolin 規定の
   12px に決定**（送る前だけ 16px・誤タップ緩衝）（`74fc561`→`4accc35`）

### バッチ 2 実施記録（C-3 パッド トグル→SegmentedToggle・2026-12-30・実機待ち）

- 契約→検査→実装の順。契約 §2 のトグル行を書換え（`div.mode.toggle-row[role=group]`+
  `div.toggle-thumb`+`button.toggle`×2・選択=`is-selected`+`aria-pressed`・`type="button"` 明記）。
  check-browser に `is-selected` 検査 2 件追加（55→**57**）。既存 `.mode button` クリック検査は無変更で通る
- **部品修正（正書側）**: `SegmentedToggle` のボタンに `type="button"` — 既定 submit だと
  pad-form 内でトグル押下が送信になる（潜伏地雷）。**配給はユーザー決定の新方式**: バージョンを上げず
  0.2.5 のまま `publishToMavenLocal` 上書き → 読む側は `--refresh-dependencies`（AGENTS.md 更新済み）
- konpetools: toml 0.2.4→0.2.5（一度だけの実勢への整列）+ `konpetolin-ui` 依存追加。
  Pad.kt は「器を先に作って構築は render 宣言の後」（local fun は宣言前参照不可）。
  旧 `.mode` 肌は styles.css から離脱
- **道連れ地雷**: 司会の件数タブ（C-5 議論待ち）が同じ `.mode` 肌を使っていた →
  `.host-tabs` へリネームして見た目そのまま維持（media 内の display 後勝ち順序も不変）
- **幾何の落とし穴**: 親が shrink-to-fit だと `.toggle{flex:1}` の伸縮余地ゼロでセグメントが
  コンテンツ幅（コメント 88/質問 56px）になり、thumb の半分位置が「質問」区切りに届かない。
  同 row の `.pad-nick` と同じ `.mode{flex:1}` で残り幅を埋めて等分（155/155px）、
  thumb とセグメント境界が一致（実測 [217,372]）
- **検査の罠**: CDP の対象タブが hidden だと Chrome は transition を進めず、スクショが永遠に
  移動前の位置（computed も始点値）。`transition:none` で最終位置を撮る（kb-wasm-bridge §B-18）
- ゲート: `syncEmbeddedDist`→`checkEmbeddedDist` 緑 → **check-browser 57/0/0** → 実機待ち

### ゲート（全バッチ共通）

`:web:syncEmbeddedDist` → `:web:checkEmbeddedDist` → check-browser（55+α 件緑）→
プレゼン実機（F-KJS §5-5 の 10 項目 + 載せ替えた画面の操作回帰）。konpetolin は CSS 追記のみ・
`build` 緑（publish/lock 不要）。プレゼン `Kmp` の spotless 緑。
