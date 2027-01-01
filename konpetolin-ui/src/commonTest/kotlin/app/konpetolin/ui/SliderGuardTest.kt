package app.konpetolin.ui

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `sliderWriteDecision` の純ロジック緑（D-12: 純ロジックのテスト口は jvm）。
 * 固定する挙動は Konpainter REQ-20 実測の「サニタイズ × 等値ガード永久不一致」
 * （Konpetolin#9 コメント）— 範囲外・step 外の状態が毎フレーム書き換えられないこと。
 */
class SliderGuardTest {
    @Test
    fun `範囲外状態は初回だけクランプ値を書く`() {
        // 拡縮 150%→ピンチ 510% の状況（UI 10..400）: 1 回だけ 400 を書く
        assertEquals(400.0, 1000.0.sliderWriteDecision(lastWritten = 150.0, min = 10.0, max = 400.0))
    }

    @Test
    fun `範囲外状態の再同期は書き直さない（毎フレーム書換の回帰）`() {
        // 旧ガードは「読み戻し 400 ≠ 状態 1000」で毎フレーム書いていた。lastWritten 基準で止める
        assertEquals(null, 1000.0.sliderWriteDecision(lastWritten = 400.0, min = 10.0, max = 400.0))
    }

    @Test
    fun `step に載らない実数は 1 回だけ書き再同期は書かない`() {
        // ジェスチャ由来の実数（237.4%）はブラウザが step にスナップして読み戻しが食い違う
        assertEquals(237.4, 237.4.sliderWriteDecision(lastWritten = null, min = 10.0, max = 400.0))
        assertEquals(null, 237.4.sliderWriteDecision(lastWritten = 237.4, min = 10.0, max = 400.0))
    }

    @Test
    fun `同値の再同期は書かない（ドラッグ中の上書き防止）`() {
        assertEquals(null, 150.0.sliderWriteDecision(lastWritten = 150.0, min = 10.0, max = 400.0))
    }

    @Test
    fun `下限未満の状態は min にクランプする`() {
        assertEquals(10.0, 0.0.sliderWriteDecision(lastWritten = null, min = 10.0, max = 400.0))
    }

    @Test
    fun `状態が範囲内へ戻れば書く（クランプ張り付きからの復帰）`() {
        // 400 に張り付いたあと undo 等で 150% に戻る経路
        assertEquals(150.0, 150.0.sliderWriteDecision(lastWritten = 400.0, min = 10.0, max = 400.0))
    }
}
