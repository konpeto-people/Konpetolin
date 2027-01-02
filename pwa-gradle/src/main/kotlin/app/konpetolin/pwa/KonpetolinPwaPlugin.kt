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
 *
 * **アプリ名・ページタイトル焼き（P20）**は Project Property で登録する
 * （`konpetolin.pwa.name` が無いときは完全に無動作）:
 *
 * ```properties
 * konpetolin.pwa.name=Konpetomoide    # manifest name + <title> を書き換える
 * konpetolin.pwa.short-name=konpe     # 任意。manifest short_name（省略時 name に追随）
 * konpetolin.pwa.name.dist=build/devDist   # 任意。カンマ区切り。**追加** dist（既定の distDir に足す）
 * konpetolin.pwa.name.tasks=syncDevDist    # 任意。追加 dist を組むタスク名（finalizer 結線のかさ増し）
 * ```
 *
 * 本番 dist（`konpetolinPwa.distDir`）は `generateServiceWorker` のハッシュ走査の**直前**に焼く
 * （ハッシュが見る dist は常に名前焼き後。`mustRunAfter` を増やさず順序が決まり、SW バージョンに必ず乗る）。
 * 追加 dist（dev など SW を焼かない流路）は `bakeKonpetolinNames` を dist タスクの finalizer で結ぶ。
 * 書き換えは [NameBake] のバイトレベル 1 箇所置換で、0・複数箇所該当はビルドを落とす
 * （黙って名前なしを配らない）。冪等なので同一 dist を二重に焼いても無害。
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

        // ---- アプリ名・ページタイトル焼き（P20・`konpetolin.pwa.name` が無ければ完全に無動作）----
        // 信頼境界: JSON/HTML に素で埋める値なので設定時に検証して早く落とす。
        // 値はたまたま (name, shortName) の対で保持し、タスクアクションは Project を掴まない
        // （設定キャッシュ安全・教訓 B-1 系）
        val nameToBake: Pair<String, String?>? = target.providers.gradleProperty("konpetolin.pwa.name")
            .orNull
            ?.let { raw ->
                NameBake.requireSafeName(raw, "konpetolin.pwa.name") to
                    target.providers.gradleProperty("konpetolin.pwa.short-name").orNull
                        ?.let { NameBake.requireSafeName(it, "konpetolin.pwa.short-name") }
            }
        if (nameToBake != null) {
            // 追加 dist（dev など）は設定時に確定の File 値で持つ（icon プラグインと同じ手・
            // 相対はプロジェクトディレクトリ基準）。既定の distDir は extension が後設定なので
            // 上の distDirProp をそのまま doLast で解決する
            val extraDists = parseDistList(target.providers.gradleProperty("konpetolin.pwa.name.dist").orNull)
                .map { File(target.projectDir, it) }
            val bakeNames = target.tasks.register("bakeKonpetolinNames") {
                group = "distribution"
                description = "dist の index.html <title> と manifest name/short_name を konpetolin.pwa.name へ書き換える"
                // dist を出力にすると dist タスクと循環するため、常に走る（SW 焼きと同じ手）
                outputs.upToDateWhen { false }
                doLast {
                    val dirs = listOfNotNull(distDirProp.orNull?.asFile) + extraDists
                    check(dirs.isNotEmpty()) {
                        "名前を焼けません: konpetolin.pwa.name 指定には konpetolinPwa.distDir（または name.dist）が必要"
                    }
                    for (dir in dirs.distinct()) {
                        bakeNamesInto(dir, nameToBake.first, nameToBake.second)
                    }
                }
            }
            // dist を組むタスクの finalizer で結ぶ（dev dist など SW を焼かない流路も名前をそろえる。
            // 型判定はしない ―― includeBuild 跨ぎで instanceof が偽になる実測教訓・icon と同じ）
            val bakeWireNames = setOf("syncDist", "wasmJsBrowserDistribution") +
                parseDistList(target.providers.gradleProperty("konpetolin.pwa.name.tasks").orNull)
            target.afterEvaluate {
                for (n in bakeWireNames) {
                    target.tasks.findByName(n)?.finalizedBy(bakeNames)
                }
            }
        }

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
                    name = nameToBake?.first,
                    shortName = nameToBake?.second,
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
        name: String?,
        shortName: String?,
        log: (String) -> Unit,
    ) {
        val marker = "// __PRECACHE__"
        val template = templateFile.readText()
        // **黙ってバージョンなしを配らない**（テンプレの穴が消えた / dist が無い・空 / 殻の入口が無い）
        check(template.contains(marker)) { "sw.js を焼けません: $templateFile に $marker がありません" }
        check(distDir.isDirectory) { "sw.js を焼けません: dist ディレクトリがありません: $distDir" }

        // 名前焼きはハッシュ走査の**直前**: ここを通った dist を precache 一覧が読むので、
        // 名前変更は必ず SW バージョンに乗る（mustRunAfter を増やさずに順序が決まる）
        if (name != null) {
            bakeNamesInto(distDir, name, shortName)
        }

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

    /**
     * dist の `index.html` / `manifest.webmanifest` を名前へ書き換える（冪等・同じ名前で再適用は無変更）。
     *
     * 該当箇所の検査（ちょうど 1 箇所）は [NameBake] がやる。ファイル不在はビルド失敗で、
     * 黙って名前なしを配らない。
     *
     * @param distDir 焼き先 dist
     * @param name `konpetolin.pwa.name`（検証済み）
     * @param shortName `konpetolin.pwa.short-name`（検証済み・未指定なら manifest で name に追随）
     */
    private fun bakeNamesInto(distDir: File, name: String, shortName: String?) {
        check(distDir.isDirectory) { "名前を焼けません: dist ディレクトリがありません: $distDir" }
        val index = distDir.resolve("index.html")
        check(index.isFile) { "名前を焼けません: $distDir に index.html がありません" }
        val manifest = distDir.resolve("manifest.webmanifest")
        check(manifest.isFile) { "名前を焼けません: $distDir に manifest.webmanifest がありません（name 指定時の正書）" }
        index.writeText(NameBake.bakeTitle(index.readText(), name))
        manifest.writeText(NameBake.bakeManifest(manifest.readText(), name, shortName))
        val shortNote = if (shortName == null) "" else " / short_name=$shortName"
        Logging.getLogger(KonpetolinPwaPlugin::class.java)
            .lifecycle("名前を焼きました: $distDir（name=$name$shortNote）")
    }

    /**カンマ区切りの解釈（trim・空要素除去・重複除去・`konpetolin.icon.dist` と同じ書式）。 */
    private fun parseDistList(spec: String?): List<String> =
        spec?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct().orEmpty()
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
