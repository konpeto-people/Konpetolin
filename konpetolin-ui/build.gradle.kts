@file:OptIn(ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * `:konpetolin-ui` … 実 DOM の UI 部品（P4）。
 *
 * 「1 部品 = 1 ファイル + `--kl-*` クラス語彙」（辞書: `doc/kb-css-vocabulary.md`）。
 * 部品の DOM 構造は KP / KM の実証済み構造に一致させる（アプリ側 CSS のレイアウト上書きが
 * そのまま噛むため）。皮膚（色）は `css/components.css`、幾何（サイズ等）はアプリ側の分工。
 *
 * **アプリの型を知らない**のが境界（親計画 §2・wasm-dom の約束の継承）。
 */

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.spotless)
    // 配給（Maven Local・決定 D-U4）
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
    /*
     * target 構成は wasm-dom と同じ wasmJs + jvm。既定は browser test 無効のまま（D-12 の型を維持・
     * 通常の build/CI は Chrome 不要）。`location.hash` / `hashchange` のような**実ブラウザ挙動が
     * 射程の部品（HashRouter）だけ**、明示実行で走らせる:
     * `./gradlew :konpetolin-ui:wasmJsBrowserTest -Pkonpetolin.browserTests=true`（要 Chrome）
     */
    wasmJs {
        browser {
            testTask {
                enabled = providers.gradleProperty("konpetolin.browserTests").orNull?.toBoolean() ?: false
            }
        }
        // ライブラリ。`binaries.executable()` は呼ばない

        compilerOptions {
            optIn.add("kotlin.js.ExperimentalWasmJsInterop")
        }
    }

    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    sourceSets {
        wasmJsMain.dependencies {
            // 実 DOM 土台（P6.1 で吸収した同ビルドの `:konpetolin-dom`）。公開 API が
            // `HTMLElement` を扱うので api で出す
            api(project(":konpetolin-dom"))
            // 「使うものは自分で宣言」（D-96）
            implementation(libs.kotlinx.browser)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
