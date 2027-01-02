# kb-build-locking — 依存ロックと publish の落とし穴

出典タスク: P1（2026-12-29 実測）。進捗は `doc/PROGRESS.md`。

## B-1 STRICT ロック + KMP の maven-publish は「build の `--write-locks`」では揃わない

- **症状**: `./gradlew build --write-locks` が緑でも、`./gradlew publishToMavenLocal` が
  `Configuration cache state could not be cached … GenerateMavenPom` の裏で
  `Locking strict mode: Configuration ':konpetolin-shell:jvmRuntimeClasspath' is locked but does not have lock state` で落ちる。
- **原因**: KMP の publish は POM 依存書き換え（`DefaultPomDependenciesRewriter`）で
  **runtime classpath を解決**する。`build` はその経路を通らないので、ロック生成の網から漏れ、
  STRICT が「ロック状態が無い設定あり」で弾く。エラーが見た目 CC のシリアライズエラーに化ける
  （実体は中の `TypedResolveException`）ので、`--stacktrace` で中身を見るとよい。
- **手順（正）**: ロックの生成・更新は 3 本を揃えて打つ。
  ```sh
  ./gradlew build --write-locks
  ./gradlew dependencies --configuration buildTooling --write-locks
  ./gradlew publishToMavenLocal --write-locks
  ```
- 教訓: **ロックの網は「解決する経路」単位**。ビルドが緑でも publish / 別 configuration の
  解決は別経路（`buildTooling` を OSV 網に足したのと同一構造の穴）。

## B-2 参考（継承済みの既存教訓）

- `clean` と `build` を 1 行で繋ぐと spotless が `NoClassDefFoundError`（wasm-dom 実測・継承）。
- osv-scanner は `.gitignore` を従うので `build/` を ignore したままにする（wasm-dom 実測・継承）。

## B-3 `audit` のロックファイル番人リストは module 追加時に漂移する

出典タスク: chore/audit-scan-coverage（2026-12-31 実測）。

- **症状**: `audit` タスクの explicit な `lockfiles` 一覧が、後から増えた
  `konpetolin-dom` / `embed-gradle` / `icon-gradle` を知らないままだった。
  実体スキャンは `osv-scanner scan source --recursive` が全 `gradle.lockfile` を拾うので
  **監査結果は正しいまま、番人だけが空洞化**していた（該当ロックが消えても「無い」と気づけない）。
- **教訓**: 一覧は「無いと赤にする」番人なので、**module / 別ビルドを足したら
  `build.gradle.kts` の `lockfiles` にも足す**（再発防止はコード内コメント + `agents.md` 規約）。
  glob 導出にすると「そもそも無い」を検出できないので explicit のままが正しい。
- **負荷確認のやり方**（コミット済みロックを汚さない）: リポジトリ内に未追跡の
  `.load-check/gradle.lockfile` を作り（`log4j-core:2.14.1`）、`./gradlew audit` が
  GHSA-jfh8-c2jp-5v3q（CVSS 10.0）と日本語案内で赤になるのを見て `rm -rf` する。
  2026-12-31 実測で検出・片付け（`git status` clean）確認済

## B-4 spotless の「別ビルド整形引き取り」target も同じく漂移する（出典 P19・2027-01-02 実測）

- `icon-gradle` は `build.gradle.kts` のコメントで「整形はルート spotless が引き取る」と
  宣言していたが、ルートの `kotlin`/`kotlinGradle` target に icon-gradle が**載っていなかった**
  （pwa/serve/embed/release の 4 本のみ）。載っていない間、icon-gradle の src はどの ktlint も
  通っていない状態だった（B-3 と同じ「explicit 一覧の追加漏れ」病）。
- P19 で target に `icon-gradle/src/**/*.kt` と `icon-gradle/*.gradle.kts` を追加。
  **別ビルドを足したら audit の lockfiles と spotless target の両方**に載せる（agents.md 規約）。
