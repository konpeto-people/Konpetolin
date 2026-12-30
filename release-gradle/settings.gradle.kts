/*
 * `release-gradle` 単独ビルドの設定。**konpetolin の中に置く別ビルド**（P13・リリース・ツール）。
 *
 * 中身は 3 層を 1 ビルドに同居させる（親 plan `doc/plan-p13-release-unify.md` §3 を
 * 単一ビルドへ寄せた確定形・§10）: 純ロジック（`app.konpetolin.release`）・CI から叩ける
 * tool タスク（B2）・読む側が includeBuild する薄いプラグイン（B2/B7）。
 * 分離モジュールにしない理由: tool build から konpetolin ルート（KMP 大ビルド）を
 * includeBuild で引き込むと CI が重くなる。「API だけで足りる」の安さを守る配置。
 *
 * 読む側（アプリ）は settings の `pluginManagement { includeBuild("../konpetolin/release-gradle") }`。
 * konpetolin 自身の `./gradlew build` では組まれないので、単体で触るときは
 * `./gradlew -p release-gradle build`（`agents.md`）。
 */

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "release-gradle"
