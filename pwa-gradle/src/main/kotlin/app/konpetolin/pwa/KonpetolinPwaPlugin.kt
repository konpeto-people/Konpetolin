package app.konpetolin.pwa

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import java.io.File
import java.security.MessageDigest

/**
 * `app.konpetolin.pwa` … PWA の殻を配るための convention プラグイン（P2）。
 *
 * [KonpetolinPwaExtension] の設定に対し `generateServiceWorker` を 1 本置く:
 * dist 全ファイルの SHA-256 から `sw.js` を焼いてバージョン（cache 名）を埋め、
 * `sw-client.js` を dist へ同梱コピーする。焼くだけなので単独でも叩ける
 * （`./gradlew :webDom:generateServiceWorker`）。
 *
 * 読む側（アプリ）の使い方は konpetolin `agents.md`「PWA の殻」・
 * 挙動の根拠は `doc/kb-pwa-shell.md`。
 */
class KonpetolinPwaPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val ext = target.extensions.create("konpetolinPwa", KonpetolinPwaExtension::class.java)
        // KM 系（自動 skipWaiting 不使用・D-144）が既定。KP 系は明示的に true
        ext.skipWaiting.convention(false)

        // 参照は全部このブロックの中のローカル変数（Property そのもの）に置く ――
        // Project 等をタスクアクションが掴むと設定キャッシュが壊れる（実測教訓 B-1 系）
        val swTemplateProp = ext.swTemplate
        val distDirProp = ext.distDir
        val cachePrefixProp = ext.cachePrefix
        val skipWaitingProp = ext.skipWaiting
        val swClientProp = ext.swClient

        // kotlin-dsl の register は receiver ラムダ（`Task.() -> Unit`）を受ける。
        // `task ->` 引数型だと解決が噛み合わないので `this` スタイルで書く（実測）
        target.tasks.register("generateServiceWorker") {
            group = "distribution"
            description = "distDir 全ファイルの SHA-256 から sw.js を焼き、sw-client.js を同梱する（konpetolin）"

            inputs.file(swTemplateProp)
            // dist を入力にすると生成物（dist/sw.js）同士の循環になるため、上書き判定は常に走らせる
            // （`Sync` 系の dist 張り替えで sw.js が消えても finalizer が必ず焼き直す）
            outputs.upToDateWhen { false }

            doLast {
                val templateFile = swTemplateProp.orNull?.asFile
                    ?: throw GradleException("konpetolinPwa.swTemplate が設定されていません（アプリの konpetolinPwa { } を見る）")
                check(templateFile.isFile) { "sw.js を焼けません: テンプレがありません: $templateFile" }
                check(templateFile.name != "sw.js") {
                    "sw.js を焼けません: swTemplate は dist の生成物ではなくテンプレ（sw.js.template 等）を指すこと"
                }
                val distDir = distDirProp.orNull?.asFile
                    ?: throw GradleException("konpetolinPwa.distDir が設定されていません")
                val cachePrefix = cachePrefixProp.orNull?.takeIf { it.isNotBlank() }
                    ?: throw GradleException("konpetolinPwa.cachePrefix が設定されていません（cache 世代の接頭辞。アプリ名を推奨）")
                bake(
                    templateFile = templateFile,
                    distDir = distDir,
                    cachePrefix = cachePrefix,
                    skipWaiting = skipWaitingProp.get(),
                    swClientFile = swClientProp.orNull?.asFile,
                    // 設定キャッシュ安全なログ（タスクの logger をクロージャで掴まない・静的アクセサ）
                    log = { message ->
                        Logging.getLogger(KonpetolinPwaPlugin::class.java).lifecycle(message)
                    },
                )
            }
        }
    }

    /** テンプレマーカーを `const BUILD = …;` に差し替えて dist に書く（実証済みロジックの集約）。 */
    private fun bake(
        templateFile: File,
        distDir: File,
        cachePrefix: String,
        skipWaiting: Boolean,
        swClientFile: File?,
        log: (String) -> Unit,
    ) {
        val marker = "// __PRECACHE__"
        val template = templateFile.readText()
        // **黙ってバージョンなしを配らない**（テンプレの穴が消えた / dist が無い・空 / 殻の入口が無い）
        check(template.contains(marker)) { "sw.js を焼けません: $templateFile に $marker がありません" }
        check(distDir.isDirectory) { "sw.js を焼けません: dist ディレクトリがありません: $distDir" }

        // 同梱物は**走査の前に**置く ―― dist のハッシュ走査に入ってから precache 一覧・バージョンに入る
        val swClientTarget = swClientFile?.let { src ->
            check(src.isFile) { "sw-client.js を同梱できません: $src がありません" }
            distDir.resolve("sw-client.js").also { it.writeBytes(src.readBytes()) }
        }

        val sha256: (ByteArray) -> String = { bytes ->
            MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { b -> (b.toInt() and 0xff).toString(16).padStart(2, '0') }
        }
        val distFiles = distDir
            .walkTopDown()
            .filter { it.isFile && it.name != "sw.js" }
            .sortedBy { it.relativeTo(distDir).invariantSeparatorsPath }
            .map { "./" + it.relativeTo(distDir).invariantSeparatorsPath to sha256(it.readBytes()) }
            .toList()
        check(distFiles.isNotEmpty()) { "sw.js を焼けません: $distDir が空です" }
        check(distFiles.any { (url, _) -> url == "./index.html" }) {
            "sw.js を焼けません: $distDir に index.html がありません（オフラインの入口が無い）"
        }

        val manifest = distFiles.joinToString(",\n    ") { (url, hash) -> "\"$url\": \"$hash\"" }
        // 12 桁で切る（64 桁を cache 名に載せても Safari の表示で読めない・衝突は実用上無視できる）
        val version = sha256("$manifest\n".toByteArray()).take(12)
        distDir.resolve("sw.js").writeText(
            template.replace(
                marker,
                "const BUILD = { version: \"$version\", cachePrefix: \"$cachePrefix\", skipWaiting: $skipWaiting,\n" +
                    "  assets: {\n    $manifest\n  }\n};",
            ),
        )
        val clientNote = if (swClientTarget != null) " / sw-client.js 同梱" else ""
        log("sw.js を焼きました: バージョン $version / ${distFiles.size} ファイル$clientNote")
    }
}

/**
 * `konpetolinPwa { }` 設定。
 *
 * - [swTemplate] … konpetolin の `pwa/sw/sw.js.template` を指す（必須）
 * - [distDir] … 配布 dist ディレクトリ（必須）
 * - [cachePrefix] … cache 世代の接頭辞（必須。例 `"konpainter-dom"`）
 * - [skipWaiting] … install 時の skipWaiting（既定 false。即時反映運用のアプリだけ true）
 * - [swClient] … `pwa/shell/sw-client.js`（任意・置けば dist へ同梱コピーされ precache 一覧に入る）
 */
abstract class KonpetolinPwaExtension {
    abstract val swTemplate: RegularFileProperty

    abstract val distDir: DirectoryProperty

    abstract val cachePrefix: Property<String>

    abstract val skipWaiting: Property<Boolean>

    abstract val swClient: RegularFileProperty
}
