package app.konpetolin.gesture

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * ピンチ等の**ジェスチャ数学**（純 Kotlin・P6.8・`doc/plan-p6.8-gesture-commonize.md`）。
 *
 * 出自は Konpetomoide `shared/domain/Pinch.kt` / `Transform.pivotedAround`（K2-5・テスト済）と
 * Konpainter `App.kt`（viewport zoom）/ `Selection.pivotSelectionAfterPinch`（選択ピンチ）。
 * 3 アプリで**単位が違うだけで同じ式**だったもの（計測・1 フレーム差分・アンカー不動の中心解・
 * 逆相似ヒット判定）だけをここへ寄せる（決定 D-P6a〜d）。
 *
 * **単位を持たせない**（D-P6.8b）: 同じ空間で入れれば同じ空間で出る（px でも正規化比率でも可）。
 * ページ比率・高さ幅比などの単位規約はアプリ側のドメイン知識なので呼び出し側に残す。
 * **ガード方針は注入**（D-P6.8c）: 異常フレームを「捨てる」か「クランプで潰す」かは呼び出し側の
 * 設定。ここは生（なま）の式だけ出す。
 *
 * `kotlin.math.hypot` は commonMain で使えない（wasm-dom 教訓 K1-2・`Swipe.kt` と同じ手）。
 */

/**
 * 2 本指の計測スナップショット（単位なし・呼び出し側と同じ空間）。
 *
 * @param centerX 2 点の中点 x（ピンチ中心）
 * @param centerY 2 点の中点 y
 * @param distance 2 点の距離
 * @param angleRad 2 点を結ぶ線の角度（ラジアン）
 */
data class TwoFingerSample(
    val centerX: Double,
    val centerY: Double,
    val distance: Double,
    val angleRad: Double,
)

/**
 * 1 フレーム分の 2 指差分（生・ガードなし）。
 *
 * @param panX セントロイドの x 移動
 * @param panY セントロイドの y 移動
 * @param zoom 距離比（1.0 で変化なし）。**クランプも範囲判定もしていない**
 * @param angleDeg 角度差（度。±π をまたいだら短い側に正規化済み・[normalizeDeg180] と同結果）
 */
data class PinchFrame(
    val panX: Double,
    val panY: Double,
    val zoom: Double,
    val angleDeg: Double,
)

/**
 * 2 本指のセントロイド・距離・角度を測る。
 *
 * @param ax 1 本目 x（**押下順の先頭**。指のペアが入れ替わると角度が ~180° 反転するので順を守る）
 * @param ay 1 本目 y
 * @param bx 2 本目 x
 * @param by 2 本目 y
 */
fun sampleTwoFinger(
    ax: Double,
    ay: Double,
    bx: Double,
    by: Double,
): TwoFingerSample =
    TwoFingerSample(
        centerX = (ax + bx) / 2.0,
        centerY = (ay + by) / 2.0,
        distance = distanceOf(bx - ax, by - ay),
        angleRad = atan2(by - ay, bx - ax),
    )

/**
 * 前フレームと今フレームから 1 フレーム分の差分を取り出す（KM `pinchFrame` のガード除去版）。
 *
 * 割り算が定義できないフレーム（指が完全に重なる＝距離 0）だけ `null`。**拡縮・角度の
 * 異常フレームの扱い（捨てる/潰す）は呼び出し側の方針**（D-P6.8c）:
 * KM 型は範囲外を `null` に、KP 型は [clampFrameZoom] で潰す。
 *
 * @param prev 前フレームの計測
 * @param next 今フレームの計測
 */
fun pinchFrame(
    prev: TwoFingerSample,
    next: TwoFingerSample,
): PinchFrame? {
    if (prev.distance <= 0.0 || next.distance <= 0.0) return null
    val zoom = next.distance / prev.distance
    var deltaRad = next.angleRad - prev.angleRad
    // ±π をまたいだら 2π 正規化（179° → -179° は実回転 +2°。素の差分だと -358° になって裏返る）
    if (deltaRad > PI) deltaRad -= 2.0 * PI
    if (deltaRad < -PI) deltaRad += 2.0 * PI
    return PinchFrame(
        panX = next.centerX - prev.centerX,
        panY = next.centerY - prev.centerY,
        zoom = zoom,
        angleDeg = deltaRad * 180.0 / PI,
    )
}

/** 度を決め手 [-180, 180) に正規化（KP 系 mod 式。角度差の「短い側」取りを度でやる）。 */
fun normalizeDeg180(deg: Double): Double =
    ((deg + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

/** 1 フレーム拡大率を [min]..[max] に潰す（KP viewport 系の「捨てるのでなくクランプ」方針）。 */
fun clampFrameZoom(
    zoom: Double,
    min: Double,
    max: Double,
): Double =
    zoom.coerceIn(min, max)

/**
 * 「アンカーの下の点が新アンカー（新セントロイド）に留まる」相似変換で、**変換の中心（訳し位置）を解く**。
 * KM `Transform.pivotedAround` と KP `pivotSelectionAfterPinch` が単位違いで書いていた同一の中心軌道式。
 *
 * 変換は屏幕への写像 `T + s·R(a)·u`（u = 内容の局所座標）として表す。旧アンカー下点
 * `u = R(−a)·(anchor − T)/s` が新位置 `A'` に出るような `T'` を返す:
 * `T' = A' − s'·R(a')·u`。回転・拡縮・平行移動が同時に起きてアンカー不動が破れないのはこれが理由。
 *
 * 使い方の形:
 * - **配置そのものが中心のアプリ（KM 型）**: `T` を中心、`s=1, a=0` で呼ぶと
 *   `T' = A' + s'·R(a')·(T − A)`（中心がアンカーの周りを軌道する式）になる。パンを先に適用済みなら
 *   `A = A'`（同一アンカー）でよい。
 * - **内容の回転・訳しを持つ箱（KP 型）**: `T` を箱の現在中心+訳し、`s, a` を現在の絶対値で呼ぶ。
 *
 * @param oldTx 変換訳しの旧 x（中心そのもの or 中心+訳し）
 * @param oldTy 変換訳しの旧 y
 * @param scaleOld 旧拡大率（**>0 を約束**。配置中心型のときは 1.0）
 * @param angleOldDeg 旧絶対回転角（度・内容が回転しない型は 0.0）
 * @param anchorX 旧アンカー（旧セントロイド）x
 * @param anchorY 旧アンカー y
 * @param scaleNew 新拡大率（呼び出し側でクランプ済みの実拡大率を渡す＝端折られても破綻しない）
 * @param angleNewDeg 新絶対回転角（度）
 * @param newAnchorX 新アンカー（新セントロイド）x
 * @param newAnchorY 新アンカー y
 * @return 新変換訳し (x, y)
 */
fun pivotTranslateAfterPinch(
    oldTx: Double,
    oldTy: Double,
    scaleOld: Double,
    angleOldDeg: Double,
    anchorX: Double,
    anchorY: Double,
    scaleNew: Double,
    angleNewDeg: Double,
    newAnchorX: Double,
    newAnchorY: Double,
): Pair<Double, Double> {
    val sOld = if (scaleOld > 0.0) scaleOld else return Pair(newAnchorX, newAnchorY)
    val radOld = angleOldDeg * PI / 180.0
    // アンカーの下の「内容局所座標」を現在の逆相似で求める
    val ux = anchorX - oldTx
    val uy = anchorY - oldTy
    val wx = (cos(radOld) * ux + sin(radOld) * uy) / sOld
    val wy = (-sin(radOld) * ux + cos(radOld) * uy) / sOld
    // 同じ局所点が新アンカーに現れるよう、新相似で訳しを解く
    val radNew = angleNewDeg * PI / 180.0
    return Pair(
        newAnchorX - scaleNew * (cos(radNew) * wx - sin(radNew) * wy),
        newAnchorY - scaleNew * (sin(radNew) * wx + cos(radNew) * wy),
    )
}

/**
 * 画面点 を逆相似（回転・拡縮込みの箱の変換）で**箱の局所連続座標**へ落とす。
 * 入ったかどうかの境界判定は持たず、座標を出すだけ（境界の形は呼び出し側の単位知識）。
 *
 * 「箱に入ってそうだから次はピクセルを見る」実在判定（透過 hole・lasso の外側）の出所
 * （2026-12-29 実機指摘: bbox 判定だと穴の中を拾う）。
 *
 * @param px 測る点 x @param py 測る点 y
 * @param centerX 箱（変換）の中心 x @param centerY 同 y
 * @param angleDeg 絶対回転角（度） @param scale 拡大率（>0）
 * @return 箱中心基準の局所座標（箱内の単位）。scale<=0 なら `null`
 */
fun rotatedPointToLocal(
    px: Double,
    py: Double,
    centerX: Double,
    centerY: Double,
    angleDeg: Double,
    scale: Double,
): Pair<Double, Double>? {
    if (scale <= 0.0) return null
    val rad = angleDeg * PI / 180.0
    val dx = px - centerX
    val dy = py - centerY
    return Pair(
        (cos(rad) * dx + sin(rad) * dy) / scale,
        (-sin(rad) * dx + cos(rad) * dy) / scale,
    )
}

/**
 * 回転・拡縮済みの長方形（中心基準・度）に点が入るか。逆相似で軸揃い座標へ落として測る
 * （KM `ItemRect.containsPoint` / KP `snippetContains` の共通形）。
 *
 * @param px 測る点 x @param py 測る点 y
 * @param centerX 箱の中心 x @param centerY 箱の中心 y
 * @param halfW 半幅 @param halfH 半高（局所単位・[scale] と同じ空間で）
 * @param angleDeg 絶対回転角（度） @param scale 拡大率（>0。局所単位 ⇄ 画面単位の bridge）
 */
fun rotatedRectContains(
    px: Double,
    py: Double,
    centerX: Double,
    centerY: Double,
    halfW: Double,
    halfH: Double,
    angleDeg: Double,
    scale: Double,
): Boolean {
    if (halfW <= 0.0 || halfH <= 0.0) return false
    val (lx, ly) = rotatedPointToLocal(px, py, centerX, centerY, angleDeg, scale) ?: return false
    return lx >= -halfW && lx <= halfW && ly >= -halfH && ly <= halfH
}

/** 2 辺から斜辺。`kotlin.math.hypot` は commonMain で使えない（K1-2）ので手書き。 */
private fun distanceOf(
    x: Double,
    y: Double,
): Double =
    sqrt(x * x + y * y)
