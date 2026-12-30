/*
 * `app.konpetolin.icon` convention プラグイン（P13・`doc/plan-p13-app-icon.md`）。
 *
 * Project Property `konpetolin.icon=<画像パス>` で「登録」すると、ビルド時に
 * 元画像を**センター クリップの正方形**へよしな正規化し、アイコン PNG を dist へ差し込む。
 * アプリ側の画面にもサーバ API にも触れない（ビルド時焼きだけ・ユーザー最終指示）。
 *
 * 整形はこのビルドでは走らせない（konpetolin ルートの spotless target がこの src を洗う）。
 */

plugins {
    `kotlin-dsl`
}

// kotlin-dsl の解決用。外部依存は積まない（gradleApi と組込み kotlin のみ・画像処理は JVM 標準の ImageIO）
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
        create("konpetolinIcon") {
            id = "app.konpetolin.icon"
            implementationClass = "app.konpetolin.icon.KonpetolinIconPlugin"
        }
    }
}

// 純ロジック（IconNorm）の単体テスト。ビルドツール自身のテストは konpetolin ルートの jvmTest ではなく
// この別ビルドの中に置く（pwa/serve と違い、ここにのみテスト対象の計算ロジックがある）
dependencies {
    testImplementation(kotlin("test"))
}

tasks.withType<Test> {
    useJUnitPlatform()
}
