package app.konpetolin.release

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import java.io.File

private const val GROUP = "konpetolin release"

/**
 * リリース・ツールタスク 5 本（gate / bump / check / releaseYmlRender / releaseYmlCheck）を
 * 適用ビルドに登録する（親 plan §3・§10・呼び出し形は §11 の契約凍結節）。
 *
 * 適用者は 2 種類だが**同じタスク集合**（実装を置かない・ロジックは core 正）:
 * - consumer リポジトリ … `app.konpetolin.release` を適用（repo 既定 = `rootDir`）
 * - tool mode（CI/CLI）… `konpetolin-release.yml` は**呼び出し側の mini host** に適用し、
 *   `-PkonpetolinRelease.repo=<対象リポ>` で対象を渡す（plugin build の script は
 *   自分の class を見えないので、tool 専用 build は作れない。host はその解消）
 *
 * パラメータ優先度は `-PkonpetolinRelease.<name>` > extension > `konpetolin-release.yml` > 既定。
 * 解決はすべて実行時（apply 後の extension 書き込みも効く）。
 */
internal fun Project.registerReleaseTasks(extension: KonpetolinReleaseExtension) {
    tasks.register("releaseGate") {
        group = GROUP
        description = "採番ゲート: ドラフター解決値と版本源現値の判定を outputs に書く（Rejected は失敗で落ちる）"
        doLast {
            val repo = repoOf(this@registerReleaseTasks)
            val source = sourceOf(this@registerReleaseTasks, extension, repo)
            val current = source.read(repo).fold(
                onSuccess = { it },
                onFailure = { throw GradleException("releaseGate: 版本源が読めません: ${it.message}") },
            )
            val resolved = prop("resolved").orNull?.takeIf { it.isNotBlank() }
            val outputs = mutableMapOf<String, String>()
            when (val outcome = resolveGate(resolved, current)) {
                GateOutcome.NoTarget -> {
                    outputs["skip"] = "true"
                    outputs["bump"] = "false"
                    println("releaseGate: 採番対象なし（何もしない）")
                }

                GateOutcome.Unchanged -> {
                    outputs["skip"] = "false"
                    outputs["bump"] = "false"
                    println("releaseGate: 現状維持（$current・bump しない・ドラフト更新のみ）")
                }

                is GateOutcome.Bump -> {
                    outputs["skip"] = "false"
                    outputs["bump"] = "true"
                    outputs["version"] = outcome.version.toString()
                    println("releaseGate: bump $current → ${outcome.version}")
                }

                is GateOutcome.Rejected -> throw GradleException("releaseGate rejected: ${outcome.reason}")
            }
            writeOutputs(this@registerReleaseTasks, outputs)
        }
    }

    tasks.register("releaseBump") {
        group = GROUP
        description = "版本源を -PkonpetolinRelease.setVersion=x.y.z に書き換える（唯一の書き手・版以外 1 バイトも動かさない）"
        doLast {
            val repo = repoOf(this@registerReleaseTasks)
            val source = sourceOf(this@registerReleaseTasks, extension, repo)
            val setRaw = prop("setVersion").orNull
            val set = setRaw?.asSemverOrNull()
                ?: throw GradleException(
                    "releaseBump: -PkonpetolinRelease.setVersion に厳密 semver が必要です（指定: '$setRaw'）",
                )
            val current = source.read(repo).fold(
                onSuccess = { it },
                onFailure = { throw GradleException("releaseBump: 版本源が読めません: ${it.message}") },
            )
            source.write(repo, set).fold(
                onSuccess = { println("releaseBump: $current → $set") },
                onFailure = { throw GradleException("releaseBump: 書き換え失敗: ${it.message}") },
            )
        }
    }

    tasks.register("releaseCheck") {
        group = GROUP
        description = "版本同期の突合（軸 1: 版本源・軸 2: konpetolin pin・軸 3: kotlin 版本）。対象が無い軸はスキップ宣言"
        doLast {
            val repo = repoOf(this@registerReleaseTasks)
            val source = sourceOf(this@registerReleaseTasks, extension, repo)
            val errors = mutableListOf<String>()

            // 軸 1: 版本源が単一正として読めて厳密 semver
            val current = source.read(repo)
            current.fold(
                onSuccess = { value ->
                    if (!value.isStrictSemver) {
                        errors += "軸1: 版本源の現値 '$value' は厳密 semver ではありません"
                    }
                },
                onFailure = { errors += "軸1: ${it.message}" },
            )

            // 軸 2/3: pin と kotlin 版本の突合（対象ファイルが無ければスキップ宣言）
            val toml = File(repo, "gradle/libs.versions.toml")
            val adjacent = File(konpetolinDirOf(this@registerReleaseTasks, repo), "gradle/libs.versions.toml")
            val adjacentProps = File(konpetolinDirOf(this@registerReleaseTasks, repo), "gradle.properties")
            val currentVersion = current.getOrNull()?.asSemverOrNull()
            when {
                !toml.isFile -> println("releaseCheck: 軸2/3 スキップ（gradle/libs.versions.toml 無し）")

                !adjacent.isFile || !adjacentProps.isFile ->
                    println("releaseCheck: 軸2/3 スキップ（隣接 konpetolin が無い: ${adjacent.parentFile.parentFile.path}）")

                else -> {
                    val pin = versionsTomlVersion(toml, "konpetolin")
                    val onHand = GradlePropertySource("version").read(konpetolinDirOf(this@registerReleaseTasks, repo))
                    if (pin.isSuccess && onHand.isSuccess && pin.getOrThrow() != onHand.getOrThrow()) {
                        errors += "軸2: pin ${pin.getOrThrow()} ≠ 隣接 konpetolin ${onHand.getOrThrow()}" +
                            "（libs.versions.toml を更新 + --write-locks・未配給なら publishToMavenLocal）"
                    }
                    val kHere = versionsTomlVersion(toml, "kotlin")
                    val kThere = versionsTomlVersion(adjacent, "kotlin")
                    if (kHere.isSuccess && kThere.isSuccess && kHere.getOrThrow() != kThere.getOrThrow()) {
                        errors += "軸3: kotlin 版本不一致 ${kHere.getOrThrow()} ≠ ${kThere.getOrThrow()}" +
                            "（klib メタデータ制約: 上げる日は全部同じ日に）"
                    }
                }
            }

            if (errors.isEmpty()) {
                println("releaseCheck: 緑（版本 ${current.getOrElse { "?" }}）")
            } else {
                errors.forEach { println("releaseCheck NG: $it") }
                throw GradleException("releaseCheck: ${errors.size} 件失敗")
            }
            currentVersion?.let { println("releaseCheck: 現値 $it") }
        }
    }

    tasks.register("releaseYmlRender") {
        group = GROUP
        description = "konpetolin-release.yml（正）から .github/workflows/release.yml（thin caller）を生成する"
        doLast {
            val repo = repoOf(this@registerReleaseTasks)
            val rendered = renderOf(this@registerReleaseTasks, repo)
            val target = File(repo, ".github/workflows/release.yml")
            val dryRun = prop("dryRun").orNull?.toBoolean() ?: false
            when {
                target.isFile && target.readText() == rendered -> println("releaseYmlRender: 生成物は Already up-to-date")

                dryRun -> println("releaseYmlRender (dry-run): ${target.path} は再生成が必要（-PkonpetolinRelease.dryRun=true を外すと書く）")

                else -> {
                    target.parentFile.mkdirs()
                    target.writeText(rendered)
                    println("releaseYmlRender: ${target.path} を生成")
                }
            }
        }
    }

    tasks.register("releaseYmlCheck") {
        group = GROUP
        description = "release.yml が konpetolin-release.yml からの再生成と一致するか（漂移検査・diff ゼロで緑）"
        doLast {
            val repo = repoOf(this@registerReleaseTasks)
            val rendered = renderOf(this@registerReleaseTasks, repo)
            val target = File(repo, ".github/workflows/release.yml")
            if (!target.isFile) {
                throw GradleException("releaseYmlCheck: ${target.path} が無い（releaseYmlRender で生成）")
            }
            if (target.readText() != rendered) {
                throw GradleException(
                    "releaseYmlCheck: release.yml が設定からの再生成と差分（漂移）。" +
                        "releaseYmlRender で再生成して diff を PR に載せる",
                )
            }
            println("releaseYmlCheck: 緑（diff ゼロ）")
        }
    }
}

private fun Project.prop(name: String): Provider<String> =
    providers.gradleProperty("konpetolinRelease.$name")

/** 対象リポ。tool mode（mini host）は `-Prepo=` 必須 — host 自身を対象にしないための標識検査 */
private fun repoOf(project: Project): File {
    project.prop("repo").orNull?.let { return File(it) }
    check(!File(project.projectDir, "KONPETOLIN-TOOL-HOST").exists()) {
        "tool mode は -PkonpetolinRelease.repo=<対象リポ path> を付けて実行してください"
    }
    return project.rootDir
}

private fun konpetolinDirOf(
    project: Project,
    repo: File,
): File =
    project.prop("konpetolin").orNull?.let(::File) ?: File(repo.parentFile, "konpetolin")

private fun sourceOf(
    project: Project,
    extension: KonpetolinReleaseExtension,
    repo: File,
): VersionSource {
    val spec = project.prop("source").orNull?.takeIf { it.isNotBlank() }
        ?: extension.versionSource.orNull
        ?: defaultConfig(repo)?.get("versionSource")
    require(spec != null) {
        "version source spec 未設定（-PkonpetolinRelease.source / konpetolinRelease { versionSource } / konpetolin-release.yml）"
    }
    return parseVersionSourceSpec(spec).fold(
        onSuccess = { it },
        onFailure = { throw GradleException("version source spec が解釈できません: ${it.message}") },
    )
}

/** 対象リポの `konpetolin-release.yml`（無くても可 — spec/出力は別経路で与えられる） */
private fun defaultConfig(repo: File): Map<String, String>? =
    File(repo, "konpetolin-release.yml")
        .takeIf { it.isFile }
        ?.let { text -> parseReleaseConfig(text.readText()).getOrNull() }

private fun renderOf(
    project: Project,
    repo: File,
): String {
    val configName = project.prop("config").orNull?.takeIf { it.isNotBlank() } ?: "konpetolin-release.yml"
    val configFile = File(repo, configName)
    val config = configFile.takeIf { it.isFile }
        ?.let { parseReleaseConfig(it.readText()) }
        ?.fold(
            onSuccess = { it },
            onFailure = { throw GradleException("$configName が読めません: ${it.message}") },
        )
        ?: throw GradleException("release.yml の生成には $configName（正）が必要です: ${configFile.path}")
    return renderCallerReleaseYml(config).fold(
        onSuccess = { it },
        onFailure = { throw GradleException("release.yml の生成に失敗: ${it.message}") },
    )
}

/** CI の `$RUNNER_TEMP` env ファイルへ outputs を追記（reusable workflow 側で `cat >> $GITHUB_OUTPUT`） */
private fun writeOutputs(
    project: Project,
    outputs: Map<String, String>,
) {
    val path = project.prop("outputsFile").orNull?.takeIf { it.isNotBlank() } ?: return
    val file = File(path)
    file.appendText(outputs.entries.joinToString("") { (k, v) -> "$k=$v\n" })
}
