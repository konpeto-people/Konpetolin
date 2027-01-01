package app.konpetolin.ui

/**
 * `LabeledSlider` の状態同期で「range へ書くか・何を書くか」を決める純ロジック
 * （D-12: 口が無い wasm でなく jvmTest で緑を出す）。
 *
 * 実測された罠 2 件（Konpetolin#9 コメント・Konpainter REQ-20）をここ 1 箇所で潰す:
 *
 * 1. **ブラウザの値サニタイズ** — range は範囲外値を書くと min/max に強制変換され、
 *    読み戻した `input.value` と状態を比べる等値ガードは**永久不一致**になる
 *    （毎フレーム書換 → ツマミを 1 刻み触った瞬間に状態が一方的へ引き下げられ
 *    「設定が元に戻る」体感になる）
 * 2. **step スナップ** — step に載らない実数（ジェスチャ由来の 237.4% 等）も
 *    読み戻しが食い違って同じく永久不一致になる
 *
 * だから書く前に min..max へ coerce し、比較対象は読み戻しでなく
 * [lastWritten]（**自分が最後に書いた値**）にする。UI 範囲を超える状態は
 * クランプしたいつまみ位置へ書き、実値表示は呼び出し側の表示文字列が毎回合う
 * （「状態は UI 範囲を超え得る」を認める設計案）。
 *
 * @receiver 状態値（UI 範囲を超えてよい）
 * @param lastWritten range へ最後に書いた値（未書込は null）
 * @param min スライダー最小値
 * @param max スライダー最大値
 * @return 今回書く値。null は「入力を触らない」（lastWritten と已に一致）
 */
internal fun Double.sliderWriteDecision(
    lastWritten: Double?,
    min: Double,
    max: Double,
): Double? =
    coerceIn(min, max).takeIf { it != lastWritten }
