package app.konpetolin.serve.gradle

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.JavaExec

/*
 * `app.konpetolin.serve` … アプリの dist を dev / prod で配るタスク 2 本を登録する（P5）。
 *
 * サーバ本体は `app.konpeto.konpetolin:konpetolin-serve`（konpetolin の JVM module・
 * mavenLocal 配給）。このプラグインは JavaExec で `--dev|--prod --dir --port` を渡して
 * 起動するだけで、サーバの実装知識をここでは持たない（振る舞い: `doc/plan-p5-serve-unify.md` §2）。
 *
 * 読む側の配線:
 * ```
 * pluginManagement { includeBuild("../konpetolin/serve-gradle") }   // settings
 * plugins { id("app.konpetolin.serve") }                            // build
 * konpetolinServe {
 *     distDir.set(layout.projectDirectory.dir("webDom/build/dist/wasmJs/productionExecutable"))
 *     distTask.set(":webDom:wasmJsBrowserDistribution")
 *     devPort.set(8082)
 *     prodPort.set(9080)   // tailscale serve が借りている実運用ポートなど、アプリの運用どおり
 * }
 * ```
 */

/** 配線設定（dist の場所・dist ビルドタスク・ポート）。 */
abstract class KonpetolinServeExtension {
    /** dist ディレクトリ（`wasmJsBrowserDistribution` + konpetolinPwa 焼きの出力先）。必須 */
    abstract val distDir: DirectoryProperty

    /** dist ビルドタスクのパス（`serveDev` / `serveProd` が dependsOn する）。必須 */
    abstract val distTask: Property<String>

    /**
     * dev 専用の dist ディレクトリ（既定は [distDir]）。
     * dev を最適化前の速い組で回したいアプリ（KM・D-105「最適化は組み直しを 19 s 遅くする」）が
     * dev 集積タスクの出力をここへ向ける。未設定なら prod と同じ dist を配る（KP 型）。
     */
    abstract val devDistDir: DirectoryProperty

    /** dev が dependsOn する dist 集積タスク（既定は [distTask]）。 */
    abstract val devDistTask: Property<String>

    /** dev の待ち受けポート。起動ログに出る実ポートの起点（使用中なら +1 され、その値がログに出る） */
    abstract val devPort: Property<Int>

    /** prod の待ち受けポート（tailscale serve 運用など、アプリの実運用番号を渡す） */
    abstract val prodPort: Property<Int>

    /** 配給される `konpetolin-serve` のバージョン。**konpetolin `gradle.properties` の version と同じ日に上げる**（機械突合なし） */
    abstract val serveVersion: Property<String>
}

class KonpetolinServePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val ext = target.extensions.create("konpetolinServe", KonpetolinServeExtension::class.java)
        ext.serveVersion.convention(DEFAULT_SERVE_VERSION)
        register(target, ext, "serveDev", "--dev", ext.devPort, "dev モード配信（全 no-store + 更新通知注入）", devVariant = true)
        register(target, ext, "serveProd", "--prod", ext.prodPort, "本番相当配信（index.html / sw.js のみ no-cache）", devVariant = false)
    }

    /**
     * `serveDev` / `serveProd` を 1 本登録する。[devVariant] のときだけ dist の参照が
     * `devDistDir` / `devDistTask` に切り替わる（未設定なら `distDir` / `distTask` にフォールバック）。
     */
    private fun register(
        project: Project,
        ext: KonpetolinServeExtension,
        name: String,
        modeFlag: String,
        port: Property<Int>,
        description: String,
        devVariant: Boolean,
    ) {
        val distTask = if (devVariant) ext.devDistTask.orElse(ext.distTask) else ext.distTask
        val distDir = if (devVariant) ext.devDistDir.orElse(ext.distDir) else ext.distDir
        project.tasks.register(name, JavaExec::class.java) {
            group = "web"
            this.description = "$description（konpetolin-serve）"
            val task = this
            task.dependsOn(
                project.provider {
                    if (!distTask.isPresent) {
                        throw GradleException("konpetolinServe { distTask.set(\":webDom:wasmJsBrowserDistribution\") … } が未設定です（$name）")
                    }
                    distTask.get()
                },
            )
            // konpetolin-serve を読む側のリポジトリ（mavenLocal）から解決して JavaExec する。
            // タスク生成時（= configure 後）に読むので serveVersion の上書きが効く
            task.classpath = project.configurations.detachedConfiguration(
                project.dependencies.create("app.konpeto.konpetolin:konpetolin-serve:${ext.serveVersion.get()}"),
            )
            task.mainClass.set("app.konpetolin.serve.MainKt")
            task.argumentProviders.add {
                if (!distDir.isPresent) {
                    throw GradleException("konpetolinServe { distDir.set(...) } が未設定です（$name）")
                }
                listOf(modeFlag, "--dir", distDir.get().asFile.absolutePath, "--port", port.get().toString())
            }
        }
    }

    private companion object {
        /** konpetolin `gradle.properties` の version と対（上げる日は同じ commit で両方）。 */
        const val DEFAULT_SERVE_VERSION = "0.2.4"
    }
}
