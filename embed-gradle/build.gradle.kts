/*
 * `app.konpetolin.embed` convention プラグイン（P8・`doc/plan-p8-konpetools-embed.md`）。
 *
 * wasm の**内蔵（embed）配り方**を担う: dist をホストの同梱ディレクトリへ正規化 Sync して
 * SOURCE.txt 来歴を書く（`syncEmbeddedDist`）／再ビルド一致を検証する（`checkEmbeddedDist`）。
 * serve/PWA/css は一切絡ませない（使い方の契約は konpetolin `doc/kb-embed-mode.md`）。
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
        create("konpetolinEmbed") {
            id = "app.konpetolin.embed"
            implementationClass = "app.konpetolin.embed.gradle.KonpetolinEmbedPlugin"
        }
    }
}
