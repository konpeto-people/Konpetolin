# plan P12: KM・KP コードの kotlin-code-style 化（⬜ 未着手・P11 完了後）

起票 2026-12-30。ユーザー決定（P11 §5 ④）: 「以後いじることを許可。ただし kotlin-code-style
にのっとって実装を行うこと。**のちにこのリポジトリについても kotlin-code-style で修正することを
プランに加えたい**」

## 対象と检查項目（skill `kotlin-code-style` のセルフレビュー準拠）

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
