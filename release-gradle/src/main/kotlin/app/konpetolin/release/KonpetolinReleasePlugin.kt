package app.konpetolin.release

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Property

/**
 * 適用先の設定面（`konpetolinRelease { }`）。
 *
 * 正は `konpetolin-release.yml`（リリース設定）に置く — この拡張は
 * 「yml を読めない場面（tool mode の上書き）」の逃げ口で、
 * 優先度は `-P` プロパティ > この拡張 > yml（[registerReleaseTasks]）。
 */
public abstract class KonpetolinReleaseExtension {
    /** バージョン源 spec（`gradleProperty:<key>` / `pbxprojMarketing:<path>`）。yml の `versionSource` と同義 */
    public abstract val versionSource: Property<String>
}

/**
 * `app.konpetolin.release` … P13 リリース管理共通化のプラグイン。
 *
 * 適用すると `releaseGate` / `releaseBump` / `releaseCheck` / `releaseYmlRender` /
 * `releaseYmlCheck` / `generateBuildInfo` が生える（契約凍結節: 親 plan §11）。
 *
 * **適用して叩くのは mini host（`.github/actions/release-tool/host`）だけ** —
 * アプリリポジトリのビルドへは pluginManagement includeBuild で**適用しない**
 * （P13 実測教訓: Kotlin 系プラグイン build をアプリ realm に取り込むと
 * KGP 二重ロードで KMP/wasm ビルドが壊れる。CI もローカルも host 経由で同一経路）。
 */
public class KonpetolinReleasePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val extension =
            target.extensions.create("konpetolinRelease", KonpetolinReleaseExtension::class.java)
        target.registerReleaseTasks(extension)
        target.registerBuildInfoTask(extension)
    }
}
