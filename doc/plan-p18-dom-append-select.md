# plan-p18 — dom: `appendSelect` / `appendOption`（ドロップダウンの足場）

出典: Issue #17（Konpetomoide K26・撮影日時・場所の出力反映で select を手組みした際の実体験が由来）。
ブランチ: `feat/issue-17-dom-append-select`。

## 1. 目的

`konpetolin-dom` の `app.konpetolin.dom`（`Elements.kt`）に、`appendDiv` / `appendImg`
と同じ「**作って appendChild して返す**」契約の select ヘルパーを 2 本足す。

- `fun HTMLElement.appendSelect(className: String = ""): HTMLSelectElement`
- `fun HTMLSelectElement.appendOption(label: String): HTMLOptionElement`

背景の穴（Issue #17 に実測記録、Konpetomoide `21f8441`）:

1. `createElement` 後 `appendChild` せずに return すると要素が DOM に載らない
   （select だけ手組みだと契約が違う → 見出しと矢印 span だけ出てセレクト本体が invisible）
2. 既定選択は **option を select の子にしてから** `selectedIndex` で決める
   （挿入前に `option.selected` を立てるのはブラウザにより揺れる）
3. `HTMLSelectElement` / `HTMLOptionElement` への `unsafeCast` が要る

## 2. 手順

1. `Elements.kt` に 2 本を追加（private `createElement(tag, className)` を再利用し、
   append 契約を同じ実装から保証する）。KDoc に穴 2（`selectedIndex` は append 後）を書く。
2. `konpetolin-dom/build.gradle.kts` の wasmJs browser test を
   `enabled = false` のハード無効から **konpetolin-ui と同じ opt-in** に改訂
   （`-Pkonpetolin.browserTests=true` で走る・既定は無効のまま・BT-1/D-12 の型）。
3. 契約を守る歯として opt-in ブラウザテストを追加
   （`konpetolin-dom/src/wasmJsTest/…/dom/`・射程は実ブラウザ挙動のみ）:
   - `appendSelect` の返りが親に載っている（`querySelector` で取れる・className 付き）
   - `appendOption` の返りが select の子になり `options.length` が増える・text が出る
   - option append 後に `selectedIndex` を置くとその選択肢が選択される
4. ゲート: `./gradlew build` 緑 →
   `./gradlew :konpetolin-dom:wasmJsBrowserTest -Pkonpetolin.browserTests=true` 緑（実 Chrome）。
5. Issue #17 へ結果を報告（PR 参照）。**CSS（caret 矢印）は射程外**（Issue 注記どおり・
   `select.css` 正書化は将来タスク。アプリ側 markup 契約は据え置き）。

## 3. 完了条件

- 2 本が `Elements.kt` の既存ヘルパと同じ契約・同じスタイル（日本語 KDoc）で存在する
- `./gradlew build` 緑（spotless + jvmTest。browser test は既定無効のまま）
- opt-in ブラウザテストが緑（実行記録を PR / Issue に残す）
- 読む側（KM `appendCaptureSelect`）の置換は**本タスクの射程外**（アプリ側 PR で行う）

## 4. リスク・制約

- konpetolin-dom の browser test を初走行させる（konpetolin-ui の BT-1 配線と同じ形なので
  新規依存は無い。lockfile 漂移が無いことを確認）
- `appendOption` の receiver を `HTMLSelectElement` にするのは Issue 指定どおり。
  他要素への option 注入（`datalist` 等）は要求が出てから
- caret の CSS 正書化をここに混ぜない（Issue 注記: 見た目はアプリ側のまま）
