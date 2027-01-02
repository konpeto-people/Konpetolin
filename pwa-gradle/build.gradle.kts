/*
 * `app.konpetolin.pwa` convention プラグイン（P2・契約: `doc/kb-pwa-shell.md`）。
 *
 * 中身は `generateServiceWorker` 1 本: dist 全ファイルの SHA-256 から `sw.js` を焼き、
 * バージョン（cache 名）を埋め、`sw-client.js` を dist へ同梱コピーする。ロジックは
 * Konpetomoide / Konpainter の実証済みコピペの集約で、挙動は同一（教訓: `doc/kb-pwa-shell.md`）。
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
        create("konpetolinPwa") {
            id = "app.konpetolin.pwa"
            implementationClass = "app.konpetolin.pwa.KonpetolinPwaPlugin"
        }
    }
}

// 純ロジック（NameBake・P20）の単体テスト。icon-gradle と同じ配線（ビルドツール自身のテストは
// この別ビルドの中に置く）
dependencies {
    testImplementation(kotlin("test"))
}

tasks.withType<Test> {
    useJUnitPlatform()
}
