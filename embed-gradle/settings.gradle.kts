/*
 * `embed-gradle` 単独ビルドの設定。**konpetolin の中に置く別ビルド**（convention プラグイン 1 個・P8）。
 *
 * 読む側（アプリ）は settings の `pluginManagement { includeBuild("../konpetolin/embed-gradle") }` で
 * 取り込む（serve-gradle と同じ型）。konpetolin 自身の `./gradlew build` では組まれないので、
 * 単体で触るときは `./gradlew -p embed-gradle build`（`agents.md`）。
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

rootProject.name = "embed-gradle"
