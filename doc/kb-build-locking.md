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
