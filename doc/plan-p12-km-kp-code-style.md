# plan P12: KM・KP コードの kotlin-code-style 化（⬜ 未着手・P11 完了後）

起票 2026-12-30。ユーザー決定（P11 §5 ④）: 「以後いじることを許可。ただし kotlin-code-style
にのっとって実装を行うこと。**のちにこのリポジトリについても kotlin-code-style で修正することを
プランに加えたい**」

## 対象と検査項目（skill `kotlin-code-style` のセルフレビュー準拠）

- **KM**（`konpetomoide/webapp/src/wasmJsMain/kotlin` — screens/components/editor の 40+ ファイル）と
  **KP**（`konpainter/webDom/src/wasmJsMain/kotlin` — App/AppUi* 分割済み群）
- クラス・関数・プロパティの**日本語 KDoc**（意図と役割。`@param`/`@return`/`@receiver` 必須）
- クラスに属さない関数を**拡張関数・拡張プロパティ**へ（`XxxExtensions.kt` へ集約）
- `try/catch` 廃止 → **`runCatching` + `fold`/`orElseGet`**（失敗ブランチ明示）
- **400 行目安の責務分割**（分割は宣言の移動のみ・挙動不変）

## 進め方（予定）

1. 対象ファイルの棚卸し（行数・public 宣言・try/catch 残存の一覧表 → 番号付き重複表の様式で提示）
2. **1 バッチ=1 ファイル群**、挙動不変のリファクタ（ビルド+既存テスト緑+主要画面 CDP スクショ突合）
3. 既存のアプリ内教訓コメント（`//` の実測記録・E-10/LF-2-2 等）は**意図コメントとして KDoc へ昇格**、
   歴史事実は書き換えない（konpetolin kb と同じ作法）

ゲート: KM/KP 各 build 緑（KP は `wasmJsTest AppMountTest`）・実機確認はユーザーと相談
（見た目不変の約束なのでスクショ突合で代替可）。

## 棚卸し結果（2026-12-30 実測）

| リポジトリ | try/catch（main） | 400 行超 | companion object | 所感 |
|---|---|---|---|---|
| konpetolin | serve Main 2（Signal の try/finally は catch 無し＝規則対象外） | IdbGlue 475 / Elements 431 / Signal 428 / RtcGlue 400 | 0 | API は既に拡張+top-level の形。残りは serve と IdbGlue だけ |
| KM | PrintPreviewState 1 / ExportPng 1 | PageGestures 459 / SurfaceProbe 443 / StripDragController 424 / ImageProbe 415 | shared/domain 群（Photo/Album/Transform/KonpeZip） | shared の public は iOS/Swift が読む可能性→public の形は変えない |
| KP | DebugTelemetry 3 / WebLocalStorage 2（+ AppMountTest 12＝テストハーネスは射程外） | App 490 / AppRuntimePaintGestures 436 / StrokeCleanerControllerSelection 422 | KonpeZip 系 | AppRuntime*/AppUi* の extension 分割流儀が既に根付いている |
| プレゼン | 範囲内: PresentationRuntime 3 / PresentationHTTP 2 / Mic 1（範囲外 macos 機能にさらに多数） | **Host 1245** / PresentationAPI 675 / PresentationModels 572 / Spike 568（範囲外に SettingsFormWindow 1125・TilingModule 915 等） | PresentationAPI/Models/HistoryStore | **プレゼン関係に射程を絞る**（bind/Tiling/設定窓等のデスクトップ機能は backlog 届出） |

## 実施記録（2026-12-30）

- **konpetolin 分 済**（`6ea5e86`）: serve Main の try/catch 2 → runCatching+fold（従来 catch した
  例外型以外は再スローする仕分けで挙動厳密保持）。IdbGlue 475 → 責務 3 分割
  （宣言 `IdbGlue.kt` / 完了待ち・読み直し `IdbAwait.kt` / `window.JSON`・`Date` の橋 `JsGlobalsGlue.kt`・
  同一 package で呼び出し側無変更）。**Elements 431 / Signal 428 / RtcGlue 400 は分割せず**
  （単一責務。skill の「行数減らしだけの分割はしない」）
- **KM / KP / プレゼン 分**: 並行作業者（subagent）に委譲。挙動不変・public シグネチャ不変
  （呼び構文が変わる移動は repo 内 grep+コンパイル担保のみ）・触った宣言の KDoc・テスト変更禁止の
  制約で実行中。ゲート緑の確認とコミットは本セッションでやる
- **KP 分 済**（`7eae175`・緑確認済）: App.kt 490 を宣言移動分割（状態入れ物 `AppRuntime.kt` +
  組立手順 App.kt 112 行）。拡張/top-level 化 7 件（`compositePreview`/`allLayerCanvasEdits`→
  `StrokeCleanerState` 拡張＝真のレシーバーは状態側・`rgbColorFrom`→拡張プロパティ 等）。
  **教訓: KP の try/catch 5 箇所はすべて `js()`/`@JsFun` 内 JS 文字列**（Kotlin の runCatching は
  wasm 境界を越えて使えない＝JS 例外の型/タイミングが変わるので変換対象ゼロ）。AppRuntimePaintGestures
  427/ControllerSelection 422 は単一状態機械・密集 use-case のため「行数目的の分割はしない」で同居維持。
  ゲート: build 緑・wasmJsBrowserTest 139+jvmTest 131 全緑
- **KM 分 済**（`be8fc9f`・緑確認済）: SurfaceProbe 443→329+`SurfaceProbeFixture`、ImageProbe 415→290+
  `AvifEncodeProbe`（magic バイト判定の独立責務）。拡張/top-level 化 15 本超（`drawItem` 群→`Canvas2dDraw`
  拡張・`distanceTo`/`isUiTarget`/`thumbIndexAt` 等）。`getOrDefault(false)` 黙り込み 2 箇所を fold に
  （失敗=false=化けファイル防止側と明示）。見送り: PageGestures 459/StripDragController 424 は単一
  ジェスチャ状態機械、`mount*` 組み付け規約の public は不変。ゲート: build 緑・jvmTest 274 全緑
- **プレゼン分 済**（konpetools `0f25349`・緑確認済）: **Host.kt 1245→8 ファイル分割**（入口/HostMount
  状態と生命線/HostDom/HostRender/HostShare/HostExport/HostSse/HostBridge・同 package 宣言移動のみ・
  作業者が元コードとの逐語照合スクリプトで本体一致を確認）。Spike 568→267+`SpikeRtc`。core/api から
  JSON パース/handlers 13 本（`PresentationApi` の internal 拡張）/responses を分割。try/catch→runCatching
  （PresentationHTTP は IAE 選別再スローで同一・funnelLocked の try/finally は温存）。**内蔵成果物再ビルド
  込み**（checkEmbeddedDist OK・差分は wasm 名ハッシュと `$mountHost$`→`$HostMount$` シンボル名のみ、
  JS Interop 286 キーと画面文字列集合は完全一致）。ゲート: core/contract macosArm64Test 緑・shell/web
  compile 緑。**ユーザー実機推荐**: lt-serve を再起動（GUI ターミナル）して司会/参加画面の目視か
  check-browser（古い lt-serve は起動時読みの旧バンドルを配り続ける点に注意）
- **第 1 バッチ ✅（2026-12-30 ユーザー確認 OK）**: KM AVIF 書き出し実機+プレゼン新バンドル目視通過。
  残 backlog（第 2 バッチ候補）は上の表のとおり: ItemNode/SettingsScreen 375 行台・AutosavePolicy 拡張化
  （テスト同時）・probe 重複整理・ポインタキャプチャ 8 箇所集約（実機 1 回要）・macOS デスクトップ機能一式・
  KP PaintGestures 状態集約（D-AS4 見直し=設計変更・実機必須）
