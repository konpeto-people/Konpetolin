# plan-p1-repo-skeleton — konpetolin 骨格（P1）

作成: 2026-12-29。親計画: `doc/plan-konpetolin.md`。進捗: `doc/PROGRESS.md` P1。

## 1. 目的

konpetolin を「ビルド・整形・監査・mavenLocal 配給が一通り回る骨格」として立ち上げる。
以後の Phase（P2 の PWA 殻 / P4 の Kotlin 層）が**乗るだけで済む土台**までを P1 の範囲とする。
機能の実装（SW・部品・CSS）は P1 ではやらない。

## 2. 手順

1. **Gradle wrapper / 整形設定を wasm-dom からコピー**（gradle 9.8.1 / .editorconfig / .gitignore）。
   既存リポジトリと同型にしてバージョン ping-pong を避ける。
2. **settings.gradle.kts**: `rootProject.name = "konpetolin"` + `include(":konpetolin-shell")`。
   リポジトリは google / mavenCentral / gradlePluginPortal のみ（wasm-dom 依存は P2 で `mavenLocal()` を足す）。
3. **gradle/libs.versions.toml**: kotlin **2.4.21**（アプリ・土台と一致が命）/ spotless 8.7.0 /
   ktlint 1.8.0 / kotlin-test。`kotlinx-browser` は**API が DOM 型を返す時点（P4）で足す**（今は不要）。
4. **gradle.properties**: `group=app.konpeto.konpetolin` / `version=0.0.1` / config cache /
   daemon ヒープ（wasm コンパイル用）。
5. **ルート build.gradle.kts**: spotless（ktlintRules はルート extra に 1 箇所だけ置き module が読む・
   Konpetomoide と同じ作法）+ `buildTooling` resolvable 設定（OSV 網に spotless/ktlint を載せる）+
   dependencyLocking STRICT + `audit`（osv-scanner・日本語案内付き）。
   `audit` は `check` に絡げない（ネットワーク必須・wasm-dom と同じ判断）。
6. **:konpetolin-shell（プレースホルダ 1 個）**: KMP `wasmJs`（browser test 無効・opt-in 宣言）+
   `jvm`（jvmTarget 17・toolchain 不使用）+ `maven-publish`。中身は package 確認の最小 1 ファイル +
   commonTest スモーク 1 本（「wasm klib と jvm が両方組める・jvmTest が緑」の証明が目的）。
   package は決定 D-U1 のとおり **`app.konpetolin.*`** で始める。
7. **osv-scanner.toml**: wasm-dom の logback 3 件除外を同理由で継承（buildTooling が同じ ktlint を引くため）。
8. **README.md / agents.md**: コマンド・バージョンの約束・配給（mavenLocal）・doc 慣習（progress-flow）を短く。
9. **生成・確認**: `./gradlew build --write-locks` →
   `./gradlew dependencies --configuration buildTooling --write-locks` →
   `./gradlew build audit publishToMavenLocal`。

## 3. 完了条件

- `~/.m2/repository/app/konpeto/konpetolin/konpetolin-shell{,-jvm,-wasm-js}/0.0.1/` に配付物が出る。
- `./gradlew build` 緑（spotless・jvmTest 含む）／`./gradlew audit` 緑／`publishToMavenLocal` 成功。
- `gradle.lockfile`（ルート・module）がコミット済みで STRICT を通る。
- ユーザーが実物を見て OK を返す（✅ はそのあと）。

## 4. リスク

- **kotlin 2.4.21 の一致**: アプリ・wasm-dom・konpetolin の 3 箇手を上げる日は同じ日。
  機械突合は無い（P7 の宿題）。カタログ先頭に注記で明文化する。
- **STRICT ロック**: 生成前に素で `build` すると「ロックが無い」で落ちる。手順どおり `--write-locks` から。
- **空に近い publication**: `-wasm-js` klib がほぼ空になるのは P1 では想定内（P4 で実身が入る）。
