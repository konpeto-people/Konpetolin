# kb-geom-gesture — 座標写像・ジェスチャ数学の共通化判断（`app.konpetolin.geom` / `.gesture`）

出典タスク: P6.8 / P6.9（2026-12-29）。進捗は `doc/PROGRESS.md`。
旧 `doc/plan-p6.8-gesture-commonize.md` / `doc/plan-p6.9-coord-commonize.md` は知見移管済み（git 履歴に保存）。
API の正はソース本体（`konpetolin-dom/src/commonMain/.../gesture/Pinch.kt`・`geom/AffineMap.kt`）と jvmTest。

## 1. 設計判断（gesture・geom 共通の流儀）

- **単位を持たせない**（D-P6.8b/D-P6.9b）: 同じ空間で入れれば同じ空間で出る。
  KM のページ正規化・高さ幅比、KP の `scale·fit` などはアプリ側のドメイン知識として呼び出し側に残す
- **丸めない・境界規約を注入しない**（D-P6.9c）: `constrainSize` は実数寸法を返す。
  `roundToInt`（KM）/ `toInt`（KP）/ 下限 1px は呼び出し側の既存挙動のまま（挙動 1 バイト変えない）
- **ガード方針は注入、式は共有**（D-P6.8c）: `pinchFrame` は生差分のみ。異常フレームを
  `null` で捨てる（KM）かクランプで潰す（KP）かは呼び出し側の設定
- **状態モデルは寄せない**（D-P6.8d）: KM `Transform`（永続・@Serializable）と KP
  `ViewState`/`SelPreviewTransform`（揮発）は正当に別物。共有するのは式とヒット判定だけ。
  ポインタ分流の状態機械（KM `PageGestures.kt` ~440 行 ↔ KP ~660 行）はコールバック設計が
  違いすぎて未設計 → **`installPinchTracker` 候補として P7 送り（未着手）**
- **`kotlin.math.hypot` は commonMain で使えない**（wasm-dom 教訓 K1-2）→ 距離は手書き
  `√(dx²+dy²)`。KP の `Math.hypot` と 1ulp 級でズレうるが 1 フレーム量では実用上無視（実測で確認した）
- **式の微差は既存テストを両方走らせてから寄せる**（D-P6.8f の教訓）: KM の if 正規化と
  KP の mod 正規化は `-180.0` の境界で符号が違いうる。不一致は土台に現行挙動を合わせ、
  アプリ側は無変更（回帰の定義=**既存テスト無変更で緑**＋両アプリ実機）

## 2. 寄せなかったもの（理由つき・D-P6.9d）

- mm⇄px・印刷 DPI（KP に概念自体が無い）
- 色のバイト順（**KM=ARGB Long / KP=ABGR Int。共用は事故の元**）
- EXIF（両側「ブラウザ委譲」が正）
- 縮小の実行系（KM drawImage ↔ KP 自前双線形。共有するのは制約式だけ）
- tap 閾値等の感度定数、KM `Swipe.kt`（めくり・重複相手が無い・D-P6.8e）

## 3. 「相手が出た日」候補（2 番目の使い手が現れた日に §1 と同じ流儀で越す）

変形後矩形→外接 AABB（KP `snippetDestBounds`）・even-odd 多角形判定（KP）・
縁深度→自動スクロール速度（KM `Reorder.autoScrollVelocity`）・ゴム端 ×0.25（KM `Swipe`）・
メニュー画面内 clamp（下限>上限で下限勝利・KM `MenuPosition`）・offscreen canvas 生成の接着・
CSS transform 合成順 builder。

## 4. 実施記録の微差・取り消し（実装上の許容判断）

- **D-P6.9g**: KM の `AffineMap` 化は**実施せず**。`SurfaceRect` 経由で既に 1 行/箇所で、
  換えると Pair 分解のノイズが増えるだけ（実差ゼロ）。重複解消の的は KP の
  `k = scale·fit` インライン直書き 7 箇所で、そこは解消済
- `snippetContains` の境界が**閉区間**に（旧 right/top 排他 → 連続実数で実質ゼロ差）
- `printCanvasSize` の丸め前 FP 項順序（1ulp 級・PrintTest 実測緑で確認）
- **KP の coalesced 取りこぼし疑い**（D-P6.9e・未解決）: KP `App.kt` pointermove が
  `coalescedClientPoints` を拾わず中間刻みを落とす疑い。式でなく入力の質なので土台の射程外。
  KP 触診の際に一起点検する

## 5. 実機指摘: 矩形判定は穴を拾う（2026-12-29・0.2.4）

delegate の回帰ではなく**矩形判定そのものが持つ穴**（ユーザー実機指摘 2 件:
KM=透過写真の穴をタップして反応 / KP=lasso 曲線外が bbox 内というだけで通る）。
対策: 土台に `rotatedPointToLocal`（逆相似の局所座標・境界判定は持たない）を追加し、
両アプリが「矩形命中の**追加の除外**」として実ピクセルを見る形にした（**入る点は増やさない**）:

- KM `8e2b8dd`: 計測時に α マスク保持 → `contentMaskContains`（shared 純・テスト 3 件）。
  半透明のにじみ=絵の一部（α>0・E-1）は不変。未計測写真は箱そのまま（フォールバック不変）
- KP `4b04fd2`: `Snippet.shaped`（membership に穴=lasso）だけ実像素判定。
  **矩形選択は外接矩形判定のまま**（「透過内包も掴める」要求の据え置き）
