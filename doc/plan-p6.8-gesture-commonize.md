# plan-p6.8 — ピンチ計算式の共通化（`app.konpetolin.gesture`）

発端（2026-12-29 ユーザー指示）: 「ピンチなどの処理・計算式はフレームワークに入っているか。
入ってないなら入れて共通化したい」。調査結果は本計画 §1（explore 実測）。

## 1. 事実（調査サマリ）

- 土台にあるのは**口だけ**: `blockBrowserPinch` / `installKeyboardInset` / pointer 読み取り
  （`asPointer` / `PointerLike` / `coalescedClientPoints` / `nowMillis` / `passiveFalseOptions`）。**式はゼロ**。
- 重複（式の実在箇所）:
  1. 2 指計測（セントロイド・距離・atan2 角）: KM `shared/domain/Pinch.kt`（純・テスト済）↔
     KP `webDom/.../App.kt` インライン ×2（viewport 系 L1679-97・選択系 L1238-56）= **3 コピー**
  2. 1 フレーム差分 + ガード（zoom 0.7..1.5・角 60°・0 距離。KP のコメントに「KM Pinch.kt 由来」と明記）:
     KM `pinchFrame`（異常=**破棄**）↔ KP（viewport=**クランプで潰す** / 選択=4px+破棄）
  3. 角度 ±180° 正規化: 3 コピー（if 式 ↔ mod 式）
  4. アンカー不動の拡縮+回転軌道式: KM `Transform.scaledRotatedAround`/`pivotedAround`（ページ正規化比率）↔
     KP `Selection.pivotSelectionAfterPinch`（キャンバス px・コメントに「pivotedAround の選択版」と明記）↔
     KP `installZoomGestures` インライン（画面 px）= **同じ式の 3 形態**
  5. 逆回転（逆相似）ヒット判定: KM `ItemRect.containsPoint` ↔ KP `snippetContains`（+/scale）

## 2. 判断

- **D-P6.8a 送り先は `:konpetolin-dom` commonMain の `app.konpetolin.gesture`**。純 Kotlin の緑は
  jvmTest（D-12 と同じ型）。モジュールを増やさない（ Gesture は「DOM を触らない純ロジック」という
  konpetolin-dom の commonMain の住人と同類）。**`kotlin.math.hypot` は使わない**（wasm commonMain で
  実装が無い教訓 K1-2）— 距離は手書き √(dx²+dy²)。
- **D-P6.8b 単位を持たせない**。 gesture は「同じ空間の入力は同じ空間の出力」（px でも正規化比率でも可）。
  KM のページ正規化・高さ幅比の単位規約はアプリ側のドメイン知識なので `shared/` に残す（wrapper）。
- **D-P6.8c ガード方針は注入、式は共有**。`pinchFrame` は生の 1 フレーム差分（無ガード）を出し、
  異常の扱い（`null` で捨てる KM / クランプで潰す KP）は呼び出し側の設定関数
  （`clampFrameZoom` 等）で出す。現方針の挙動を 1 バイトも変えないことをテストで固定する。
- **D-P6.8d 状態モデルは寄せない**。KM の `Transform`（永続・@Serializable）と KP の `ViewState`/
  `SelPreviewTransform`（揮発/プレビュー）は正当に別物。**共有するのは式**（p6.8 のスコープ）と
  ヒット判定。ポインタ分流の状態機械（KM `PageGestures.kt` 440 行 ↔ KP ~660 行）は
  コールバック設計が違いすぎて「寄せ方未設計」— `installPinchTracker` 候補として P7 送り（未着手）。
- **D-P6.8e KM の `Swipe.kt`（めくり）は動かさない**。KM 固有の画面操作で重複相手 が無い（YAGNI）。
- **D-P6.8f 段階**: ①土台 package 追加 + jvmTest 緑（**アプリ無変更**・P6.4/P6.5 の実機確認を汚さない）
  → ②ユーザーの実機 OK 後に KM を寄せる（`Pinch.kt`/`Transform.kt` が delegate 化・テスト不変）
  → ③KP を寄せる（App.kt インライン 3 箇所と `Selection.kt` が delegate 化）→ ④両アプリ実機
  （編集画面ピンチ・選択ピンチ・キャンバスズーム・「戻る」）。バージョンはアプリが消化する日に 0.2.2 へ。

## 3. API 設計（土台に出すもの）

```kotlin
// app.konpetolin.gesture
data class TwoFingerSample(centerX, centerY, distance, angleRad)   // 空間単位なし
fun sampleTwoFinger(ax, ay, bx, by): TwoFingerSample               // 中点・√(dx²+dy²)・atan2
data class PinchFrame(panX, panY, zoom, angleDeg)                  // セントロイド差 / 距離比 / 角差（±180° 正規化済）
fun pinchFrame(prev: TwoFingerSample, next: TwoFingerSample): PinchFrame?  // distance<=0 は null（数として作れない）
fun normalizeDeg180(deg: Double): Double                           // ((d+180)%360+360)%360-180
fun clampFrameZoom(zoom: Double, min: Double, max: Double): Double // KP viewport 式のクランプ
data class PivotTransform(scale: Double, angleDeg: Double)         // 相似の「形」だけ（中心は持たない）
fun pivotCenterAfterPivot(
    oldCenterX, oldCenterY, old: PivotTransform,
    oldAnchorX, oldAnchorY, newAnchorX, newAnchorY, new: PivotTransform,
): Pair<Double, Double>   // newC = newAnchor + s'·R(θ')·w,  w = R(−θ)(anchor−C)/s（KM pivotedAround・KP pivotSelectionAfterPinch と同式）
fun rotatedRectContains(   // 逆相似ヒット判定（scale<=0 は false）
    px, py, centerX, centerY, halfW, halfH, angleDeg, scale,
): Boolean
```

- `pinchFrame` の zoom は**生比**（ガードなし）。KM は `distance<=0 → null`・`zoom∉0.7..1.5 → null`・
  `|角|≥60° → null` を呼び出し側（shared）で維持、KP viewport はクランプで維持。
- `pivotCenterAfterPivot` は **KM の高さ幅比（単位統一）を含まない**。KM wrapper が従来どおり
  px 空間へ直してから呼ぶ（式の実体＝中心軌道のみ）。

## 4. テスト（jvmTest）

- `sampleTwoFinger`: 既知点でセントロイド/距離/角（KM `PinchTest` の材料を移植）。
- `pinchFrame`: 同一位置 zoom=1・距離比・角差の ±180 正規化（179°→-179° 跨ぎ）・distance 0 → null。
- `normalizeDeg180`: 境界（180/-180/361）。
- `pivotCenterAfterPivot`: **アンカー不動**（アンカー点が新旧変換で同じ画面位置に出る）を KM/KP 両テストの
  期待値で回す（KM `TransformTest`・KP `SelectionTest.pivotSelectionAfterPinch keeps anchor fixed` 相当）。
  回転 0・回転 90°・scale クランプ後実倍率（applied）ケース。
- `rotatedRectContains`: 軸揃い/45° 回転内側外側/scale 2 の内側/0 外側。

## 5. 移行後の姿（②③の着地点・ここでは触らない）

- KM `shared/domain/Pinch.kt` → `sampleTwoFinger`/`pinchFrame` は gesture へ delegate。ガード（破棄）と
  `GestureDelta` 組立は残す。`Transform.pivotedAround` → `pivotCenterAfterPivot` 呼び（px 正規化前後の
  変換は KM のまま）。テストは**現在のまま緑**であること（回帰の定義）。
- KP `App.kt` の `pinchDistance/pinchAngleRad/pinchCentroid`・選択系の 1 フレーム差分 → gesture 呼出に。
  `Selection.pivotSelectionAfterPinch` → `pivotCenterAfterPivot` 呼出（px 空間のまま）。
- 期待できる差分: KM -80 行程度 / KP -120 行程度。土台 +約 150 行 + テスト 約 150 行。

## 6. リスク

- **式の微差の吸い寄せ事故**（KM の if 正規化と KP の mod 正規化は -180.0 の境界で符号が違いうる）。
  移植時に**両方の既存テストを土台テストとして走らせて**一致を確かめてから決める（不一致は土台に
  現行挙動を合わせてアプリ側は無変更）。
- hypot 手書きの丸めは KM 実測済み式をそのまま移植（KP の `Math.hypot` と 1ulp ズレうるが、
  ピンチの 1 フレーム量では実用上無視。疑いではなく実測で確かめる）。
