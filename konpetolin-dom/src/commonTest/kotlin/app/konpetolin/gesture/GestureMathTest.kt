package app.konpetolin.gesture

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * ジェスチャ数学のテスト（jvmTest で緑・判断 D-12 の口）。
 * 期待値は移植元の実測テスト（Konpetomoide `PinchTest` / `TransformTest`、
 * Konpainter `SelectionTest`「anchor が固定される」）から引き継いだ不変条件。
 */

private const val EPS = 1e-9

class GestureMathTest {
    @Test
    fun sampleTwoFingerMeasuresCentroidDistanceAngle() {
        val s = sampleTwoFinger(0.0, 0.0, 100.0, 0.0)
        assertEquals(50.0, s.centerX, EPS)
        assertEquals(0.0, s.centerY, EPS)
        assertEquals(100.0, s.distance, EPS)
        assertEquals(0.0, s.angleRad, EPS)
        // 45° 方向（押下順を守る = 反転防止の契約側）
        val d = sampleTwoFinger(0.0, 0.0, 300.0, 400.0)
        assertEquals(500.0, d.distance, EPS)
        assertEquals(atanOf(400.0, 300.0), d.angleRad, EPS)
    }

    @Test
    fun pinchFrameGivesRawRatioPanAndNormalizedAngle() {
        val prev = sampleTwoFinger(0.0, 0.0, 100.0, 0.0)
        val next = sampleTwoFinger(10.0, 5.0, 120.0, 5.0)
        val f = pinchFrame(prev, next)!!
        assertEquals(1.1, f.zoom, EPS) // 距離比そのまま（ガードなし・生: 110/100）
        assertEquals(15.0, f.panX, EPS) // セントロイド (50,0)→(65,5)
        assertEquals(5.0, f.panY, EPS)
        assertEquals(0.0, f.angleDeg, EPS)
    }

    @Test
    fun pinchFrameNormalizesAcrossPi() {
        // 179° → -179° の跨ぎは実回転 +2°（素の差分だと -358° になって裏返る）
        val prev = angleSample(179.0)
        val next = angleSample(-179.0)
        val f = pinchFrame(prev, next)!!
        assertEquals(2.0, f.angleDeg, 1e-6)
    }

    @Test
    fun pinchFrameRejectsOnlyUndefinedDistance() {
        val ok = sampleTwoFinger(0.0, 0.0, 100.0, 0.0)
        val zero = sampleTwoFinger(7.0, 7.0, 7.0, 7.0)
        assertNull(pinchFrame(zero, ok)) // 指が完全に重なる = 割り算が定義できない
        assertNull(pinchFrame(ok, zero))
        // 暴走ズームはここでは捨てない（方針は呼び出し側・D-P6.8c）
        val huge = pinchFrame(ok, sampleTwoFinger(0.0, 0.0, 10_000.0, 0.0))!!
        assertEquals(100.0, huge.zoom, EPS) // 暴走ズームもここでは捨てない（値はそのまま通す）
        assertEquals(1.5, clampFrameZoom(huge.zoom, 0.7, 1.5), EPS) // KP viewport 式の潰し方
    }

    @Test
    fun normalizeDeg180Boundaries() {
        assertEquals(0.0, normalizeDeg180(0.0), EPS)
        assertEquals(0.0, normalizeDeg180(360.0), EPS)
        assertEquals(1.0, normalizeDeg180(361.0), EPS)
        assertEquals(-1.0, normalizeDeg180(-1.0), EPS)
        assertEquals(179.0, normalizeDeg180(179.0), EPS)
        assertEquals(-180.0, normalizeDeg180(180.0), EPS) // 決め手は [-180,180)（KP mod 式の現挙動）
    }

    @Test
    fun pivotKeepsAnchorPointFixedKmStyle() {
        // KM 型: 配置中心が変換そのもの（s=1, a=0）。中心がアンカー周りを軌道する
        val applied = 1.4
        val addedDeg = 30.0
        val c = Pair(300.0, 200.0) // 旧中心
        val a = Pair(120.0, 350.0) // アンカー（パン適用済みなら A=A'）
        val (nx, ny) = pivotTranslateAfterPinch(
            oldTx = c.first, oldTy = c.second, scaleOld = 1.0, angleOldDeg = 0.0,
            anchorX = a.first, anchorY = a.second,
            scaleNew = applied, angleNewDeg = addedDeg,
            newAnchorX = a.first, newAnchorY = a.second,
        )
        // 不変条件: アンカー下の点は同じ画面位置に留まる（KM `pivotedAround` と同結果）
        // KM 式そのもの: newC = anchor + applied·R(θ)·(center − anchor)
        val rad = addedDeg * PI / 180.0
        val dx = c.first - a.first
        val dy = c.second - a.second
        assertEquals(a.first + applied * (dx * cos(rad) - dy * sin(rad)), nx, EPS)
        assertEquals(a.second + applied * (dx * sin(rad) + dy * cos(rad)), ny, EPS)
    }

    @Test
    fun pivotKeepsAnchorPointFixedKpStyle() {
        // KP 型: 内容の絶対回転・拡縮・訳し込みで不変条件を直接測る（SelectionTest の「anchor 固定」相当）
        val box = Pair(200.0, 150.0) // 箱中心
        val tOld = Pair(12.0, -34.0) // 訳し
        val sOld = 1.7
        val aOldDeg = 37.0
        val sNew = 2.4
        val aNewDeg = 91.0
        val anchorOld = Pair(640.0, 321.0)
        val anchorNew = Pair(700.0, 280.0) // 2 指が開いてセントロイドも動いた
        val (txNew, tyNew) = pivotTranslateAfterPinch(
            oldTx = box.first + tOld.first, oldTy = box.second + tOld.second,
            scaleOld = sOld, angleOldDeg = aOldDeg,
            anchorX = anchorOld.first, anchorY = anchorOld.second,
            scaleNew = sNew, angleNewDeg = aNewDeg,
            newAnchorX = anchorNew.first, newAnchorY = anchorNew.second,
        )
        // 旧変換でアンカー下の局所点 u を求め、新変換で u が newAnchor に出ることを検証する
        val u = localOf(anchorOld, box.first + tOld.first, box.second + tOld.second, sOld, aOldDeg)
        val screen = screenOf(u, txNew, tyNew, sNew, aNewDeg)
        assertEquals(anchorNew.first, screen.first, 1e-6)
        assertEquals(anchorNew.second, screen.second, 1e-6)
    }

    @Test
    fun pivotGuardsNonPositiveScale() {
        val (x, y) = pivotTranslateAfterPinch(0.0, 0.0, 0.0, 0.0, 5.0, 6.0, 2.0, 0.0, 9.0, 8.0)
        assertEquals(9.0, x, EPS)
        assertEquals(8.0, y, EPS)
    }

    @Test
    fun rotatedRectContainsInverseSimilarity() {
        // 軸揃い: 内と外
        assertTrue(rotatedRectContains(110.0, 105.0, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0))
        assertTrue(!rotatedRectContains(125.0, 105.0, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0))
        // 45° 回転した箱の「横端」は外に出る（軸揃いなら lx=19 で内側の点。回転すると ly=-13.4 で外）
        assertTrue(rotatedRectContains(119.0, 100.0, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0))
        assertTrue(!rotatedRectContains(119.0, 100.0, 100.0, 100.0, 20.0, 10.0, 45.0, 1.0))
        // scale 2 で画面単位 bridge: 局所 half の 2 倍先まで入る
        assertTrue(rotatedRectContains(135.0, 100.0, 100.0, 100.0, 20.0, 10.0, 0.0, 2.0))
        assertTrue(!rotatedRectContains(145.0, 100.0, 100.0, 100.0, 20.0, 10.0, 0.0, 2.0))
        // 退化は false（黙って内側にしない）
        assertTrue(!rotatedRectContains(100.0, 100.0, 100.0, 100.0, 20.0, 10.0, 0.0, 0.0))
    }

    @Test
    fun rotatedPointToLocalGivesLocalCoordsAndGuardsScale() {
        // 回転 45°・scale 2 の箱中心から画面 (10+2·√2/2·10, ...) の局所座標を検算で回す
        val c = Pair(100.0, 100.0)
        val angle = 45.0
        val scale = 2.0
        val rad = angle * PI / 180.0
        // 局所 (30, -12) を正相似へ回した画面点を自分で作り、逆写像が復元することを見る
        val sx = c.first + scale * (cos(rad) * 30.0 - sin(rad) * (-12.0))
        val sy = c.second + scale * (sin(rad) * 30.0 + cos(rad) * (-12.0))
        val (lx, ly) = rotatedPointToLocal(sx, sy, c.first, c.second, angle, scale)!!
        assertEquals(30.0, lx, 1e-9)
        assertEquals(-12.0, ly, 1e-9)
        assertNull(rotatedPointToLocal(0.0, 0.0, 0.0, 0.0, 0.0, 0.0))
        // 負 scale も 0 と同じガード（`<= 0`）。反転相似を黙って通さない
        assertNull(rotatedPointToLocal(0.0, 0.0, 0.0, 0.0, 0.0, -1.0))
    }

    @Test
    fun rotatedRectContainsEdgesAreInclusive() {
        // 境界は「中」（閉区間）。軸揃いなら halfW/halfH ちょうど = 内、一歩外 = 外。
        // 選択ハンドルのヒット判定で境界の 1 ずれが「掴めない・二重ヒット」になる
        assertTrue(rotatedRectContains(120.0, 100.0, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0))
        assertTrue(!rotatedRectContains(120.5, 100.0, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0))
        assertTrue(rotatedRectContains(80.0, 100.0, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0)) // 左端 -halfW
        assertTrue(rotatedRectContains(100.0, 90.0, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0)) // 上端 -halfH
        assertTrue(!rotatedRectContains(100.0, 89.5, 100.0, 100.0, 20.0, 10.0, 0.0, 1.0))
    }

    @Test
    fun pivotGuardsNegativeScaleLikeZero() {
        // ガードは `> 0`。負 scale は解が反転して爆発するので 0 と同じく新アンカーを返す
        val (x, y) = pivotTranslateAfterPinch(0.0, 0.0, -2.0, 0.0, 5.0, 6.0, 2.0, 0.0, 9.0, 8.0)
        assertEquals(9.0, x, EPS)
        assertEquals(8.0, y, EPS)
    }

    @Test
    fun normalizeDeg180NegativeSideBoundaries() {
        // 決め手 [-180, 180) の負側。-180 は内側（不変）、+180 は -180 へ畳む（既存の正側と対）
        assertEquals(-180.0, normalizeDeg180(-180.0), EPS)
        assertEquals(-180.0, normalizeDeg180(540.0), EPS)
        assertEquals(0.0, normalizeDeg180(-360.0), EPS)
        assertEquals(-179.0, normalizeDeg180(-539.0), EPS)
    }

    @Test
    fun pinchFrameAcceptsTinyButPositiveDistance() {
        // 除外境界は `<= 0` のみ。ほぼ重なる（ε 距離）フレームは割り算が成立するので通す。
        // 距離 0 拒否を `< 1e-3` など閾値に変えると、実際のピンチ終端フレームが黙って消える
        val ok = sampleTwoFinger(0.0, 0.0, 100.0, 0.0)
        val tiny = sampleTwoFinger(0.0, 0.0, 1e-6, 0.0)
        val f = pinchFrame(ok, tiny)!!
        assertEquals(1e-8, f.zoom, 1e-15) // 生 ratio そのまま（潰すかは呼び出し側の方針）
    }

    // ---- helpers ----

    private fun atanOf(
        y: Double,
        x: Double,
    ) =
        kotlin.math.atan2(y, x)

    private fun angleSample(
        deg: Double,
    ): TwoFingerSample {
        val rad = deg * PI / 180.0
        return sampleTwoFinger(0.0, 0.0, 200.0 * cos(rad), 200.0 * sin(rad))
    }

    /** 画面点 → 局所座標（逆相似）。 */
    private fun localOf(
        screenPoint: Pair<Double, Double>,
        tx: Double,
        ty: Double,
        scale: Double,
        angleDeg: Double,
    ): Pair<Double, Double> {
        val rad = angleDeg * PI / 180.0
        val ux = screenPoint.first - tx
        val uy = screenPoint.second - ty
        return Pair(
            (cos(rad) * ux + sin(rad) * uy) / scale,
            (-sin(rad) * ux + cos(rad) * uy) / scale,
        )
    }

    /** 局所座標 → 画面点（正相似）。 */
    private fun screenOf(
        local: Pair<Double, Double>,
        tx: Double,
        ty: Double,
        scale: Double,
        angleDeg: Double,
    ): Pair<Double, Double> {
        val rad = angleDeg * PI / 180.0
        return Pair(
            tx + scale * (cos(rad) * local.first - sin(rad) * local.second),
            ty + scale * (sin(rad) * local.first + cos(rad) * local.second),
        )
    }
}
