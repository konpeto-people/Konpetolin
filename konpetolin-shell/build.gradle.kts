@file:OptIn(ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * `:konpetolin-shell` … 起動足場・SW 更新 UI・hash ルータ（P4 で実身）。
 *
 * **P1 は骨格証明のプレースホルダ**: 「wasmJs の klib と jvm が両方組める・jvmTest が緑・
 * mavenLocal に配れる」を 1 本のソースと 1 本のテストで証明するだけ。実身は P4 に入る。
 *
 * package は `app.konpetolin.*`（決定 D-U1=C: rename を前提に新層は最初からこの名前）。
 */

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.spotless)
    // 配給（Maven Local・決定 D-U4）。KMP が target ごとに publication を自動で作る
    // （`konpetolin-shell` / `-jvm` / `-wasm-js`）。group / version は `gradle.properties`
    id("maven-publish")
}

// P13 B7: `app.konpetolin.shell.BuildInfo` は**チェックイン生成物**（正は版本源・親 plan §11）。
// 生成はリリース・ツールの `generateBuildInfo`（tool mode）・漂移は `releaseCheck` 軸 4。
// アプリビルドに konpetolin プラグインを**適用しない**（KGP 二重ロード事故の回避・§11-7）

// ktlint のルール値はルートの `extra` から読む（1 箇所置きの約束・Konpetomoide と同じ作法）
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
     * **wasm にはテスト実行の口が無い**（Karma + Chrome が必要でこの環境に無い）ので
     * browser test を明示的に無効化し、純 Kotlin の緑は `jvm` に出す（Konpetomoide D-12 と同じ型）。
     * `commonTest` を置いた瞬間に wasm の test タスクがソースを持って走るようになるため、
     * 無効化は「ソースを置く前に」決めておく。
     */
    wasmJs {
        browser {
            testTask {
                enabled = false
            }
        }
        // **ライブラリ**。`binaries.executable()` を呼ぶのは読む側（アプリ）1 個だけ（wasm-dom の約束を継承）

        compilerOptions {
            // JS 相互運用（`unsafeCast` / `JsAny`）の opt-in。P4 の DOM 橋で要るが先に宣言しておく
            optIn.add("kotlin.js.ExperimentalWasmJsInterop")
        }
    }

    /*
     * **`jvmToolchain` は使わない**（wasm-dom と同じ判断）。toolchain は CI ランナーに JDK を
     * 立てる手間を足すので、生成するバイトコードの目標だけ固定し、動かす JDK は起動時に任せる。
     */
    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    sourceSets {
        wasmJsMain.dependencies {
            // 実 DOM 土台（P6.1 で吸収した同ビルドの `:konpetolin-dom`）。公開 API
            // （`konpetolinBoot` の引数）が `HTMLElement` を使うので **api** で出す
            api(project(":konpetolin-dom"))
            // 「使うものは自分で宣言」（D-96）
            implementation(libs.kotlinx.browser)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
