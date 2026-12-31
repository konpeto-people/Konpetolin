package app.konpetolin.geom

/*
 * 座標写像・解像度制約・ラスタ走査の**共通地**（純 Kotlin・P6.9・教訓: `doc/kb-geom-gesture.md`）。
 *
 * 出自: Konpetomoide `webapp/editor/HitBox.kt`（screen→ページ正規化）・`shared/domain/Photo.kt`/
 * `Print.kt`（縮小解像度）・`shared/domain/ContentBox.kt`（α bbox）と、
 * Konpainter `App.kt`（`toCanvas`/`toOverlay`・`k = scale·fit` 7 箇所直書き）・
 * `ImageImportPolicy.kt`・`Raster.contentBounds`。単位が違うだけで同じ式だったものだけを寄せる。
 *
 * **単位を持たせない**（D-P6.9b・gesture と同じ流儀）: origin/scale は呼ぶ側が渡す
 * （KM=要素 rect とページ幅、KP=rect と `scale·fit`）。**丸めない**（D-P6.9c）: 丸め規約
 * （`roundToInt` vs `toInt`）はアプリ側の既存挙動のまま呼び出し側が持つ。
 */

/**
 * screen 座標 ⇄ モデル座標の対称一次写像。`(client − origin)/scale` とその逆。
 *
 * 使い方は 2 型とも「要素の `getBoundingClientRect` を測って作る」のが定石:
 * - KM 型（ページ正規化）: `AffineMap(rect.left, rect.top, rect.width, rect.height)` → 0..1 のページ比率。
 *   **x を幅・y を高さで割る異方**（KM `pagePointAt` の実式）なので尺度は軸別に持つ
 * - KP 型（キャンバス px）: `AffineMap(rect.left, rect.top, k, k)`（`k = view.scale * view.fit`）→ 像素座標
 *
 * @param originX モデル (0,0) が画面で x いくつの位置か
 * @param originY 同 y
 * @param scaleX モデル x1 が画面何 px か。**<=0 のときは割らない**（1.0 扱い・黙って無限大にしない）
 * @param scaleY 同 y
 */
data class AffineMap(
    val originX: Double,
    val originY: Double,
    val scaleX: Double,
    val scaleY: Double,
) {
    /** 画面点 → モデル座標。 */
    fun toModel(
        clientX: Double,
        clientY: Double,
    ): Pair<Double, Double> =
        Pair((clientX - originX) / kx, (clientY - originY) / ky)

    /** モデル座標 → 画面点（[toModel] の逆）。 */
    fun toClient(
        modelX: Double,
        modelY: Double,
    ): Pair<Double, Double> =
        Pair(originX + modelX * kx, originY + modelY * ky)

    private val kx: Double
        get() = if (scaleX > 0.0) scaleX else 1.0

    private val ky: Double
        get() = if (scaleY > 0.0) scaleY else 1.0
}

/** 寸法（実数・単位なし）。丸めは呼び出し側の規約。 */
data class Size(
    val width: Double,
    val height: Double,
)

/**
 * 「長辺上限 + 面積上限」で**拡大しない方向だけ**縮小した寸法を出す（KM `photoVariantSize`/
 * `printCanvasSize` と KP `calculateImportTargetSize` が別実装していた同一の制約）。
 *
 * `ratio = min(長辺上限/長辺, √(面積上限/面積), 1.0)`。上限は既定で無限大（片方だけの制約も書ける）。
 * **丸めも 1px 下限もここでやらない**（D-P6.9c）— 呼び出し側の既存丸め規約をそのまま被せる。
 *
 * @param width 元寸法（非正ならそのまま返す＝制約のしようがない）
 * @param height 元寸法
 * @param maxEdge 長辺の上限
 * @param maxAreaPx 面積の上限（ピクセル数）
 */
fun constrainSize(
    width: Double,
    height: Double,
    maxEdge: Double = Double.POSITIVE_INFINITY,
    maxAreaPx: Double = Double.POSITIVE_INFINITY,
): Size {
    if (width <= 0.0 || height <= 0.0) return Size(width, height)
    var ratio = 1.0
    val edge = if (width > height) width else height
    if (edge > maxEdge) ratio = minOf(ratio, maxEdge / edge)
    val area = width * height
    if (area > maxAreaPx) ratio = minOf(ratio, kotlin.math.sqrt(maxAreaPx / area))
    return Size(width * ratio, height * ratio)
}

/**
 * 整数px 矩形。`right`/`bottom` は**排他**（幅 = right − left が素で成立する形）。
 * 既存の KM `Rect`（正規化）・KP `DirtyRect`（px）の突き合わせはアプリ側でやる（±1px 事故に注意・教訓: `doc/kb-geom-gesture.md` §4）。
 */
data class IntRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int
        get() = right - left

    val height: Int
        get() = bottom - top
}

/**
 * α の通る画素（`alphaAt` が true）の外接矩形を px で返す。1 つも無ければ `null`。
 *
 * 行を上/下から、列を左/右から寄る 4 ポイント探索 + 内部 1 周。`alphaAt` に DOM を隠蔽できるので
 * 呼び出し側は ImageData でもラスタでも好きな裏口を渡す（KM `ContentBox` の流儀そのまま）。
 * 出力は px 矩形。正規化が欲しい側が 1 割り算する（D-P6.9b）。
 *
 * @param width 画素幅 @param height 画素高
 * @param alphaAt (x, y) が不透明か。範囲外呼び出しはしない
 */
fun alphaBounds(
    width: Int,
    height: Int,
    alphaAt: (
        x: Int,
        y: Int,
    ) -> Boolean,
): IntRect? {
    if (width <= 0 || height <= 0) return null
    var top = -1
    for (y in 0 until height) {
        if ((0 until width).any { alphaAt(it, y) }) {
            top = y
            break
        }
    }
    if (top < 0) return null
    var bottom = top
    for (y in height - 1 downTo top) {
        if ((0 until width).any { alphaAt(it, y) }) {
            bottom = y
            break
        }
    }
    var left = width
    var right = -1
    for (x in 0 until width) {
        if ((top..bottom).any { alphaAt(x, it) }) {
            left = x
            break
        }
    }
    for (x in width - 1 downTo left) {
        if ((top..bottom).any { alphaAt(x, it) }) {
            right = x
            break
        }
    }
    return IntRect(left, top, right + 1, bottom + 1)
}
