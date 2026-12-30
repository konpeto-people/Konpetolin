# plan: P9-c ローダ統一 + P9-d KM components.css 載せ替え（2026-12-30）

P9 の後続 2 バッチ。ユーザー指示「1（components.css 衝突解消載せ替え）と 2（ローダ統一）をここで対応したのち、別でリファクタリングをする」。**KP は触らない**（ユーザーのリファクタ領域）。KM は 0.2.5 追随済みで publish 不要（**CSS/HTML/gradle の include のみ**・Kotlin 無変更）。

## 1. P9-c ローダ統一（konpetolin `base.css` の `.booting`/`.boot-error` を正書に）

### 事実（調査実測 2026-12-30）

- konpetolin `base.css` に `.booting`（起動中の 1 行）と `.boot-error`（失敗行）が既に正書として存在する
- KM `index.html` の起動行は **inline style 直書き**（`color:#9aa4ae; font:14px system-ui`）→ 正書ではない
- プレゼン `index.html`: `#root` が空（無防備な白/地画面）。契約 §5 の `p.no-wasmgc` フォールバックは**クラスは凍結だがスタイル未定義**（`styles.css` に `.no-wasmgc` ルール無し＝無地描画）
- プレゼン `styles.css` は既に `* { box-sizing:border-box }` と body reset を持つ → `base.css` を**前に**読んでも cascade 上無害（実測確認済み）

### 実装

| repo | 変更 |
|---|---|
| KM | `index.html`: `base.css` link 追加（読む順 `tokens → base → fields → styles → probe → overlays → touch`）+ 起動行を `<p class="booting">読み込み中…</p>` へ。`build.gradle.kts` の `syncDist`/`syncDevDist` include に `base.css` |
| プレゼン | `copyKonpetolinCss` include に `base.css` 追加。`index.html`: `/assets/base.css` link（tokens の後・styles の前）+ `#root` 内に `<p class="booting">読み込み中…</p>`（wasm mount で消える・KM と同じ口）+ `p.no-wasmgc` を `class="no-wasmgc boot-error"` に（**契約クラスと文言は凍結のまま**・正書の danger 色を足すだけ）|
| konpetolin | コード変更不要（`base.css` 既存）。docs のみ |
| check-browser | 契約 §5 の未配検査を追加（★）: 配信 index.html ソースに対して ①`<script nomodule>` が存在する ②`__konpeFail` と 10 秒旗が配線されている ③`p.no-wasmgc` の文言「このブラウザでは開けません（Chrome 119+ / Safari iOS 26+」が存在する ④`.booting` 起動行が存在する |

## 2. P9-d KM components.css 載せ替え

### 衝突調査（全文照合 2026-12-30）

components.css のクラスで KM `styles.css` と同名: `button-primary` `button-ghost` `button-danger` `sheet` `sheet-title` `sheet-actions` `layer-row`。うち `base.css` 側 `sr-only` も KM 自前定義あり（`clip-path` 版・効果同一）。

### 判定表（採用 = 正書へ乗る / 残置 = KM 定義維持）

| クラス | 判定 | 理由 |
|---|---|---|
| `.button-primary` | **採用**（肌削除・`padding:8px 16px` だけ残す） | 枠 `--kl-border-button`=タン=KM の `--surface-hi` と**同値**（tokens 実測）。地/文字/角丸/太字も同値。padding のみ KM コンパクト |
| `.button-ghost` | **部分採用**（`background:--surface` 白地・padding・weight700・inline-block・text-decoration 残置） | 白地は 2026-12-29 ユーザー要求（空色上で透明だとぼやける）。枠/角丸/文字色は正書と同値→削除 |
| `.button-danger` | **残置**（アウトライン版） | KM の danger は「白地赤枠赤字」+ `.button-danger.primary` が塗り潰し。正書（赤地白字）とは**意図した 2 段構え**。正書の `:active{filter:brightness(.9)}` は押し込みフィードバックとして受け入れる |
| `.sheet-actions > button` | **逆上書き追加** `flex:none` | 正書は子 `flex:1` で引き伸ばすが、KM は自然幅+space-between の実測済みレイアウト。放置だと**操作行のボタンが全幅に伸びて見た目が壊れる**（調査で発見） |
| `.sheet` `.sheet-title` `.sheet-actions` | **残置** | KM のシートはキーボード inset/shift・sticky 操作行・パネル不透明（半透明にすると sticky 行の地と重なって筋になる）— すべて KM 実測バグ修正の構造。パネルの `--kl-sheet` 半透明化は構造ごと吸収できる日が来たら |
| `.layer-row` | **残置** | KM のはドラッグ行（横線）。正書（KP の縦リスト行）とは別物だが同名。KM 側が display/padding/border/地/角丸を全部打ち消すので正書 base は実質不活性（CDP で回帰確認） |
| `.sr-only` | **採用**（KM 定義削除） | base.css の正書と効果同一（clip 系譜の違いのみ） |

### 実装

1. KM `index.html`: `components.css` link 追加（`fields.css` の後・`styles.css` の前 — アプリ固有が最後に勝つ約束の位置）
2. `syncDist`/`syncDevDist` include に `components.css`
3. KM `styles.css`: 上表どおりの削除/残置/逆上書き（**見た目のバイト一致がゲート**。押下 `:active` 系のみ新規・意図した統一）

## 3. ゲート（各バッチ）

- KM: `:webapp:syncDist` 緑 → CDP（8080）で**変更前後の computed style 一致**（primary/ghost/danger ボタン・sheet・layer 系・light/dark）→ ユーザー実機
- プレゼン: `:web:syncEmbeddedDist` → `checkEmbeddedDist` → `check-browser`（51+4 件緑）→ 8791 実機
- konpetolin: `build` 緑（docs のみなら実質 no-op）・progress-flow（この plan → 実施記録 → PROGRESS）

## 4. 実施記録（2026-12-30・**完了 ✅** ユーザー実機 OK・KM+プレゼン）

- **P9-c**:
  - KM `720ebfb`: base.css link・`<p class="booting">` 化（inline style 廃止）
  - プレゼン `27fbd60`: base.css 同梱・`.booting` 起動行・`no-wasmgc boot-error` 併記。
    **実装中に見つけた罠 2 つ**: ①`__konpeFail` が「#root 空」ガードだったため booting 行を
    常備すると**一度も発火しない**（→ booting 行のみなら差し替えに修正）②`noPage` だけが
    append 型で 4 mount の `clearChildren()` を通らない（→ 404 画面に「読み込み中…」が
    居座る。clearChildren 先行に修正）。check-browser に契約 §5 ソースレベル検査 4 件追加
- **P9-d**: KM `720ebfb`。判定表どおり。実装で初めて効が見えた地雷は **`.sheet-actions >
  button{flex:1}`**（正書の子引き伸ばしが KM の自然幅レイアウトを全幅に壊す）→ `flex:none`
  逆上書きで防御
- **検証**:
  - KM: CDP で変更**前後の computed style を保存して突合 → diff 0 件**（light/dark・
    primary/ghost/danger/fab/sheet/title/actions/booting）。初回測定で `flexGrow 0→1` が出たが
    **犯人は SW キャッシュ**（curl のネットワーク層は新 CSS・cache disabled で 0 件に消着）
  - プレゼン: `syncEmbeddedDist` → `checkEmbeddedDist` 緑 → **check-browser 55/0/0**（51+4）
  - KM `spotlessCheck` 緑。両アプリ Kotlin 変更是 noPage/ガード修正のみ・publish/lock 不要
- **新規の見た目差（意図した統一）**: ①`button:disabled` に `filter:saturate(.5)`（base 正書）
  ②`button-danger` 押し込みで `brightness(.9)`（components 正書）③起動行の文字が
  `--kl-text-dim`（テーマ追随・旧 inline `#9aa4ae` から近似）
