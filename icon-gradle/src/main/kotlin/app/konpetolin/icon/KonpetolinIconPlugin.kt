package app.konpetolin.icon

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.logging.Logging
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.io.copyTo

/**
 * `app.konpetolin.icon` … ビルド時アプリアイコン焼き込みの convention プラグイン（P13）。
 *
 * **Project Property で登録する**（アプリ側に画面も設定ファイルも作らない・ユーザー最終指示）:
 *
 * ```properties
 * # gradle.properties
 * konpetolin.icon=assets/icon-src.png   # 元画像（相対はプロジェクトディレクトリ基準）
 * konpetolin.icon.dist=app/dist         # dist ディレクトリ。**カンマ区切りで複数指定**可
 *                                       # （例 `app/dist,build/devDist`・指定した全 dist へ焼く）
 * # 任意: 既定 3 枚（apple-touch-icon 180 / icon-192 / icon-512）からの逸脱
 * konpetolin.icon.files=icon-192.png:192,icon-512.png:512
 * # 任意: 末尾結線する dist タスク名のかさ増し（既定で syncDist / wasmJsBrowserDistribution を探す）
 * konpetolin.icon.tasks=syncDevDist
 * ```
 *
 * 挙動: `konpetolin.icon` が**無いときは何もしない**（既存の焼き置きアイコン維持）。有るときは
 * `generateKonpetolinIcon` が元画像をセンター クリップの正方形へよしな正規化（[IconNorm]）して
 * `build/konpetolin/icon/` へ書き、`installKonpetolinIcons` が設定した**全 dist へ上書きコピー**する。
 * dist を組むタスク（既定: `syncDist`・`wasmJsBrowserDistribution`）の finalizer として走るため、
 * `Sync` の掃除で消えても必ず焼き戻る（`generateServiceWorker` と同じ「組んだ後に焼く」順序）。
 * `generateServiceWorker` があるアプリでは「アイコン → SW 焼き」の順に寄せる（SW は dist を
 * ハッシュするので、アイコン差し替えがバージョンに必ず乗る）。
 *
 * 残骸の混入防止（Issue #19-②）: `generateKonpetolinIcon` は**描画前に出力ディレクトリを削除**して
 * 書き直す（`konpetolin.icon.files` 仕様変更の残骸が生きたまま dist へ渡らない）。さらに
 * `installKonpetolinIcons` は**仕様 names だけをコピー**する（outRoot の全コピーをしない）。
 *
 * 元画像に EXIF Orientation があれば**正規化前に回転・反転を適用**する（[ExifOrientation]・
 * Issue #19-③。ImageIO は向きメタを無視するため自前）。
 *
 * 短い辺が [IconNorm.MIN_SIDE]px 未満の元画像はビルドを落とす（拡大誤魔化しの禁止・決定③）。
 *
 * 実装上の注意: dist タスクへの結線を `Copy`/`Sync` への `from()` 追加や `is Copy` 判定でやらなかったのは、
 * **includeBuild 跨ぎだと Gradle API 型がクラスローダ違いで別物に見え `instanceof` が偽になる**ため
 * （`Sync_Decorated is Copy == false` を実測）。型判定も型キャストも不要な「finalizer + nio コピー」で結ぶ。
 */
class KonpetolinIconPlugin : Plugin<Project> {
    private val log = Logging.getLogger(KonpetolinIconPlugin::class.java)

    override fun apply(target: Project) {
        // 登録口は全部 Project Property（extension を作らないのが今回の使い勝手の要求）
        val sourceProp = target.providers.gradleProperty("konpetolin.icon")
        if (!sourceProp.isPresent) return
        val dists = IconNorm.parseDists(target.providers.gradleProperty("konpetolin.icon.dist").orNull)
            .ifEmpty {
                throw GradleException(
                    "$target: `konpetolin.icon` の指定には `konpetolin.icon.dist`（dist ディレクトリ、" +
                        "例 `app/dist`。カンマ区切りで複数指定 `app/dist,build/devDist`）も必要です",
                )
            }
        val filesProp = target.providers.gradleProperty("konpetolin.icon.files")
        val extraTasks = IconNorm
            .parseList(target.providers.gradleProperty("konpetolin.icon.tasks").orNull)
            .toSet()
        val logLabel = target.path

        // タスクアクションが Project を掴むと設定キャッシュが壊れる（pwa-gradle と同じ実測教訓）。
        // 参照は provider と値のみに置く
        val srcProvider = target.layout.projectDirectory.file(sourceProp)
        val outDir = target.layout.buildDirectory.dir("konpetolin/icon")
        // dist は設定時に確定の File 値で持つ（provider chained は型解決が歧路になるため simple に。
        // dist 側は `konpetolin.icon.dist` の変更＝設定変更＝再設定なのでこれで十分）
        val destDirFiles = dists.map { java.io.File(target.projectDir, it) }

        val iconTask = target.tasks.register("generateKonpetolinIcon") {
            group = "distribution"
            description = "konpetolin.icon の元画像を正方形へ正規化し アイコン PNG を build/konpetolin/icon/ へ生成する"

            inputs.file(srcProvider)
            inputs.property("files", filesProp.orNull.orEmpty())
            outputs.dir(outDir)

            doLast {
                // 描画前に出力ディレクトリを空にする（Issue #19-②。仕様変更前の残骸が
                // 「outRoot 全コピー」で dist へ渡る経路を断つ）
                val outRoot = outDir.get().asFile
                outRoot.deleteRecursively()
                renderIcons(logLabel, srcProvider.get().asFile, outRoot, filesProp.orNull)
            }
        }

        val installTask = target.tasks.register("installKonpetolinIcons") {
            group = "distribution"
            description = "生成済みアイコン PNG を dist（konpetolin.icon.dist・複数指定可）へ上書きコピーする"

            dependsOn(iconTask)
            // dist 全体を出力にすると dist を組むタスクと出力が重複するため、常に走る（SW と同じ手）
            outputs.upToDateWhen { false }

            doLast {
                val outRoot = outDir.get().asFile
                // outRoot 全コピーではなく仕様 names に限定（Issue #19-②。仕様に無いファイルは dist へ渡さない）
                val files = IconNorm.parseFiles(filesProp.orNull)
                val missing = files.map { outRoot.resolve(it.name) }.filterNot { it.isFile }
                if (missing.isNotEmpty()) {
                    throw GradleException(
                        "$logLabel: 生成アイコンがありません（${missing.joinToString { it.name }}）。" +
                            "generateKonpetolinIcon の実行を確認してください（$outRoot）",
                    )
                }
                for (destRoot in destDirFiles) {
                    destRoot.mkdirs()
                    for (f in files) {
                        outRoot.resolve(f.name).copyTo(destRoot.resolve(f.name), overwrite = true)
                    }
                    logger.lifecycle(
                        "$logLabel: アイコンを dist へ焼き込みました" +
                            "（$destRoot: ${files.joinToString { it.name }}）",
                    )
                }
            }
        }

        // dist を組むタスクの finalizer として結ぶ（`Sync` の掃除後に必ず焼ける順序）。
        // SW を焼くアプリは「アイコン → SW」の順に寄せる（SW 側も dist を読む finalizer のため、
        // 追加順だけでは順序が決まらない。`mustRunAfter` で明示する）
        val wireNames = setOf("syncDist", "wasmJsBrowserDistribution") + extraTasks
        target.afterEvaluate {
            for (n in wireNames) {
                target.tasks.findByName(n)?.finalizedBy(installTask)
            }
            target.tasks.findByName("generateServiceWorker")?.mustRunAfter(installTask)
        }
    }

    /**
     * 元画像を読み、正規化して PNG を書き出す（タスクアクションから呼ばれる描画部分）。
     *
     * @param logLabel 失敗・ログメッセージ用のパス（ビルドログでどのアプリかわかるようにする）
     * @param srcFile 元画像ファイル（PNG/JPEG など ImageIO の読める形式）
     * @param outRoot 出力ディレクトリ（`build/konpetolin/icon/`・呼出側が描画前に空にしている）
     * @param filesSpec `konpetolin.icon.files` プロパティ生の値（null/空で既定 3 枚）
     */
    private fun renderIcons(
        logLabel: String,
        srcFile: java.io.File,
        outRoot: java.io.File,
        filesSpec: String?,
    ) {
        // バイトを 1 度読み、ImageIO のデコードと EXIF 向き読取りの両方に使う
        // （ImageIO は Orientation を無視するので、向けた後の寸法でクリップ判定する・Issue #19-③）
        val bytes = srcFile.readBytes()
        val decoded = ImageIO.read(java.io.ByteArrayInputStream(bytes))
            ?: throw GradleException(
                "$logLabel: アイコンの元画像が読めませんでした: $srcFile（PNG/JPEG など ImageIO の読める形式で）",
            )
        val orientation = ExifOrientation.parse(bytes)
        val source = if (orientation != null && orientation in 2..8) {
            log.lifecycle("$logLabel: EXIF Orientation=$orientation を適用して向けます")
            ExifOrientation.apply(decoded, orientation)
        } else {
            decoded
        }
        val side = orBuildFail(logLabel) { IconNorm.squareSide(source.width, source.height) }
        val files = orBuildFail(logLabel) { IconNorm.parseFiles(filesSpec) }
        outRoot.mkdirs()
        val cropX = IconNorm.cropX(source.width, side)
        val cropY = IconNorm.cropY(source.height, side)
        for (f in files) {
            val out = BufferedImage(f.px, f.px, BufferedImage.TYPE_INT_ARGB)
            val g = out.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            // 元画像の切り出し正方形 → 出力 px へ（拡大は「よしな」で許容・plan §2）
            g.drawImage(
                source,
                0, 0, f.px, f.px,
                cropX, cropY, cropX + side, cropY + side,
                null,
            )
            g.dispose()
            ImageIO.write(out, "png", outRoot.resolve(f.name))
        }
        log.lifecycle(
            "$logLabel: アイコン生成 ${files.joinToString { "${it.name}(${it.px}px)" }}" +
                "（元 ${source.width}x${source.height}・clip ${side}px）",
        )
    }

    /**
     * 純ロジック（[IconNorm] の `require`）の失敗を、ビルドログ用ラベルを付けたビルド失敗へ変換する。
     *
     * `squareSide`（元画像サイズ）と `parseFiles`（files 仕様）で同じ失敗の形に揃える。
     *
     * @param logLabel 失敗メッセージ先頭に付けるアプリパス
     * @param block 純ロジックの呼び出し（失敗は `IllegalArgumentException` を投げる前提）
     * @return `block` の成功値
     * @throws GradleException `block` が失敗した場合（元例外を cause に保持）
     */
    private fun <T> orBuildFail(
        logLabel: String,
        block: () -> T,
    ): T =
        runCatching(block).fold(
            onSuccess = { it },
            onFailure = { e -> throw GradleException("$logLabel: ${e.message}", e) },
        )
}
