package app.konpetolin.reactive

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * フレーム束ね（[effectOfFrame]）の境界条件テスト（`jvmTest`・背景は `doc/plan-reactive-frame-batch.md`）。
 *
 * 偽 scheduler を手で tick して「1 フレーム 1 走り直し」を固定する。
 * pending キューと予約は**モジュール共有の状態**なので、[withScheduler] の後始末で
 * 必ず drain して次のテストへ残さない。
 */
class FrameEffectTest {
    /** 手動 tick できる偽 scheduler（フレーム tick の代わりに入っていたタスクを走らせる）。 */
    private class FakeScheduler {
        private val tasks = mutableListOf<() -> Unit>()

        val scheduler = FrameScheduler { task ->
            tasks.add(task)
            val cancel: Dispose = { tasks.remove(task) }
            cancel
        }

        /** フレームが 1 回来たことにする（入っているタスクを全部走らせる）。 */
        fun tick() {
            val batch = tasks.toList()
            tasks.clear()
            batch.forEach { it() }
        }
    }

    /** 偽 scheduler を入れて、抜ける前に必ず drain（モジュール共有のキュー・予約を残さない）。 */
    private fun withScheduler(
        scheduler: FakeScheduler,
        block: () -> Unit,
    ) {
        val saved = effectScheduler
        effectScheduler = scheduler.scheduler
        try {
            block()
        } finally {
            // 予約残しがあると次のテストの schedule が弾かれて幽霊失敗する
            scheduler.tick()
            scheduler.tick()
            effectScheduler = saved
        }
    }

    /** **フレーム内 N 書き込み → 走り直しは tick 時 1 回**・読める値は最新（中間値で DOM が固まらない）。 */
    @Test
    fun manyWritesRunOncePerFrameWithLatestValue() {
        val scheduler = FakeScheduler()
        withScheduler(scheduler) {
            val position = signalOf(0)
            val seen = mutableListOf<Int>()
            val stop = effectOfFrame { seen.add(position.value) }

            assertEquals(listOf(0), seen) // 作成時は同期的に 1 回
            repeat(5) { position.value = it + 1 }
            assertEquals(listOf(0), seen) // 書いただけでは走らない（フレーム待ち）

            scheduler.tick()
            assertEquals(listOf(0, 5), seen) // 1 回だけ走り、値は最新
            stop()
        }
    }

    /** **予約中の dispose → tick で走らない**（死んだ effect の復活禁止）。後始末は dispose 時に走る。 */
    @Test
    fun disposedWhilePendingDoesNotRunOnTick() {
        val scheduler = FakeScheduler()
        withScheduler(scheduler) {
            val count = signalOf(0)
            val log = mutableListOf<String>()
            val stop =
                effectOfFrame {
                    val current = count.value
                    log.add("run $current")
                    onCleanup { log.add("clean $current") }
                }

            count.value = 1
            stop() // 予約中の dispose
            assertEquals(listOf("run 0", "clean 0"), log) // 後始末は dispose のここで走る

            scheduler.tick()
            assertEquals(listOf("run 0", "clean 0"), log) // tick で復活しない
        }
    }

    /** 後始末は**書き込み時ではなく「延期された本体の直前」**に走る（リスナ積み上げ防止の意味は同期版と同じ）。 */
    @Test
    fun cleanupsRunRightBeforeTheDeferredBody() {
        val scheduler = FakeScheduler()
        withScheduler(scheduler) {
            val count = signalOf(0)
            val log = mutableListOf<String>()
            val stop =
                effectOfFrame {
                    val current = count.value
                    log.add("run $current")
                    onCleanup { log.add("clean $current") }
                }

            count.value = 1
            assertEquals(listOf("run 0"), log) // 書いた直後に後始末は走っていない
            scheduler.tick()
            assertEquals(listOf("run 0", "clean 0", "run 1"), log) // 本体の直前に後始末
            stop()
        }
    }

    /**
     * **同一フレームの effect 同士の相互書き込みで二重走りしない**:
     * 同一 tick キューの effect A が B の依存を書いても、B はこのフレーム 1 回・最新値で走る。
     */
    @Test
    fun siblingWritesDuringFlushDoNotDoubleRun() {
        val scheduler = FakeScheduler()
        withScheduler(scheduler) {
            val source = signalOf(0)
            val derived = signalOf(0)
            val seen = mutableListOf<String>()
            val writer =
                effectOfFrame {
                    val v = source.value
                    if (v > 0) untracked { derived.value = v * 10 } // 走り直し本体の中の書き込み
                }
            val reader = effectOfFrame { seen.add("s${source.value}/t${derived.value}") }

            assertEquals(listOf("s0/t0"), seen)
            source.value = 1 // writer と reader の両方が今フレームキューに乗る
            scheduler.tick()
            // writer が先に走り derived を書いても、reader は 1 回・最新値（s1/t10）
            assertEquals(listOf("s0/t0", "s1/t10"), seen)
            scheduler.tick()
            assertEquals(listOf("s0/t0", "s1/t10"), seen) // 次のフレームに走るものは無い
            writer()
            reader()
        }
    }

    /** **flush 中の書き込みで起きた走り直しは次のフレーム**に回る（今回の flush で走らない・餓死しない）。 */
    @Test
    fun writesDuringFlushGoToNextFrame() {
        val scheduler = FakeScheduler()
        withScheduler(scheduler) {
            val source = signalOf(0)
            val written = signalOf(0)
            val seen = mutableListOf<String>()
            val writer =
                effectOfFrame {
                    val v = source.value
                    untracked { written.value = v } // flush 中に書く
                }
            // writer の走り直し**後に**積まれる effect（このフレームの予約時点ではキューに居ない）
            val follower = effectOfFrame { if (written.value > 0) seen.add("w${written.value}") }

            source.value = 1
            scheduler.tick()
            assertEquals(emptyList(), seen) // 今回の flush では走らない
            scheduler.tick()
            assertEquals(listOf("w1"), seen) // 次のフレームで走る（餓死しない）
            writer()
            follower()
        }
    }

    /** **同期 `effectOf` はフレーム effect を待っても無変更**（フレーム待ちの間もいつもどおり同期発火する）。 */
    @Test
    fun syncEffectFiresSynchronouslyWhileFrameEffectWaits() {
        val scheduler = FakeScheduler()
        withScheduler(scheduler) {
            val count = signalOf(0)
            val log = mutableListOf<String>()
            val stopSync = effectOf { log.add("sync${count.value}") }
            val stopFrame = effectOfFrame { log.add("frame${count.value}") }

            count.value = 1
            assertEquals(listOf("sync0", "frame0", "sync1"), log) // 同期は即・フレームは待つ

            scheduler.tick()
            assertEquals(listOf("sync0", "frame0", "sync1", "frame1"), log) // フレームは tick で追いつく
            stopSync()
            stopFrame()
        }
    }

    /** **既定 scheduler（未インストール）では `effectOfFrame` = `effectOf` と等価（即時）**。 */
    @Test
    fun effectOfFrameIsImmediateWithDefaultScheduler() {
        // effectScheduler を触らない（既定の即時実行）―― 非ブラウザターゲット・既存アプリの保証
        val count = signalOf(0)
        val seen = mutableListOf<Int>()
        val stop = effectOfFrame { seen.add(count.value) }

        count.value = 1
        count.value = 2
        assertEquals(listOf(0, 1, 2), seen) // tick という概念すら無く同期版と同じ
        stop()
    }

    /** フレーム tick の走り直しは**作成順**。 */
    @Test
    fun frameFlushesPendingInCreationOrder() {
        val scheduler = FakeScheduler()
        withScheduler(scheduler) {
            val count = signalOf(0)
            val log = mutableListOf<String>()
            val stopFirst =
                effectOfFrame {
                    count.value
                    log.add("first")
                }
            val stopSecond =
                effectOfFrame {
                    count.value
                    log.add("second")
                }
            log.clear()

            count.value = 1
            scheduler.tick()
            assertEquals(listOf("first", "second"), log)
            stopFirst()
            stopSecond()
        }
    }
}
