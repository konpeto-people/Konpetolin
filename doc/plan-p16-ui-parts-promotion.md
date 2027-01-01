# plan: P16 オーバーレイ部品昇格 — LabeledSlider + BottomSheet.onClose（Issue #9・2027-01-01 起票）

P15 は別セッションの release-automation が予約済みなので番号を飛ばす。背景は
konpeto-people/Konpetolin#9（Konpainter REQ-15/REQ-20）。昇格の順は既存方針どおり
**konpetolin 実装 → Konpainter 移行・実機 → Konpetomoide（実需が出たら）**（D-U3）。

## 1. 事実照合（2027-01-01 実測・Issue の妥当性判断）

| 主張 | 実測 | 判定 |
|---|---|---|
| `BottomSheet` に `onClose` が無い | konpetolin `BottomSheet.kt`：閉じるボタン（L42）と scrim（L48）が直接 `close()` を呼ぶのみ。`setOpen` は状態同期用。**ユーザー操作でのクローズを呼び出し側が観測する口が無く**「閉じたのに状態同期が `setOpen(true)` を毎フレーム呼んで復活」は構造的バグ（KP 2026-12-31 実報告）。KP は `is-open` classList 監視の回避実装で凌いでいる（`AppUiDialogs.kt`。KP は 4 シートが `BottomSheet` 利用者） | **妥当** |
| `LabeledSlider` を昇格したい | konpetolin-ui に存在せず（部品は Theme/Dialog/SegmentedToggle/BottomSheet/HashRouter）。Konpainter `webDom/LabeledSlider.kt` が実証済み内部品で、選択パネル 3 行 + 出力エリア編集シートの **2 実箇所が同一ソース共有**（手書き重複の解消は済んだ形。残は昇格のみ） | **妥当** |
| 罠（issue コメント・REQ-20 実測） | **Konpainter 現行 `sync`（L80）も未修正**：`input.value.toDoubleOrNull() != value` はブラウザのサニタイズ後値と生状態を比べるため、範囲外状態（ピンチ 510% > max 400）で永久不一致 → 毎フレーム書換 → ツマミ 1 操作で状態が一方的に下がる。昇格が 1 箇所で直せる最初の機会 | **設計に織り込む** |

実コードと Issue 本文の差分（実コードが命）: `inputClassName` 引数は実在せず input クラスは
`slider` 固定（`slider` は components.css 正書に既存）。代わりに `withValueLabel: Boolean = true` がある。

## 2. 設計

### 2.1 `BottomSheet.onClose`（wasmJsMain・約 5 行）

```kotlin
public var onClose: (() -> Unit)? = null  // 閉じるボタン / スクリムタップのみ発火
private fun dismiss() { close(); onClose?.invoke() }  // L42/L48 のハンドラを here に集約
```

プログラミックな `close()` / `setOpen()` は発火しない（契約）。`Dialog.onScrimClick` のような
構築時引数でなく `var` にするのは Issue 契約どおり（構築後・シート内容配線後に結ぶ順序）。

### 2.2 `LabeledSlider` 昇格 + sync ガード根治

- 置き場: `konpetolin-ui/src/wasmJsMain/kotlin/app/konpetolin/ui/LabeledSlider.kt`（public）。
  API は Konpainter 実コードの署名を継承（label/min/max/step/wrapClassName/labelClassName/
  withValueLabel + `onChange`/`sync`）。クラス名は呼び出し側が渡す契約のまま（ライブラリは
  アプリ CSS を想定しない・肌正書化は第 3 の実需が出てから）。
- **ガード修正（issue コメントの要点「等値ガードはサニタイズ後値と比べる」の具体形）**:
  書く前に `coerceIn(min, max)` し、**lastWritten（最後に書いた値）と比べて**書く。

  ```kotlin
  private var lastWritten: Double? = null
  fun sync(value: Double, display: String) {
      val clamped = value.coerceIn(min.toDouble(), max.toDouble())
      if (lastWritten != clamped) { input.value = clamped.toString(); lastWritten = clamped }
      valueLabel?.textContent = display  // 表示は callers 文字列を毎回（範囲外は実値を見せられる）
  }
  ```

  - 読み戻した `input.value` を比較対象にしない理由: ①範囲外状態はブラウザが max にサニタイズ
    して**永久不一致**（実測バグ）②step に載らない実数（ピンチ 237.4%）も同様に永久不一致。
    lastWritten はサニタイズの影響を受けず、同一状態の毎フレーム sync で書込み 0 回になる。
  - 「状態は UI 範囲を超え得る」を認める案（コメントの前者）。単一クランプ源案は棄却：
    状態クランプ（pivot 0.1..10 等）はアプリのドメインでライブラリが所有しない。
  - 書否決定は純関数として commonMain に切り出し jvmTest で緑を出す（D-12）。
    ケース: 範囲外 1000→400 を 1 回だけ書く／同一値の再 sync で書込み 0／step 外 237.4→1 回だけ。
- 制約の明記（KDoc）: 範囲外状態でもツマミを 1 刻み触れば状態は ≤max へ跳ぶ。これは
  UI 範囲 < 状態範囲の設計で不可避（回避は呼び出し側のジェスチャ側クランプ統一）。

### 2.3 配給と移行手順（D-U3）

1. konpetolin: 部品追加 + jvmTest 緑 + `./gradlew build` 緑 → `publishToMavenLocal`
2. Konpainter（別セッション）: `webDom/LabeledSlider.kt` 削除 → `app.konpetolin.ui.LabeledSlider`
   import へ。`is-open` 監視回避を `onClose` 結線へ置換。再ビルドは `--refresh-dependencies`
3. 実機（iOS ホーム画面）: 「閉じたのにタブ切替で復活しない」／「拡縮 150%→ピンチ 510%→
   ツマミ 1 操作でも設定が 400% 行きに飛ばない（表示は 510% を見せ続ける）」
4. Konpetomoide: スライダー行の実需なし → 触らない

## 3. 決定（2027-01-01 回答済）

1. **バージョン**: → **0.3.1 まま上書き配給**（ユーザー決定）。`gradle.properties` は触らない
2. **ブラウザテスト**: → **追加**（plan 推奨どおり。「閉じたのに復活」は目視ゲートだけで一度見逃した実バグ）。
   `BottomSheetBrowserTest` 4 件 + `LabeledSliderBrowserTest` 4 件（既定無効の opt-in・BT-1 方針）

## 4. ゲート

- `./gradlew clean` → `./gradlew build` 緑（spotless + jvmTest）
- `./gradlew :konpetolin-ui:wasmJsBrowserTest -Pkonpetolin.browserTests=true` 緑（決定②が可なら）
- Konpainter 移行 + ユーザー実機 OK で ✅（PROGRESS 更新・Issue #9 はクローズ参照込み）

## 5. 実施記録（2027-01-01・実装 + 自動ゲート緑、**ユーザー実機確認待ち**）

- `BottomSheet.onClose` + `dismiss()` 集約（§2.1 どおり）。`close`/`setOpen` の KDoc に
  「onClose 発火なし」契約を明記
- `LabeledSlider`（wasmJsMain・public）+ `SliderGuard.kt`（commonMain 純ロジック・
  `sliderWriteDecision`）。library 化で**行クラス既定を `slider-row`/`slider-label` に変更**
  （KP 内部品の既定 `tool-slider*` はアプリ CSS 語彙なのでライブラリに持ち込まない。
  KP 移行時は既定を消して自前クラスを明示引数で渡す）
- テスト: `SliderGuardTest` 6 件（jvm 緑）+ opt-in ブラウザ 8 件緑（実 Chrome。
  step 格子 10+5k へ 237 を書くと読み戻し 235 のスナップ実挙動を固定。
  範囲外 510→range 400・表示 510% 不変）。既存 HashRouter 6 件も緑のまま
- 追記実測: **bump 反復赤が main（v0.3.1）で再発** — bump commit `0bc3302` が
  `BuildInfo.kt` EOF 空行を再導入（CH-1 で直った修正 9cfd215 を含まないピンが原因と
  PROGRESS に既知）。本 PR で 1 行除去を先行コミット（抜本策=修正済タグへのピン切替は P13 の計画中ステップ）
