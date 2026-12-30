package app.konpetolin.embed.gradle

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Sync
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

/*
 * `app.konpetolin.embed` … wasm 成果物を**ホストに内蔵する配り方**のタスク 2 本を登録する（P8）。
 *
 * 使い方の契約（SW なし・mime/配信はホスト責務・決定的ビルド・来歴 SOURCE.txt）は
 * konpetolin `doc/kb-embed-mode.md`。プラグインの仕事は 2 つだけ:
 *  ① dist を「index.html 直下 + assets/ 以下」へ正規化してホスト指定ディレクトリへ Sync + SOURCE.txt
 *  ② 再ビルドとコミット済み同梱物の一致検証（**勝手に上書きしない・差分を出す**）
 *
 * 読む側の配線（konpetools 実例）:
 * ```
 * pluginManagement { includeBuild("../../konpetolin/embed-gradle") }   // settings（Kmp/ ルートからの相対）
 * plugins { id("app.konpetolin.embed") }                               // :web の build.gradle.kts
 * konpetolinEmbed {
 *     distDir.set(layout.buildDirectory.dir("dist/wasmJs/productionExecutable"))
 *     outputDir.set(rootProject.projectDir.resolve("../Resources/PresentationWeb"))
 *     provenance.set(listOf("built-from: :web (Kotlin/Wasm)", "konpetolin-dom: 0.2.4", "kotlin: 2.4.21"))
 * }
 * ```
 */

/** 内蔵配線の設定。dist と同梱先の 2 つが必須、残りは既定で足りる。 */
abstract class KonpetolinEmbedExtension {
    /** dist ディレクトリ（`wasmJsBrowserDistribution` の出力・フラットを想定）。必須 */
    abstract val distDir: DirectoryProperty

    /** ホストの同梱先ディレクトリ（例: `Resources/PresentationWeb`）。必須 */
    abstract val outputDir: DirectoryProperty

    /** dist ビルドタスクのパス（`syncEmbeddedDist` / `checkEmbeddedDist` が dependsOn する） */
    abstract val distTask: Property<String>

    /** dist 直下のファイルを寄せるアセット下ディレクトリ名 */
    abstract val assetsDirName: Property<String>

    /** SOURCE.txt に書く来歴ライン（アプリが自分の系譜を書く: 生成元・依存バージョン・kotlin バージョンなど） */
    abstract val provenance: ListProperty<String>

    /** 同梱から除くファイル名パターン（例: `"*.map"`）。check の期待値からも同じく除外される */
    abstract val excludes: ListProperty<String>
}

class KonpetolinEmbedPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val ext = target.extensions.create("konpetolinEmbed", KonpetolinEmbedExtension::class.java)
        ext.distTask.convention("wasmJsBrowserDistribution")
        ext.assetsDirName.convention("assets")
        ext.provenance.convention(emptyList())
        ext.excludes.convention(emptyList())

        target.tasks.register("syncEmbeddedDist", Sync::class.java) {
            group = "distribution"
            description = "dist を内蔵レイアウト（index.html 直下 + assets/**）へ正規化して同梱先へ Sync + SOURCE.txt"
            dependsOn(target.provider { requireDistTask(target, ext) })
            into(ext.outputDir)
            from(ext.distDir)
            exclude(ext.excludes.get())
            // 正規化の唯一の定義: index.html だけ直下、それ以外は（入れ子も名前で）assets へ寄せる。
            // checkEmbeddedDist の期待値計算と同じ規則であること（規則を変えたら両方変わる 1 箇所）
            eachFile {
                if (name != ROOT_FILE) {
                    path = "${ext.assetsDirName.get()}/$name"
                }
            }
            // ↑ CopyDetails のプロパティ（`eachFile` の receiver 側）。タスクの name と混同しないこと
            doLast {
                writeSourceTxt(ext)
            }
        }

        // check は sync に**依存しない**: 検証は「リポジトリにコミット済みの同梱物」と再ビルド dist の
        // 一致を見るものなので、チェック実行が同梱先を書き換えてはいけない（konpetools の教訓
        // 「勝手に上書きせず、なぜズレたかをレビューする」）。distTask だけ依存して dist を作り比べる
        target.tasks.register("checkEmbeddedDist") {
            group = "verification"
            description = "再ビルドした dist とコミット済み同梱物が一致するか検証する（上書きしない・差分を出す）"
            dependsOn(target.provider { requireDistTask(target, ext) })
            doLast { doCompare(ext) }
        }
    }

    private companion object {
        /** 内蔵レイアウトで直下に置く唯一の既知ファイル（他はすべて assets へ寄せる） */
        const val ROOT_FILE = "index.html"
    }
}

/** dist タスク名の妥当性チェック（未存在なら読めるエラーに）。設定時点では実行しない。 */
private fun requireDistTask(project: Project, ext: KonpetolinEmbedExtension): String {
    val name = ext.distTask.get()
    val bare = name.substringAfterLast(':')
    val found = project.allprojects.any { p -> p.tasks.names.contains(bare) }
    if (!found) {
        throw GradleException("konpetolinEmbed { distTask } に指定したタスク '$name' が見つかりません（this project のタスク名で指定してください）")
    }
    return name
}

/** SOURCE.txt 来歴（ビルド成果物ではない・check では除外）。タイムスタンプは決定的ビルドの diff を壊さないよう SOURCE.txt 側にだけ載る。 */
private fun writeSourceTxt(ext: KonpetolinEmbedExtension) {
    val out = ext.outputDir.get().asFile
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z").format(Date())
    val lines = buildList {
        add("generated-by: app.konpetolin.embed (konpetolin)")
        add("generated-at: $stamp")
        addAll(ext.provenance.get())
    }
    File(out, "SOURCE.txt").writeText(lines.joinToString("\n") + "\n")
}

/** 期待レイアウトの算出（プラグインの eachFile 規則と同じ）。index.html だけ直下・他は assets/<名> にフラット。 */
private fun expectedLayout(dist: File, assets: String, excludes: List<String>): Map<String, File> =
    dist.walkTopDown().filter { it.isFile && excludes.none { p -> matchesGlob(it.name, p) } }.associateBy { f ->
        if (f.name == "index.html") f.name else "$assets/${f.name}"
    }

/** 最小 glob: `*` のみ解釈（`*.map` 程度で足りる。Ant パターンは持たない） */
private fun matchesGlob(name: String, pattern: String): Boolean {
    if (!pattern.contains('*')) return name == pattern
    val regex = Regex("^" + pattern.split("*").joinToString(".*") { Regex.escape(it) } + "$")
    return regex.matches(name)
}

private fun doCompare(ext: KonpetolinEmbedExtension) {
    val dist = ext.distDir.orNull?.asFile ?: throw GradleException("konpetolinEmbed { distDir.set(...) } が未設定です")
    val out = ext.outputDir.orNull?.asFile ?: throw GradleException("konpetolinEmbed { outputDir.set(...) } が未設定です")
    if (!dist.isDirectory) throw GradleException("dist が無い: $dist（distTask のビルド後に入れてください）")
    val assets = ext.assetsDirName.get()
    val expected = expectedLayout(dist, assets, ext.excludes.get())
    val actual = if (out.isDirectory) {
        out.walkTopDown().filter { it.isFile && it.name != "SOURCE.txt" }.associateBy({ it.relativeTo(out).path }, { it })
    } else {
        emptyMap()
    }
    val missing = expected.keys - actual.keys
    val extra = actual.keys - expected.keys
    val differing = (expected.keys intersect actual.keys).filter { (expected[it]!!.readBytes() contentEquals actual[it]!!.readBytes()).not() }
    if (missing.isEmpty() && extra.isEmpty() && differing.isEmpty()) {
        println("OK: 内蔵成果物は再ビルドと一致（${expected.size} files・SOURCE.txt 除く）")
        return
    }
    val report = buildString {
        appendLine("checkEmbeddedDist 不一致: $out")
        missing.forEach { appendLine("  不足: $it") }
        extra.forEach { appendLine("  余剰: $it") }
        differing.forEach { appendLine("  内容差: $it") }
        appendLine("→ 上書きする前にズレの理由を確認すること（ソース変更への再 Sync 漏れか、ツールチェーンの漂移）。更新するなら ./gradlew syncEmbeddedDist + SOURCE.txt 来歴の更新")
    }
    throw GradleException(report)
}
