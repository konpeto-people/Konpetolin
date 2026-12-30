/*
 * `app.konpetolin.release` … P13 リリース管理共通化のツールビルド（親 plan §3）。
 *
 * - `app.konpetolin.release` … 純ロジック（semver 統合・ゲート判定・バージョン源 read/write・toml pin 読取）
 * - tool タスク（`releaseGate` / `releaseBump` / `releaseYmlRender` …）と consumer プラグインは B2/B7 で追加
 *
 * 整形はこのビルドでは走らせない（konpetolin ルートの spotless target がこの src を洗う）。
 */

plugins {
    `kotlin-dsl`
}

// kotlin-dsl の解決用。外部依存は積まない（gradleApi と組込み kotlin のみ。テストは組込み kotlin の kotlin-test）
repositories {
    mavenCentral()
}

dependencies {
    testImplementation(kotlin("test"))
}

gradlePlugin {
    plugins {
        create("konpetolinRelease") {
            id = "app.konpetolin.release"
            implementationClass = "app.konpetolin.release.KonpetolinReleasePlugin"
        }
    }
}

// konpetolin と同じ約束: STRICT ロック（解決が 0 個でも「ロックが無い」を通さない）
dependencyLocking {
    lockMode = LockMode.STRICT
    lockAllConfigurations()
}
