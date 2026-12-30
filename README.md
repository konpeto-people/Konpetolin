# konpetolin

Kotlin/Wasm + 実 DOM + Service Worker の **WPA 殻フレームワーク**。
[Konpetomoide](https://github.com/gutugutu3030/Konpetomoide) と
[Konpainter](https://github.com/gutugutu3030/Konpainter) に重複して実在する
「PWA の殻・UI 部品・CSS」を切り出す（計画: [`doc/plan-konpetolin.md`](doc/plan-konpetolin.md)）。

## 入っているもの（P1 時点）

| もの | 状態 |
|---|---|
| `:konpetolin-shell`（KMP・wasmJs + jvm） | 骨格証明のプレースホルダ（実身は P4） |
| 整形（spotless + ktlint）/ 依存ロック STRICT / OSV 監査（`audit`） | 既存リポジトリと同型で稼働 |
| 配給 | `./gradlew publishToMavenLocal` → `app.konpeto.konpetolin:konpetolin-shell` |

予定: `:konpetolin-pwa`（SW 殻・P2）/ `css/`（統一テーマ・P3）/ `:konpetolin-ui`（P4）/
`konpetolin-serve`（サーバ統合・P5）。土台 [`wasm-dom`](https://github.com/gutugutu3030/wasm-dom)
は P2 から `mavenLocal()` 経由で引き、P6 で吸収予定。

## コマンド

```sh
./gradlew build              # 整形検査 + コンパイル + jvmTest
./gradlew audit              # OSV 監査（brew install osv-scanner）
./gradlew publishToMavenLocal  # ~/.m2 へ配る
```

約束・手順は [`agents.md`](agents.md)。進捗は [`doc/PROGRESS.md`](doc/PROGRESS.md)、
教訓は `doc/kb-*.md`（統一テーマの配色: [`doc/kb-theme-palette.md`](doc/kb-theme-palette.md)）。

## ライセンス

本リポジトリは**オープンソース化しない**（ライセンス未付与 = All rights reserved）。
使用ライブラリ・プラグインの通知は [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。
