/*
 * `app.konpetolin.serve` convention プラグイン（P5・`doc/plan-p5-serve-unify.md`）。
 *
 * タスク 2 本（`serveDev` / `serveProd`）を登録するだけ。中身のサーバは
 * `app.konpeto.konpetolin:konpetolin-serve`（konpetolin 側モジュール・mavenLocal 配給）を
 * JavaExec で起動する — サーバをアプリのビルドに引き込まない（KP `:webServer` の遺跡を消す形）。
 *
 * 整形はこのビルドでは走らせない（konpetolin ルートの spotless target がこの src を洗う）。
 */

plugins {
    `kotlin-dsl`
}

// kotlin-dsl の解決用。外部依存は積まない（gradleApi と組込み kotlin のみ）
repositories {
    mavenCentral()
}

// konpetolin と同じ約束: STRICT ロック（解決が 0 個でも「ロックが無い」を通さない）
dependencyLocking {
    lockMode = LockMode.STRICT
    lockAllConfigurations()
}

gradlePlugin {
    plugins {
        create("konpetolinServe") {
            id = "app.konpetolin.serve"
            implementationClass = "app.konpetolin.serve.gradle.KonpetolinServePlugin"
        }
    }
}
