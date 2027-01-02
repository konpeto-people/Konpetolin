@file:OptIn(ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * `:konpetolin-dom` … 実 DOM・ブラウザ API の土台（P6.1 で wasm-dom を吸収・決定 D-U1=C/D-P6a）。
 *
 * 出自は wasm-dom リポジトリ（`~/github/wasm-dom`・branch `feature/present-bridge-apis`
 * 18f506c「ブラウザ API 橋を追加」＝ 0.3.0 内容）の**無改変コピー**。中身の 4 層はそのまま:
 *
 * - `reactive/` … シグナルと effect（**純 Kotlin**。`jvmTest` で緑が出る）
 * - `async/` … 画面イベントから `suspend` を始める `launch`（`kotlinx-coroutines` は入れない）
 * - `dom/` + `js/` … 実 DOM とブラウザ API の橋（`kotlinx-browser` が宣言していないものを自分で宣言）
 *
 * package は **`app.konpetolin.{reactive,async,dom,js}`**（P6.5・D-P6j の rename 完了済。吸収直後は
 * 旧 `app.konpeto.konpetomoide.webapp.*` のまま import ゼロで配線し、機構移行と rename を分離した）。
 *
 * 教訓は `doc/kb-wasm-bridge.md`（wasm-dom から移管・append-only・出典は同文内の採番どおり）。
 * **アプリの型を知らない**のが境界（ドメイン・保存・画面を知らない）。
 */

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.spotless)
    // 配給（Maven Local・決定 D-U4）。KMP が target ごとに publication を自動で作る
    // （`konpetolin-dom` / `-jvm` / `-wasm-js`）。group / version は `gradle.properties`
    id("maven-publish")
}

// ktlint のルール値はルートの `extra` から読む（1 箇所置きの約束）
@Suppress("UNCHECKED_CAST")
val ktlintRules = rootProject.extra["ktlintRules"] as Map<String, String>
val ktlintVersion = rootProject.extra["ktlintVersion"] as String

spotless {
    kotlin {
        // KMP は `src/*/java` にも `.kt` を置くので両方拾う（wasm-dom の教訓）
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
     * 通常の build/CI は Chrome 不要）。`konpetolin-ui` の BT-1 と同じ opt-in で、**実ブラウザ挙動が
     * 射程の部品だけ**明示実行で走らせる:
     * `./gradlew :konpetolin-dom:wasmJsBrowserTest -Pkonpetolin.browserTests=true`（要 Chrome）。
     * 純 Kotlin の緑は `jvm` に出す（同じ判断）。
     */
    wasmJs {
        browser {
            testTask {
                enabled = providers.gradleProperty("konpetolin.browserTests").orNull?.toBoolean() ?: false
            }
        }
        // **ライブラリ**。`binaries.executable()` を呼ぶのは読む側（アプリ）1 個だけ（wasm-dom の約束を継承）

        compilerOptions {
            // JS 相互運用（`unsafeCast` / `JsAny` / `JsArray`）は experimental 扱いで opt-in が要る
            optIn.add("kotlin.js.ExperimentalWasmJsInterop")
        }
    }

    /*
     * **`reactive/` の純 Kotlin をテストするための `jvm` ターゲット**（wasm-dom と同じ判断）。
     * `jvmToolchain` は使わない。生成バイトコードの目標だけ固定し、動かす JDK は起動時に任せる。
     */
    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    sourceSets {
        wasmJsMain.dependencies {
            // **`api` で出す**: 公開 API が `HTMLElement` / `Blob` / `JsAny` を返すので、
            // `implementation` にすると読み手が型を見失う（wasm-dom 実測済みの約束）
            api(libs.kotlinx.browser)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
