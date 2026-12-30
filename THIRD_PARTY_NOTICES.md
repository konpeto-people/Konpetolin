# サードパーティ通知（Third-Party Notices）

このリポジトリが使用しているライブラリ・プラグインの一覧。**本リポジトリ自体には
ライセンスを付与していない**（非オープンソースの方針・無記載 = All rights reserved）。

依存の正確な集合は各 `gradle.lockfile`（STRICT ロック・コミット済み）が正。
ここは人間向けの要約で、バージョン源は `gradle/libs.versions.toml`。

## 配布物に載る依存（ランタイム）

配給は `maven-publish` による**薄い jar / klib**（shade・fat-jar 無し）。読む側が
Maven Central から各依存を**元のライセンスのまま自分で解決**するため、この repo での
LICENSE・NOTICE 同梱義務は発生しない。下表は透明性のための記載。

### `:konpetolin-dom` / `:konpetolin-shell` / `:konpetolin-ui`（klib・wasmJs + jvm）

| 依存 | バージョン | ライセンス |
|---|---|---|
| `org.jetbrains.kotlin:kotlin-stdlib` | 2.4.21 | Apache-2.0（+ Kotlin ランタイムのリンク例外） |
| `org.jetbrains.kotlinx:kotlinx-browser` | 0.5.0 | Apache-2.0 |
| `org.jetbrains.kotlin:kotlin-test`（テストのみ） | 2.4.21 | Apache-2.0 |

### `:konpetolin-serve`（JVM jar・dev/prod 配信サーバ）

| 依存 | バージョン | ライセンス |
|---|---|---|
| `io.ktor:ktor-server-core` / `ktor-server-cio`（と ktor 推移依存一式） | 3.5.0 | Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core`（Ktor 経由） | 1.11.0 | Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-io-core`（Ktor 経由） | 0.9.0 | Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-serialization-core`（Ktor 経由） | 1.11.0 | Apache-2.0 |
| `com.typesafe:config`（Ktor 経由） | 1.4.8 | Apache-2.0 |
| `org.slf4j:slf4j-api` | 2.0.18 | MIT |
| `ch.qos.logback:logback-classic` / `logback-core` | 1.5.34 | **EPL-2.0 / LGPL-2.1 のデュアル**（読む側が選択可） |
| `junit:junit`（テストのみ） | 4.13.2 | EPL-1.0 |

## ビルド時のみ（配布物に載らない）

| もの | バージョン | ライセンス |
|---|---|---|
| Kotlin Multiplatform / JVM Gradle プラグイン | 2.4.21 | Apache-2.0 |
| `com.diffplug.spotless`（整形） | 8.7.0 | Apache-2.0 |
| `com.pinterest.ktlint:ktlint-cli`（整形エンジン・`buildTooling` でロック） | 1.8.0 | MIT |
| osv-scanner（`./gradlew audit`・brew で外部インストール） | — | Apache-2.0 |
| convention プラグイン（`pwa-gradle` / `serve-gradle` / `embed-gradle` / `icon-gradle`） | — | 外部依存ゼロ（`kotlin-dsl` の gradleApi と組込み Kotlin のみ） |
| `gradle/wrapper/gradle-wrapper.jar` | — | Gradle（Apache-2.0）のラッパー再配布は明示的に許可されている |

## アセット・フォント

- `css/`・`pwa/sw/sw.js.template`・`pwa/shell/sw-client.js`・`doc/mascot.png` はすべて自作。
- **M PLUS Rounded 1c**（`css/tokens.css` の字の約定）: OFL 1.1。**この repo はフォント
  ファイルを同梱しない**（`@font-face` と TTF 同梱は読むアプリ側）。フォントを再配布する
  アプリ側では OFL.txt の同梱が必須
  （著作権表示: `Copyright 2016 The Rounded M+ Project Authors.`）。
- `preview/` はローカル作業ディレクトリ（`.gitignore` 済み・追跡ファイル 0・GitHub の
  履歴に存在しない）。

## 将来の注意

`konpetolin-serve` を **fat-jar / シェードで単体配布するときだけ**、同梱する各 Apache-2.0
依存のライセンス文・NOTICE の保持義務が発生する（その段階でこの種の同梱物を足す）。
