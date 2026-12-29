/*
 * konpetolin ビルド設定。
 *
 * Kotlin/Wasm + 実 DOM + Service Worker の WPA 殻フレームワーク（`doc/plan-konpetolin.md`）。
 * モジュール構成（予定を含む）:
 * - `:konpetolin-shell` … 起動足場・SW 更新 UI・hash ルータ（P4 で実身。P1 は骨格証明のプレースホルダ）
 * - `:konpetolin-pwa`   … SW テンプレ・index 殻（P2 で追加予定）
 * - `:konpetolin-ui`    … UI 部品（P4）/ CSS はリポジトリの `css/` を素のファイルで配る（P3）
 *
 * **土台 `wasm-dom` は当面このビルドに通らない**（決定 D-U1=C）。P2 以降で
 * `mavenLocal()` を足して `app.konpeto.konpetomoide:wasm-dom` を引く。
 */

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        // P2 で wasm-dom を引くときに `mavenLocal()` をここに足す（アプリと同じ運用法）
        google()
        mavenCentral()
    }
}

rootProject.name = "konpetolin"

include(":konpetolin-shell")
