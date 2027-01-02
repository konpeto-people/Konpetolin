package app.konpetolin.release

import org.gradle.api.GradleException
import org.gradle.api.Project
import java.io.File

/**
 * `generateBuildInfo` … 版本源から `BuildInfo.kt`（`APP_VERSION` const）を**チェックイン先へ
 * 直接生成**する（親 plan §8-2・B7 修正形・契約は §11）。
 *
 * **読む側のビルドにプラグインを適用しない**（P13 実測教訓: pluginManagement includeBuild で
 * Kotlin 系プラグインをアプリ realm に取り込むと KGP 二重ロードで wasm ビルドが壊れる）。
 * 生成物は通常ソースツリーにチェックインし、CI の bump 直後に再生成されて同じ commit に
 * 入る。漂移は [registerReleaseTasks] の `releaseCheck` が版本源突合で赤くする。
 *
 * パラメータ（`-PkonpetolinRelease.*` > `konpetolin-release.yml`）:
 * `buildInfoDir`（生成先ソースルート・repo 相対）/ `buildInfoPackage` / `className`（既定 `BuildInfo`）
 */
internal fun Project.registerBuildInfoTask(extension: KonpetolinReleaseExtension) {
    tasks.register("generateBuildInfo") {
        group = GROUP
        description = "版本源から BuildInfo.kt を生成して buildInfoDir に書く（チェックイン生成物・正は版本源）"
        doLast {
            val repo = repoOf(this@registerBuildInfoTask)
            val config = defaultConfig(repo).orEmpty()
            val pkg = param("buildinfoPackage", config)
                ?: throw GradleException(
                    "generateBuildInfo: buildInfoPackage が必要です（-PkonpetolinRelease.buildinfoPackage / konpetolin-release.yml）",
                )
            val dir = param("buildinfoDir", config)
                ?: throw GradleException(
                    "generateBuildInfo: buildInfoDir が必要です（-PkonpetolinRelease.buildinfoDir / konpetolin-release.yml）",
                )
            val className = param("className", config) ?: "BuildInfo"
            val source = sourceOf(this@registerBuildInfoTask, extension, repo)
            val raw = source
                .read(repo)
                .orThrow("generateBuildInfo: 版本源が読めません")
            val version = raw.asSemverOrNull()
                ?: throw GradleException("generateBuildInfo: 版本源の現値 '$raw' は厳密 semver ではありません")
            val outFile = File(File(repo, dir), pkg.replace('.', '/') + "/$className.kt")
            val generated = buildInfoSource(pkg, className, version.toString())
            if (outFile.isFile && outFile.readText() == generated) {
                println("generateBuildInfo: Already up-to-date（$className.APP_VERSION = \"$version\"）")
            } else {
                outFile.parentFile.mkdirs()
                outFile.writeText(generated)
                println("generateBuildInfo: ${outFile.path} を生成（APP_VERSION = \"$version\"）")
            }
        }
    }
}

/**
 * `releaseCheck` の buildinfo 軸: チェックイン済み `BuildInfo.kt` が版本源と一致するか。
 *
 * @return 失敗メッセージ（一致・対象未設定なら `null`）
 */
internal fun checkBuildInfoDrift(
    repo: File,
    config: Map<String, String>,
    currentVersion: String?,
): String? {
    val dir = config["buildinfoDir"]?.takeIf { it.isNotBlank() } ?: return null
    val pkg = config["buildinfoPackage"]?.takeIf { it.isNotBlank() } ?: return null
    val className = config["buildinfoClass"]?.takeIf { it.isNotBlank() } ?: "BuildInfo"
    if (currentVersion == null) {
        return "軸4: 版本源が読めないため BuildInfo 突合ができませんでした（buildinfoDir=$dir）"
    }
    val file = File(File(repo, dir), pkg.replace('.', '/') + "/$className.kt")
    if (!file.isFile) {
        return "軸4: $className.kt がありません（generateBuildInfo で生成: ${file.path}）"
    }
    val match = Regex("""const val APP_VERSION: String = "([^"]+)"""").find(file.readText())
        ?: return "軸4: ${file.path} に APP_VERSION const がありません（生成物が壊れています）"
    return if (match.groupValues[1] == currentVersion) {
        null
    } else {
        "軸4: BuildInfo.APP_VERSION=${match.groupValues[1]} ≠ 版本源 $currentVersion（generateBuildInfo で再生成）"
    }
}

/**
 * 生成されるソースそのもの（KDoc は kotlin-code-style 準拠で意図を書く）。
 *
 * 末尾は `trimEnd()` で **1 改行に正規化**する。テンプレ文字列内に空行が混入しても
 * EOF 空行を出さない（`release-v1` タグの旧テンプレが bump ごとに EOF 空行を再導入した実測教訓・
 * 親 plan §11-9）。
 */
internal fun buildInfoSource(
    packageName: String,
    className: String,
    version: String,
): String =
    """
    // konpetolin `generateBuildInfo` の生成物（P13 B7）— ここで直接編集しない。正は版本源（親 plan §2 軸 1）。
    // 再生成: `./gradlew -p <konpetolin>/.github/actions/release-tool/host -PkonpetolinRelease.repo=. generateBuildInfo`
    // 突合: `releaseCheck`（軸 4）が版本源とズレたら赤くなる。

    package $packageName

    /**
     * アプリ版本（単一正: 版本源）。`const val` なので実行時コストゼロ、
     * commonTest / jvmTest からゲートと同じ厳密 semver であることを検証できる（親 plan §8-2）。
     */
    public object $className {
        /** 厳密 semver 文字列（bump はゲートを通るため生成時点では非厳密値は入らない） */
        public const val APP_VERSION: String = "$version"
    }
    """.trimIndent().trimEnd() + "\n"
