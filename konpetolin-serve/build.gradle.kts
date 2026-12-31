import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * `:konpetolin-serve` … dev/prod 共通の静的配信サーバ（P5・契約: `doc/kb-serve.md`）。
 *
 * **実装は Ktor（CIO）**。出自は KP `:webServer` の実機証明済みコード（COOP/COEP・明示 MIME・
 * no-cache 規則・`LocalFileContent` の `ETag`/`Last-Modified`/304・更新通知注入）で、そこに
 * KM `:devserver` の規律（引数全部明示・既定ポートに黙って立たない・実バインドポートを必ず
 * ログへ・loopback 既定）を CLI として載せ替えたもの。
 * 2026-12-29 決定変更: 一旦 JDK `HttpServer` で依存ゼロを狙ったが、Safari の SW 更新チェックが
 * `LocalFileContent` 由来の条件付きリクエスト応答に依存していて、自作再実装は実機で
 * 「更新バーが出ない」回帰を起こした（教訓: `doc/kb-serve.md` §3）。
 * Ktor は **JVM の実行ツール専用の依存**で、アプリの klib には一度も載らない
 * （「ライブラリは coroutines を引かない」は klib の約束・ここは適用外）。
 * `app.konpeto.konpetolin:konpetolin-serve` として配り、
 * `app.konpetolin.serve` プラグイン（`serve-gradle/`・別ビルド）が JavaExec で起動する。
 *
 * 引数は全て明示必須・打ち間違いは起動せずに死ぬ（KM `:devserver` 判断 D-118 の継承）。
 * 引数解釈・MIME・html 注入・這い上がり防止は**純関数**にして jvmTest で緑を出す。
 */

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.spotless)
    // 配給（Maven Local・決定 D-U4）。JVM 1 ターゲットなので publication は 1 本（`java` component）
    id("maven-publish")
}

// ktlint のルール値はルートの `extra` から読む（1 箇所置きの約束）
@Suppress("UNCHECKED_CAST")
val ktlintRules = rootProject.extra["ktlintRules"] as Map<String, String>
val ktlintVersion = rootProject.extra["ktlintVersion"] as String

spotless {
    kotlin {
        target("src/*/kotlin/**/*.kt", "src/*/java/**/*.kt")
        ktlint(ktlintVersion).editorConfigOverride(ktlintRules)
    }

    kotlinGradle {
        target("*.gradle.kts")
        ktlint(ktlintVersion).editorConfigOverride(ktlintRules)
    }
}

tasks.matching { it.name.startsWith("spotless") }.configureEach {
    mustRunAfter("clean")
}

dependencyLocking {
    lockMode = LockMode.STRICT
    lockAllConfigurations()
}

kotlin {
    // toolchain は使わない（wasm-dom / shell と同じ判断）。バイトコード目標だけ固定する
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

// `kotlin.jvm` は java プラグインも組む。`compileJava` が実行 JDK（27）既定のままだと
// JVM target 突合で落ちるため、java 側も 17 に揃える（ソースは `.kt` のみで javac は走らない）
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    // Ktor サーバ（KP `:webServer` 実機証明済みの座標・バージョン・CIO エンジン）
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    // slf4j の実装（Ktor のログをコンソールへ）。KP 実証済みバージョン
    runtimeOnly(libs.logback.classic)

    testImplementation(kotlin("test"))
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}
