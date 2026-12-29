import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * `:konpetolin-serve` … dev/prod 共通の静的配信サーバ（P5・`doc/plan-p5-serve-unify.md`）。
 *
 * **依存ゼロの JDK `com.sun.net.httpserver.HttpServer`**（判断 §2: Ktor を降ろす。静的ファイル +
 * ヘッダ制御だけなのに ktor/logback/OSV 除外を抱えていた両アプリの荷物を下ろす）。
 * Kotlin stdlib 以外の依存を持たない。`app.konpeto.konpetolin:konpetolin-serve` として配り、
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
    testImplementation(kotlin("test"))
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}
