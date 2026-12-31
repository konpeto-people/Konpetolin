package app.konpetolin.reactive

/*
 * フレーム束ね（オプトイン）。ジェスチャ中に event ごとに書き込まれる走り直しを
 * 「1 フレーム 1 走り直し・値は最新」へ束ねる（背景・境界条件は `doc/plan-reactive-frame-batch.md`）。
 * 走り直しの予約先（rAF）だけを外から注入し、**ここでは DOM を触らない** ――
 * なので `jvmTest` が緑に出る（`doc/kb-wasm-bridge.md` §B-9）。
 *
 * 同期 `effectOf` の経路（`Signal.value.set` → `notifyObservers` → `reRun`）は無変更。
 * フレーム effect は `reRun` を「即実行」でなく「pending キュー行き」に置き換えた別の実体。
 */

/**
 * フレーム effect（[effectOfFrame]）の「走り直し予約」の注入口。
 *
 * ブラウザでは `installFrameScheduler()`（wasmJs 側・`nextFrame`/`cancelFrame` 使い）が rAF を載せる。
 * 未インストールなら既定の即時実行が残る（[effectScheduler]）。
 */
fun interface FrameScheduler {
    /**
     * [task] を次のフレームに予約する。
     *
     * @param task 次に走るタスク（予約時点で積まれている effect の固まりを 1 回 flush する）
     * @return 予約の取り消し口（すでに走ったあとは空振りしてよい）
     */
    fun schedule(task: () -> Unit): Dispose
}

/** 受けた task をその場で走らせる（既定の scheduler・[effectOfFrame] を同期と等価にする）。 */
private val immediateScheduler = FrameScheduler { task ->
    task()
    val alreadyDone: Dispose = {}
    alreadyDone
}

/**
 * フレーム effect の走り直しを走らせる口（**アプリ起動時に 1 回** rAF をインストールする）。
 *
 * **既定は即時実行** ―― 未インストールなら [effectOfFrame] ですら [effectOf] と等価で、
 * 非ブラウザターゲット・既存アプリが無変更に動く（`doc/plan-reactive-frame-batch.md`）。
 */
var effectScheduler: FrameScheduler = immediateScheduler

/** 走り直しを待つ effect のフレームキュー（**作成順**を保つ）。 */
private val pending = mutableListOf<FrameEffect>()

/** 予約中の身分 token（`null` は未予約）。下で「走り済み予約」の照合に使う。 */
private var frameTask: Any? = null

// ponytail: キューと予約タスクはアプリ全体で 1 本（1 アプリ 1 画面が現実）。
// 複数 root を同時回す実測が出たら scheduler 単位の束ねに割る。

/**
 * **走り直しをフレームで束ねる effect**（それ以外は [effectOf] と同じ作法）。
 *
 * 作った瞬間は**同期的に 1 回**走る（フレーム待ちにするとマウント時の DOM 生成が待たされて画面が空になる）。
 * 以後の走り直しは即実行せずキューに積む:
 *
 * - フレーム内に N 回書かれても本体は tick 時 **1 回だけ**走り、読める値は**最新**（DOM が中間値で固まらない）
 * - flush 中の書き込みで積まれた分は**次のフレーム**に回る（flush のスタック内で同期再走させない）。
 *   残っていれば再予約するので餓死しない
 * - 予約中の dispose は tick で走らない（死んだ effect の復活禁止）
 * - 後始末（[EffectScope.onCleanup]）・依存の再収集・入れ子上限（`MAX_REACTION_DEPTH`）は同期版と同じ
 *
 * @param body 副作用（走るたびに新しい [EffectScope] へ後始末を積める）
 * @return 反応をやめる口（呼ぶと後始末が走り、以後は依存が変わっても走らない）
 */
fun effectOfFrame(body: EffectScope.() -> Unit): Dispose {
    val effect = FrameEffect(body)
    return { effect.dispose() }
}

/**
 * フレーム tick: キューの先頭から「予約時点で積まれている分」を**作成順**に 1 回ずつ走らせる。
 *
 * flush の途中で積まれた分は今回の枚数に数えないので次のフレームに残る。
 * flush 中に新しい予約が出ると（[frameTask] は tick 開始時に外れている）予約し直される。
 */
private fun runFrameBatch() {
    frameTask = null
    var remaining = pending.size
    while (remaining > 0 && pending.isNotEmpty()) {
        val effect = pending.removeAt(0)
        remaining--
        effect.frameRun()
    }
    // 餓死させない: flush の途中で積まれた分が残っていたら次のフレームを予約し直す
    // （flush 中の reRun が既に予約を置いていった場合は frameTask が非 null なので重ねない）
    if (pending.isNotEmpty() && frameTask == null) scheduleFrameBatch()
}

/**
 * 次のフレームに [runFrameBatch] を予約する。
 *
 * 即時 scheduler は `schedule()` の**内側で** task を走らせる。走り終えた予約の handle を
 * `frameTask` に載せ戻すと以後の予約が止まるので、token の同一性で「走り済み」を区別して捨てる。
 */
private fun scheduleFrameBatch() {
    val token = Any()
    frameTask = token
    val cancel = effectScheduler.schedule(::runFrameBatch)
    // `frameTask` が動いていたら schedule() の内側で走り済み → その handle は捨てておく（KDoc 参照）
    if (frameTask !== token) cancel()
}

/**
 * [effectOfFrame] の実体。同期 `Effect` との違いは `reRun` が「即実行」でなく「キュー行き」な点だけ。
 *
 * @param body 副作用
 */
private class FrameEffect(
    private val body: EffectScope.() -> Unit,
) : Reaction() {
    private val scope = EffectScope()
    private var disposed = false

    init {
        // 作った瞬間は同期的に 1 回（同期版 Effect と同じ・フレーム待ちしない）
        runScopedBody(scope, body)
    }

    /** 書き込み口: 今走らせず、フレームキューに積むだけ。 */
    override fun reRun() {
        if (disposed) return
        // 今フレームの走り直しが既に来る → 二重登録しない（flush 時に最新の値で読む。
        // フレーム内の相互書き込みで互いを二重実行しないのもこの membership ガード）
        if (this in pending) return
        pending.add(this)
        if (frameTask == null) scheduleFrameBatch()
    }

    /** フレーム tick での本走。破棄済みは走らせない（死んだ effect の復活禁止）。 */
    fun frameRun() {
        if (disposed) return
        guarded { runScopedBody(scope, body) }
    }

    /** 反応をやめる（後始末を走らせてから依存を全部離す・予約中ならキューから抜ける）。 */
    fun dispose() {
        disposed = true
        pending.remove(this)
        scope.runCleanups()
        dropDependencies()
    }
}
