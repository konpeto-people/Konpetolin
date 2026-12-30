# plan-p6.9 — 座標変換系の共通化（`app.konpetolin.geom`）

発端（2026-12-29 ユーザー指示）: 「ピンチに限らず、座標変換系で共通化できる処理がないか調べてね」。
調査（explore 実測）に対する射程のユーザー決定: **実重複 3 本のみ**（片側汎用組は
「相手が出た日」候補として §4 に記録し、今は越さない＝YAGNI）。ピンチ数学は P6.8 で確定済み・対象外。

## 1. 実重複（寄せるもの）

1. **画面 px ⇄ モデル座標の一次写像**（B-1）
   - KM `webapp/editor/HitBox.kt`（`surfaceRect`/`pagePointAt`/`SurfaceRect.containsClient`）+
     `PageGestures.kt` の `/ width` 正規化群
   - KP `webDom/.../App.kt`（`toCanvas`/`toCanvasDouble`/`toOverlay`。`k = scale·fit` が **7 箇所直書き**）
   - 式は `(client − origin)/k` と逆方向 1 本。単位規約（ページ正規化 vs キャンバス px）だけ違う
2. **「長辺上限 + 面積上限 sqrt・拡大しない・下限 1px」の縮小解像度決定**（B-5）
   - KM `shared/domain/Photo.kt photoVariantSize` + `shared/domain/Print.kt printCanvasSize`（KM 内に 2 実装）
   - KP `ImageImportPolicy.kt calculateImportTargetSize`
   - 丸めだけ `roundToInt`（KM）/ `toInt`（KP）の規約差 → **土台は丸めない**（比と寸法の実数を出し、
     丸めは呼び出し側の conventions のまま）
3. **α 不透明画素の外接 bbox スキャン**（B-6）
   - KM `shared/domain/ContentBox.kt alphaBounds`（`alphaAt` ラムダで DOM を隠蔽・正規化出力）
   - KP `webDom Raster.kt contentBounds`（px 出力）
   - ループ・min/max 蓄積は同一。出力単位（正規化 vs px）だけ違う → 土台は **px 整数矩形**、
     正規化は呼び出し側の 1 割り算

## 2. 判断

- **D-P6.9a 送り先は `:konpetolin-dom` commonMain の `app.konpetolin.geom`**。純 Kotlin・jvmTest 緑（D-12）。
  `gesture`（ジェスチャの式）とは住人を分ける（写像・解像度・ラスタ走査は「座標と図形の一般」）。
- **D-P6.9b 単位を持たせない**（D-P6.8b の継承）: `AffineMap` は origin/scale を呼ぶ側が渡す
  （KM=rect.left と width、KP=rect+`scale·fit`）。`alphaBounds` は px 矩形を出し、正規化は呼び出し側。
- **D-P6.9c 丸め・境界の規約は注入せず「土台は丸めない」**。`constrainSize` は実数寸法を返し、
  `roundToInt`/`toInt`/下限 1px の適用は呼び出し側の既存挙動のまま（挙動 1 バイト変えない）。
- **D-P6.9d 寄せないもの**（調査 D 欄・理由つき）: mm⇄px・印刷 DPI（KP に概念自体が無い）、
  色のバイト順（KM=ARGB Long / KP=ABGR Int・共用は事故の元）、EXIF（両側「ブラウザ委譲」が正）、
  縮小の実行系（drawImage vs 自前双線形・制約式だけ共有）、tap 閾値等の感度定数。
- **D-P6.9e KP の coalesced 取りこぼし**（`App.kt` pointermove が `coalescedClientPoints` を拾わず
  中間刻みを落とす疑い）は**式でなく入力の質**なので本計画のスコープ外。KP 寄せの日に一起に点検する
  （§5-③ に紐づけ）。
- **D-P6.9f 段階**（P6.8 と同じ型）: ①土台 package 追加 + jvmTest 緑（**アプリ無変更**）
  → KM 実機ピンチ確認（7367c88dc088・保留中）と P6.8 段階③ KP を経由して
  → ④アプリ寄せ（下表）→ ⑤両実機。バージョンはアプリが消化する日に 0.2.3 へ。

## 3. API（土台に出すもの）

```kotlin
// app.konpetolin.geom
data class AffineMap(originX, originY, scaleX, scaleY) { // screen ⇄ model の一次写像（軸別尺度＝KM の
                                                          // 幅/高さ異方正規化を素で表現）
    fun toModel(clientX, clientY): Pair<Double, Double>  // (client − origin)/scale（scale<=0 は 1.0 扱い）
    fun toClient(modelX, modelY): Pair<Double, Double>   // model·scale + origin
}
data class Size(width: Double, height: Double)
fun constrainSize(width, height, maxEdge = +Inf, maxAreaPx = +Inf): Size
    // ratio = min(長辺比, √(面積上限/面積), 1.0)。拡大しない・丸めなし・非正入力はそのまま
data class IntRect(left, top, right, bottom)            // right/bottom は排他。width/height 便利値
fun alphaBounds(width, height, alphaAt: (x, y) -> Boolean): IntRect?  // 不透明 1 つでも無ければ null
```

## 4. 「相手が出た日」候補（越さない・記録だけ）

変形後矩形→外接 AABB（KP `snippetDestBounds`）・even-odd 多角形判定（KP）・縁深度→自動スクロール
速度（KM `Reorder.autoScrollVelocity`）・ゴム端 ×0.25（KM `Swipe`）・メニュー画面内 clamp（下限>上限で
下限勝利・KM `MenuPosition`）・offscreen canvas 生成の接着・CSS transform 合成順 builder。
— 2 番目の使い手が現れた日に §3 と同じ流儀で越す。

## 5. 移行（④・アプリを触る日）

| 呼び出し側 | 現在の自前式 → | 呼ぶもの |
|---|---|---|
| KM `HitBox.pagePointAt`/`SurfaceRect` | 減算・除算 | `AffineMap(rect.left, rect.top, rect.width)` |
| KM `PageGestures` 正規化群 | `/ width` 群 | 同上（面単位で 1 本） |
| KM `photoVariantSize`/`printCanvasSize` | 長辺比・面積 sqrt | `constrainSize` + 従来どおり丸め |
| KM `ContentBox.alphaBounds` | ループ | 土台 `alphaBounds` + 正規化変換 |
| KP `toCanvas`/`toOverlay`（k 直書き 7 箇所） | `(client−left)/k` | `AffineMap`（`k=scale·fit` を 1 箇所で作る） |
| KP `calculateImportTargetSize` | 長辺+面積 | `constrainSize` + 従来どおり丸め |
| KP `Raster.contentBounds` | ループ | 土台 `alphaBounds` |

回帰の定義: **既存テスト無変更で緑**（KM `PinchTest`/`TransformTest`/`ContentBox` 系・KP
`SelectionTest`/`ImageImportPolicy` 系）+ 両アプリ実機（編集ピンチ・画像取込み・書き出し・ぬりつぶし判定）。

## 5.1 実施記録（2026-12-29・④両アプリ寄せ済）

- **KP（`3bc1220`・0.2.3）**: 計画どおり `AffineMap`（canvasMap で k 直書きの点変換を一本化）・
  `constrainSize`・`alphaBounds` に delegate。`Selection.pivotSelectionAfterPinch`/`snippetContains`
  も `gesture` へ（P6.8③と同一 commit）。テスト 124 本無変更緑。
- **KM（`ca2d829`）**: `ContentBox.alphaBounds`/`photoVariantSize`/`printCanvasSize` を delegate
  （テスト 262 本無変更緑）。**B-1 の AffineMap 化は実施せず**: KM 側は `SurfaceRect` 経由で既に
  1 行/箇所で、`AffineMap` に換えると Pair 分解のノイズが増えるだけ（実差ゼロ）。
  重複解消の的は KP のインライン直書き 7 箇所で、そこは解消済。**D-P6.9g として判断記録**。
- 既知の微差（実装上・許容と判断）: `snippetContains` の境界が閉区間に（旧 right/top 排他・連続
  実数で実質ゼロ）、`printCanvasSize` の丸め前の FP 項順序（1ulp 級・PrintTest 実測緑で確認）。

## 5.2 実機指摘と実ピクセル判定（2026-12-29・0.2.4）

初実機で「**bbox 矩形判定が穴を拾う**」2 件（ユーザー指摘）: KM=透過写真の穴をタップして反応 /
KP=lasso の曲線外が bbox 内というだけで選択操作に通る。delegate の回帰ではなく（parale 一致は
jvmTest で確認済）、**矩形判定そのものが持つ穴**が原因。対策として土台に
`gesture.rotatedPointToLocal`（逆相似の局所座標・境界判定は持たない）を追加し、両アプリが
「矩形命中の**追加の除外**」として実ピクセルを見る形にした（入る点は増やさない）:
- KM `8e2b8dd`: 計測時に α マスクを保持 → `contentMaskContains`（shared 純・テスト 3 件）。
  半透明のにじみ=絵の一部（α>0・E-1）は不変。未計測写真は箱そのまま（フォールバック不変）
- KP `4b04fd2`: `Snippet.shaped`（membership に穴=lasso）だけ実像素判定。**矩形選択は外接矩形
  判定のまま**（「透過内包も掴める」要求の据え置き）

## 6. リスク

- 丸め・下限の**既存挙動を丸め非注入で守れるか**（§2 D-P6.9c の検証を④の最初にやる。壊れるなら
  `round` 注入に切り替えても「アプリ側 1 行」に収める）。
- `IntRect` の排他/包含規約を KM `Rect`・KP `DirtyRect` と突き合わせる（±1 px の実バグになりやすい）。
