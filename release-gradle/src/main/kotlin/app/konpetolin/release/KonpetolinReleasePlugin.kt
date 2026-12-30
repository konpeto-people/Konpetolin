package app.konpetolin.release

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Property

/**
 * 適用リポジトリ側の設定面（`konpetolinRelease { }`）。
 *
 * 正は `konpetolin-release.yml`（リリース設定）に置く — この拡張は
 * 「yml を読めない場面（tool mode の上書き・B7 の buildinfo 指定）」の逃げ口で、
 * 優先度は `-P` プロパティ > この拡張 > yml（[registerReleaseTasks]）。
 */
public abstract class KonpetolinReleaseExtension {
    /** バージョン源 spec（`gradleProperty:<key>` / `pbxprojMarketing:<path>`）。yml の `versionSource` と同義 */
    public abstract val versionSource: Property<String>
}

/**
 * `app.konpetolin.release` … P13 リリース管理共通化の consumer-facing プラグイン。
 *
 * 適用すると `releaseGate` / `releaseBump` / `releaseCheck` / `releaseYmlRender` /
 * `releaseYmlCheck` が生える（既定は自リポジトリが対象・契約凍結節: 親 plan §11）。
 * CI の tool mode は同一プラグインを mini host 経由で適用する（`.github/actions/release-tool`）。
 */
public class KonpetolinReleasePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val extension =
            target.extensions.create("konpetolinRelease", KonpetolinReleaseExtension::class.java)
        target.registerReleaseTasks(extension)
    }
}
