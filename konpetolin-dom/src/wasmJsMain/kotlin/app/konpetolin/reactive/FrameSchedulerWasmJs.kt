package app.konpetolin.reactive

import app.konpetolin.js.cancelFrame
import app.konpetolin.js.nextFrame

/**
 * フレーム束ね（[effectOfFrame]）の走り直し先に **rAF** をインストールする（**アプリ起動時に 1 回**呼ぶ）。
 *
 * 呼ばないと既定の即時実行のまま（[effectOfFrame] ですら同期と等価）。
 * 呼んだあとは、走り直しの予約が `requestAnimationFrame` に載り、1 フレーム 1 回の flush になる。
 */
fun installFrameScheduler() {
    effectScheduler = FrameScheduler { task ->
        val handle = nextFrame { task() }
        val cancel: Dispose = { cancelFrame(handle) }
        cancel
    }
}
