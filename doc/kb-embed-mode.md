# kb-embed-mode — wasm 成果物の「内蔵（embed）配り方」契約（P8・2026-12-29）

PWA（SW・manifest・更新バー）を使わず、**ビルド成果物をホストアプリに同梱してホストのサーバで
配る**使い方の契約。初の実例は konpetools プレゼンフロント（K/N .app の
`Resources/PresentationWeb` を `--lt-serve` が配る・M26）。規約プラグインは
`app.konpetolin.embed`（`embed-gradle/`・別ビルド・`./gradlew -p embed-gradle build`）。

## 契約（konpetolin 側が守るもの）

- **正規化レイアウト**: dist（flat 想定）から `index.html` だけ直下、それ以外は `assets/` 以下へ
  名前で寄せる（規則の唯一の定義はプラグインの `eachFile`。`checkEmbeddedDist` の期待値も同じ規則）
- **SOURCE.txt 来歴**: `syncEmbeddedDist` が書く（生成者・時刻・アプリ側の provenance ライン）。
  **ビルド成果物ではない**ので照合からは常に除外
- **決定的ビルド前提**: 再ビルドがバイト一致であることが照合の土台（konpetools M26 P1 実測済）。
  照合は「上書きしない・差分を出す」― konpetools 教訓「ズレたら理由をレビューする」をタスク化
- **`checkEmbeddedDist` は `syncEmbeddedDist` に依存しない**: 検証が同梱先を書き換えてはいけない。
  distTask だけ依存して dist を作り比べる
- **excludes**: `*.map` などを同梱からも照合期待値からも同時除外する（konpetools は sourcemap を
  同梱しない実運用）
- **SW・PWA・css は絡まない**: mime（`wasm → application/wasm`）・配信・キャッシュ戦略は
  **ホスト側責務**。konpetolin-serve/pwa-gradle はこの経路では使わない（使わないことが契約）

## 読む側の配線（konpetools 実例・includeBuild 配給）

```kotlin
// settings.gradle.kts（Kmp/ ルートからの相対に注意）
pluginManagement { includeBuild("../../konpetolin/embed-gradle") }

// :web の build.gradle.kts
plugins { id("app.konpetolin.embed") }
konpetolinEmbed {
    distDir.set(layout.buildDirectory.dir("dist/wasmJs/productionExecutable"))
    outputDir.set(rootProject.projectDir.resolve("../Resources/PresentationWeb"))
    excludes.set(listOf("*.map"))
    provenance.set(listOf("built-from: Kmp/:web (Kotlin/Wasm)", "konpetolin-dom: 0.2.4", "kotlin: 2.4.21"))
}
```

- プラグインは **includeBuild 配給**（serve-gradle と同じ型）。`publishToMavenLocal` は不要で、
  klib 変更が無い限り konpetolin バージョンを上げる必要もない（P8 で判明・計画の「0.2.5 公開」は不要だった）

## 実測（P8-① スモーク・konpetools 実データ 2026-12-29）

- `syncEmbeddedDist` → 手作業コピー済みの `Resources/PresentationWeb` と **SOURCE.txt 以外完全一致**
- `checkEmbeddedDist` → `OK: 内蔵成果物は再ビルドと一致（4 files）`
- 改竄注入（`web.js` に 1 行足す）→ `内容差: assets/web.js` で **BUILD FAILED**（検出 OK・上書きせず）
- 橋（wasm-dom `feature/present-bridge-apis` の 9 ファイル）は konpetolin-dom とコメント/package 名を
  除き**バイト一致**（機械突合 0 行差）。内蔵経路でも konpetolin-dom 座標でそのまま動く見込み

## 落とし穴（実測で踏んだ/踏みかけたもの）

- **E-1 `Action<T>` の receiver**: kotlin-dsl プラグインでは `eachFile { name/path }` は
  `FileCopyDetails` に解決される（タスクの `name` ではない）。kotlin-dsl の sam-with-receiver の
  性質。素の Kotlin コンパイラ設定だと `it.name` が必要になるので、kotlin-dsl 前提であることだけ
  意識する
- **E-2 コメント内の `assets/**`**: Kotlin のブロックコメントはネストするため、KDoc に
  `assets/**` と書くと unclosed comment になる（日本語ドキュメント慣習の glob をコメントに書くとき要注意）
- **E-3 dist の sourcemap**: Kotlin/Wasm の dist には `web.js.map` が出る。ホストが同梱しない
  ファイルは `excludes` に明示しないと check が「余剰」で落ちる（仕様と照合のズレを plugins 側で
  黙って吸収しない設計）

## 判断記録（P8・2026-12-29）

- **`serveEmbeddedDev`（ブラウザ計測用の簡易配信）は当面足さない**: konpetools は
  lt-check/CDP と `--lt-serve --lt-webroot` で計測済。必要と言うアプリが現れた日に P7 宿題行き
- SOURCE.txt の git rev 載せ（来歴の厳密化）は未実施。タイムスタンプは決定的ビルドの diff を
  壊さないよう **SOURCE.txt 側にだけ**載る設計（check は SOURCE.txt 除外）
- **Konpetolin private 維持で全経路成立**（配給 mavenLocal + includeBuild のローカル経のみ・
  GitHub をビルドが見ない）。CI 配給（P7）実施時も private+PAT 構成が可能。
  副次教訓: private リポジトリ名/URL は public 側（wasm-dom README 退役宣言）に漏らさず
  テキスト表記にする（404 で存在がバレる・wasm-dom `f5d2bb9`）
- 座標差替の成果物 diff は wasm ハッシュのみ・**-1411B**（`app.konpetolin.*` 文字列が旧
  `app.konpeto.konpetomoide.webapp.*` より短い＝実体同一の傍証）
