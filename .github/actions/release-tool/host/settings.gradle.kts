/*
 * `host` … リリース・ツールの mini host プロジェクト（親 plan §11）。
 *
 * plugin を作るビルド自身の script は自分の class を見られない（Gradle の制約）ので、
 * 「tool を叩くためだけの空プロジェクト」から `app.konpetolin.release` を includeBuild 適用する。
 * CI（composite action）もローカルも**同じ host 経路**で叩く — consumer が
 * `pluginManagement { includeBuild("../konpetolin/release-gradle") }` するのと同型の構造。
 *
 * 実行: `<konpetolin>/gradlew -p <この dir> -PkonpetolinRelease.repo=<対象リポ> <task>`
 * （注: includeBuild の相対パスは host から 4 世代上 = konpetolin ルート）
 */

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    includeBuild("../../../../release-gradle")
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "konpetolin-release-host"
