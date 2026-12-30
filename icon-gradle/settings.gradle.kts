/*
 * `icon-gradle` 単独ビルドの設定。**konpetolin の中に置く別ビルド**（convention プラグイン 1 個）。
 *
 * 読む側（アプリ）は settings の `pluginManagement { includeBuild("../konpetolin/icon-gradle") }` で
 * 取り込む。konpetolin 自身の `./gradlew build` では組まれないので、単体で触るときは
 * `./gradlew -p icon-gradle build`（`agents.md`・pwa-gradle / serve-gradle と同じ型）。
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

rootProject.name = "icon-gradle"
