package app.konpetolin.release

import java.io.File

/**
 * 版本源（**アプリ版本の単一正**）の読み書き接口（親 plan §2 軸 1・§8-1）。
 *
 * キー名・置き場所は統一しない — KM `gradle.properties:version=` /
 * KP `konpainter.app.version` / KT `pbxproj MARKETING_VERSION` の差は**意味の差**
 * （アプリ版本 vs Gradle project.version vs Xcode 語彙）。この接口が「リポの差を吸収する
 * 共通口」で、統一するのは挙動（単一正・厳密 semver・**書き手はこの実装のみ**）だけ。
 *
 * 読み書きは `Result` で返す（`runCatching` 前提。失敗理由はゲート/チェックが文言に出せる形で）。
 */
public sealed interface VersionSource {
    /**
     * 版本源の現値を読む（trim 済み文字列。**厳密 semver かはここでは判定しない** —
     * 判定は [resolveGate] / `releaseCheck` の政策）。
     *
     * @param root リポジトリのルートディレクトリ
     * @return 現値。ファイル不在・キー不在・重複・空値は `failure`
     */
    public fun read(root: File): Result<String>

    /**
     * 版本源の現値を [version] に書き換える（**唯一の書き手**。sed を各リポに置かない）。
     *
     * 版以外の一バイトも動かないこと（インデント・改行コード・他の行）が実装契約。
     * 現値が既に [version] と同値なら何も書かない（no-op・成功）。
     *
     * @param root リポジトリのルートディレクトリ
     * @return 成否。読み取り不可（キー不在・重複・混在）は `failure`
     */
    public fun write(
        root: File,
        version: Semver,
    ): Result<Unit>
}

/**
 * リリース設定（`konpetolin-release.yml`）に書く version source spec 文字列を解決する。
 *
 * 対応 spec:
 * - `gradleProperty:<key>` … `<root>/gradle.properties` の `<key>=` 行
 * - `pbxprojMarketing:<relative/path.pbxproj>` … Xcode プロジェクトの `MARKETING_VERSION`
 *
 * @return 解決結果。未知の prefix・キー/パスの空は `failure`（**黙って既定にしない**）
 */
public fun parseVersionSourceSpec(spec: String): Result<VersionSource> =
    runCatching {
        val trimmed = spec.trim()
        when {
            trimmed.startsWith("gradleProperty:") ->
                GradlePropertySource(trimmed.removePrefix("gradleProperty:").trim().requireKey())

            trimmed.startsWith("pbxprojMarketing:") ->
                PbxprojSource(trimmed.removePrefix("pbxprojMarketing:").trim().requireKey())

            else -> error("不明な version source spec: '$spec'（`gradleProperty:<key>` / `pbxprojMarketing:<path>` のいずれか）")
        }
    }

/** spec のキー・パス部分が空なら「どのキー/ファイルか」が不明のまま通さない */
private fun String.requireKey(): String {
    check(isNotEmpty()) { "spec のキー（またはパス）が空です" }
    return this
}

/** `root` からの相対パスファイルを安全に解決する（`..` でルート外へ出ないための浅い検査） */
internal fun relativeFile(
    root: File,
    relativePath: String,
): File {
    val file = File(root, relativePath)
    val rootPath = root.canonicalFile.path + File.separator
    check(file.canonicalFile.path.startsWith(rootPath)) { "版本源がルート外を指しています: $relativePath" }
    return file
}
