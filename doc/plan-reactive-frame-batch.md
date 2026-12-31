# plan: reactive の「フレーム束ね」機構（effectOfFrame・rAF で 1 フレーム 1 走り直し）

起票: 2026-12-31（ユーザー要望・Konpainter `?dbg` テレメトリ実測が背景）。ID: P14。

## 目的

`Signal.value = next` は代入の**その場同期的**に依存 effect 本体全体を走らせる。
ジェスチャは 1 フレームより細かく来る（pointermove 16〜20ms・タブレットではそれ以下）ので、
「1 フレームに書くより多く effect 本体が走り」、DOM 全面書き換え・canvas 再描画がイベントごとに発生する。
現行の dedup（`flush` カウンタ + `claimFlush`）は**代入 1 回内の多重実行**しか止められず、
**フレーム内の別々の書き込み同士の束ね**は止めない。アプリごとに rAF キューを手組みするのは重複なので
framework 側に 1 個入れる。

## 設計（同期 `effectOf` の挙動は一切変えない・束ねはオプトイン）

### commonMain（純 Kotlin のまま・DOM を触らない＝jvmTest で緑）

- `fun interface FrameScheduler { fun schedule(task: () -> Unit): Dispose }`
  と `var effectScheduler: FrameScheduler`。
  **既定は即時実行**（受けた task をその場で走らせる）＝ 未インストールなら
  `effectOfFrame` ですら同期と等価。既存挙動・非ブラウザターゲットが壊れない。
- `fun effectOfFrame(body: EffectScope.() -> Unit): Dispose`:
  - 作成時は**同期的に 1 回**走る（`effectOf` と同じ。マウント時の DOM 生成を待つと画面が空になる）
  - 以後の走り直し（`reRun`）は「共有 pending キューに追加 + キューが空→非空のときだけ
    scheduler に 1 タスク予約」。同じ effect の二重登録はしない（キュー membership で束ねる）
  - フレーム tick で pending を**作成順**に先頭から flush（1 フレーム 1 タスク）。
    flush は「tick 時にキューにあった分だけ」走り、flush 中の書き込みで積まれた分は次のフレーム
  - 走り直し本体は同期版と同じ順序（onCleanup → dropDependencies → track）。
    順序の単一ソースにするため `Reaction.runScopedBody` 拡張に抜く（挙動不変の抽出）
  - 死んだ effect の復活禁止: `disposed` フラグ + flush 前に pending から外す
    （`Observers.notifyObservers` の `if (react in reactions)` ガードと同じ意図を flush 側にも）

### wasmJs

- `installFrameScheduler()`（アプリ起動時に 1 回）: 既にある `nextFrame`/`cancelFrame` を使い
  `effectScheduler = FrameScheduler { task -> val h = nextFrame { task() }; { cancelFrame(h) } }`。

### 同期 `effectOf` / `derivedOf` / `untracked` / `MAX_REACTION_DEPTH` は無変更

- フレーム effect 待ちの間も同期 effect はいつもどおり同期発火する（混線を作らない）。
- `Signal.kt` の書き込み側は触らない（flush 番号の立て方も含めて無変更）。
  フレーム effect 同士の相互書き込みが同一フレームで二重走りしないのは、pending membership が止める。

## 完了条件（境界条件を commonTest の偽 scheduler で 1 本ずつ固定）

1. N 書き込み → フレーム 1 実行（走り直しは tick 時 1 回だけ・読める値は最新）
2. 予約中の dispose → tick で走らない（死んだ effect の復活禁止）
3. onCleanup は「延期された本体の直前」に走る（書き込み時ではない）
4. flush 中の書き込みは次のフレームに回る（flush のスタック内で同期再走しない・餓死しない）
5. 同期 `effectOf` はフレーム effect 待ちの間も無変更（同期発火）
6. 既定 scheduler（未インストール）で `effectOfFrame` = `effectOf` と等価（即時）
7. flush は作成順
8. 既存テスト（代入 1 回 = 1 走り直し・走り直し前に後始末 ほか全 17 本）が緑のまま

ゲート: `./gradlew build`（spotless + jvmTest 緑）。

## リスク

- グローバル 1 本の pending キュー + 共有 1 タスク（アプリ 1 画面なら十分。要ると実測が出たら
  分離）。`ponytail:` コメントで限界を残す。
- effect が**自分の読みを書き続ける**輪はフレーム版では例外でなくフレームごとに回り続ける（同期版の
  入れ子上限はフレームをまたげない）。アプリ側の循環バグとして扱う（デフォルト scheduler では
  同期と同じく再帰段で止まる）。
- ✅ はユーザーの実機/目視確認 OK を受けてから（progress-flow）。

## 適用先（参考・このタスクの射程外）

Konpainter の `stateSig` を読む render effect を `effectOfFrame` に寄せると、
ジェスチャ中の全面再構築が「1 フレーム 1 回・最新値」に収まる（アプリ側ガードは保険に格下げ）。
