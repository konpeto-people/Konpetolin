# plan-p4-kotlin-layers — Kotlin 層（起動足場・UI 部品）と Konpainter 部品化（P4）

作成: 2026-12-29。親計画: `doc/plan-konpetolin.md` §3。進捗: `doc/PROGRESS.md` P4。
クラス語彙の基準: `doc/kb-css-vocabulary.md`（P3 確定）。

## 1. 目的

KP の App.kt（1,918 行）に inline 建設されている UI 部品を konpetolin の Kotlin 部品へ移し、
「1 部品 = 1 ファイル + `--kl-*` クラス」の型をアプリから使えるようにする。

**親計画からの范围調整**（記録）: hash ルータは **P6（KM 移行）へ移動**。
KP は単画面でルータの実機検証ができず、「実機で確認できる段階しか進めない」（親 §5）に反するため。
純 route 解析 + Router の移動は KM の `nav/AppRoute.kt` / `router/Router.kt` をテストごと移す形で P6 にやる。

## 2. 作るもの

- konpetolin に **`:konpetolin-ui`** 新設（KMP・wasmJs+jvm・`maven-publish`）。土台 **wasm-dom を初依存化**
  （`mavenLocal()` を settings に追加・カタログに `app.konpeto.konpetomoide:wasm-dom`。決定 D-U1=C の P2〜P5 側）。
- 部品（`app.konpetolin.ui`・wasm-dom の Elements ヘルパで組む・DOM 構造は P3 の語彙準拠）:
  - `SegmentedToggle.kt` … KP の同名片段化コンポーネント（ピル・スライドジェスチャ）を**移設**（KP から削除）
  - `BottomSheet.kt` … `sheet-scrim/sheet/sheet-header/sheet-title/sheet-hint/sheet-actions` の建設 + open/close 操作
  - `Dialog.kt` … `dialog-overlay/dialog-card/dialog-title/dialog-message` + ボタン列 + カスタム body
  - `Buttons.kt` … `buttonPrimary/buttonGhost` の生成ヘルパ（クラス語彙の正書）
- **`:konpetolin-shell`** に起動足場（wasmJs）: `konpetolinBoot { }` ＝ `elementById("root")` +
  `runCatching { mount }` + 失敗時 `boot-error` 1 行（D4 の型をそのまま枠組み化）。
- バージョン: リポジトリ全体を **0.1.0** へ（`konpetolin-shell` 0.0.1 は骨格証明のみ。実身入りは 0.1.0）。

## 3. 手順

1. 上記を konpetolin に実装し `publishToMavenLocal`（3 本セットの `--write-locks` 手順・B-1）。
2. **KP 移行**（`feat/konpetolin-pwa-shell` 継続）:
   - catalog に `konpetolin-shell` / `konpetolin-ui`（0.1.0）・webDom 依存追加
   - `Main.kt` を `konpetolinBoot` 使用に置換（`installWebPainterPlatform()` はフック内で維持）
   - `SegmentedToggle.kt` を削除し konpetolin-ui 版へ（使用箇所 2 箇所の import のみ変更）
   - パラメータシート建設（App.kt の `sheet-scrim` 群）を `BottomSheet` へ、
     保存完了・読込確認ダイアログ（`dialog-*`）を `Dialog` へ置換。
     **custom body を持つ import ダイアログとレイヤー行はアプリ側に残す**（ドメイン密着）
   - KP の styles.css 側のレイアウト上書き（`.sheet` の max-height 等）はそのままcascade で勝つ（皮膚は konpetolin、幾何はアプリ）
3. 検証: konpetolin `build`/`audit`/`-p pwa-gradle build` 緑、KP `:webDom:build`（jvmTest 緑）+ dist 焼き。

## 4. 完了条件

- KP の App.kt から sheet/dialog/toggle の建設コードが減り、`konpetolin.ui.*` の呼出になる。
- KP が `app.konpeto.konpetolin:{shell,ui}:0.1.0` でビルド・dist 焼成できる。
- **実機確認（ユーザー）**: トグル（2 箇所・スライド選択）、パラメータシート（開閉・スライダー）、
  保存完了/読込確認ダイアログ、起動失敗表示の退行なし。

## 5. リスク

- **DOM 構造の一致**: 部品が出すクラス/入れ子が KP の既存 CSS（レイアウト上書き）と噛み合わないと
  見た目が崩れる。KP 側の CSS は触らず、部品が KP と同じ構造を出す側に合わせる。
- **wasm-dom のバージョン一致**: KP が引いている 0.2.1 と konpetolin が引くバージョンを揃える（同じ ~/.m2）。
- **klib バージョン一致**: konpetolin も kotlin 2.4.21 のまま（catalog 注記どおり）。
- 部品 API の作り過ぎ（ponytail 注意）: KP が今使っている形以上には作らない。
