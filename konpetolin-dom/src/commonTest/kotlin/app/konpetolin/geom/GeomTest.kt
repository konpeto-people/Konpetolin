package app.konpetolin.geom

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/*
 * 座標写像・解像度制約・α bbox のテスト（jvmTest で緑・判断 D-12 の口）。
 * 期待値は移植元の実測挙動（KM `HitBox`/`photoVariantSize`/`printCanvasSize`/`ContentBox`、
 * KP `toCanvas`/`calculateImportTargetSize`/`Raster.contentBounds`）の不変条件。
 */

private const val EPS = 1e-9

class GeomTest {
    @Test
    fun affineMapNormalizesLikeKmHitBox() {
        // KM 型: rect=(100,20,width 400,height 500) でページ正規化 0..1（x は幅・y は高さの異方）
        val m = AffineMap(100.0, 20.0, 400.0, 500.0)
        val (nx, ny) = m.toModel(300.0, 270.0)
        assertEquals(0.5, nx, EPS)
        assertEquals(0.5, ny, EPS)
    }

    @Test
    fun affineMapRoundTripsLikeKpToCanvas() {
        // KP 型: k = scale·fit のキャンバス px 写像（両軸同尺度）。往復で同一
        val m = AffineMap(64.0, 32.0, 1.5 * 0.8, 1.5 * 0.8)
        val (cx, cy) = m.toModel(124.0, 92.0)
        val (bx, by) = m.toClient(cx, cy)
        assertEquals(124.0, bx, EPS)
        assertEquals(92.0, by, EPS)
        // 逆方向は toOverlay の形: model 0 → origin
        val (ox, oy) = m.toClient(0.0, 0.0)
        assertEquals(64.0, ox, EPS)
        assertEquals(32.0, oy, EPS)
    }

    @Test
    fun affineMapGuardsNonPositiveScale() {
        // 割って無限大にせず、黙って 1.0 として通す（origin 引き算は効く）
        val (x, y) = AffineMap(10.0, 20.0, 0.0, -1.0).toModel(30.0, 25.0)
        assertEquals(20.0, x, EPS)
        assertEquals(5.0, y, EPS)
    }

    @Test
    fun constrainSizeAppliesEdgeAndAreaAndNeverUpscales() {
        // 長辺のみ（KP 取込み型）: 4000x3000 → 長辺 2048
        val a = constrainSize(4000.0, 3000.0, maxEdge = 2048.0)
        assertEquals(2048.0, a.width, EPS)
        assertEquals(1536.0, a.height, EPS)
        // 面積のみ（KM 印刷型）: 4000x3000(12M px) → 上限 3M px → ratio 0.5
        val b = constrainSize(4000.0, 3000.0, maxAreaPx = 3_000_000.0)
        assertEquals(2000.0, b.width, 1e-6)
        assertEquals(1500.0, b.height, 1e-6)
        // 両方（KP 取込みの実制約）: 長い方に負ける
        val c = constrainSize(4000.0, 3000.0, maxEdge = 3000.0, maxAreaPx = 3_000_000.0)
        assertEquals(2000.0, c.width, 1e-6) // 面積の方が厳しい
        // 拡大しない
        val d = constrainSize(100.0, 80.0, maxEdge = 2048.0, maxAreaPx = 1_000_000.0)
        assertEquals(100.0, d.width, EPS)
        assertEquals(80.0, d.height, EPS)
        // 非正入力はそのまま（制約のしようがない）
        val e = constrainSize(0.0, 50.0, maxEdge = 100.0)
        assertEquals(0.0, e.width, EPS)
    }

    @Test
    fun alphaBoundsFindsOuterMostOpaquePixels() {
        // 4x5 の中で (1,3) と (2,1) だけ不透明 → bbox left=1,top=1,right=3,bottom=4（排他）
        val opaque = setOf(1 + 3 * 4, 2 + 1 * 4) // x + y*width
        val r = alphaBounds(4, 5) { x, y -> (x + y * 4) in opaque }!!
        assertEquals(1, r.left)
        assertEquals(1, r.top)
        assertEquals(3, r.right)
        assertEquals(4, r.bottom)
        assertEquals(2, r.width)
        assertEquals(3, r.height)
    }

    @Test
    fun alphaBoundsEmptyAndDegenerate() {
        assertNull(alphaBounds(4, 4) { _, _ -> false })
        assertNull(alphaBounds(0, 4) { _, _ -> true })
        // 全不透明は面そのもの
        val full = alphaBounds(3, 2) { _, _ -> true }!!
        assertEquals(IntRect(0, 0, 3, 2), full)
    }

    @Test
    fun affineMapToClientGuardsNonPositiveScale() {
        // toClient も同じガード（`>0` でなければ 1.0 扱い）。toModel 側は既存テスト済みで、
        // 逆方向だけ割ってしまう漂移を止める
        val (x, y) = AffineMap(10.0, 20.0, 0.0, -2.0).toClient(5.0, 3.0)
        assertEquals(15.0, x, EPS)
        assertEquals(23.0, y, EPS)
    }

    @Test
    fun affineMapPassesNegativeModelCoordsBothWays() {
        // rect の外（パンで画面外に出た点）はモデル側が負になる。クランプも絶対値化しないこと、
        // 往復しても同じ負の値が出ること（キャンバス外描画・オーバーレイ配置の前提）
        val m = AffineMap(100.0, 20.0, 400.0, 500.0)
        val (nx, ny) = m.toModel(0.0, 0.0)
        assertEquals(-0.25, nx, EPS)
        assertEquals(-0.04, ny, EPS)
        val (cx, cy) = m.toClient(nx, ny)
        assertEquals(0.0, cx, EPS)
        assertEquals(0.0, cy, EPS)
    }

    @Test
    fun constrainSizeAtExactLimitsDoesNotShrink() {
        // ちょうど上限は縮小しない（`>` 判定）。`>=` に変わると上限ぴったりの画像が毎回 1px 削れる
        val edge = constrainSize(2048.0, 1000.0, maxEdge = 2048.0)
        assertEquals(2048.0, edge.width, EPS)
        assertEquals(1000.0, edge.height, EPS)
        val area = constrainSize(2000.0, 1500.0, maxAreaPx = 3_000_000.0)
        assertEquals(2000.0, area.width, EPS)
        assertEquals(1500.0, area.height, EPS)
        // 正方形で長辺・面積が同時に張る境界（引き算ゼロで ratio 1.0）
        val square = constrainSize(3000.0, 3000.0, maxEdge = 1500.0, maxAreaPx = 2_250_000.0)
        assertEquals(1500.0, square.width, EPS)
        assertEquals(1500.0, square.height, EPS)
        // 非正は高さ側でもそのまま（幅側は既存テスト済み）
        val neg = constrainSize(100.0, -50.0, maxEdge = 10.0)
        assertEquals(-50.0, neg.height, EPS)
    }

    @Test
    fun alphaBoundsSinglePixelAndCorners() {
        // 1 ピクセルだけ不透明 → 幅 1 高さ 1 の bbox（right/bottom は排他で +1）
        assertEquals(IntRect(2, 2, 3, 3), alphaBounds(5, 5) { x, y -> x == 2 && y == 2 })
        // 対角の隅 2 点 → 面いっぱいの矩形（0 と width/height の端まで寄る）
        val corners = alphaBounds(4, 3) { x, y -> (x == 0 && y == 0) || (x == 3 && y == 2) }!!
        assertEquals(IntRect(0, 0, 4, 3), corners)
        // 1x1 はそのままで bbox
        assertEquals(IntRect(0, 0, 1, 1), alphaBounds(1, 1) { _, _ -> true })
        // 負の寸法も 0 と同様に null（ループに入らない）
        assertNull(alphaBounds(-1, 5) { _, _ -> true })
        assertNull(alphaBounds(5, -1) { _, _ -> true })
    }
}
