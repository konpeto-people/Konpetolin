package app.konpetolin.release

import java.io.File

/**
 * バージョン源（**アプリバージョンの単一の正**）の読み書きの口（親 plan §2 軸 1・§8-1）。
 *
 * キー名・置き場所は統一しない — KM `gradle.properties:version=` /
 * KP `konpainter.app.version` / KT `pbxproj MARKETING_VERSION` の差は**意味の差**
 * （アプリバージョン vs Gradle project.version vs Xcode 語彙）。この口が「リポの差を吸収する
 * 共通口」で、統一するのは挙動（単一の正・厳密 semver・**書き手はこの実装のみ**）だけ。
 *
 * 読み書きは `Result` で返す（`runCatching` 前提。失敗理由はゲート/チェックが文言に出せる形で）。
 */
public sealed interface VersionSource {
    /**
     * バージョン源の現値を読む（trim 済み文字列。**厳密 semver かはここでは判定しない** —
     * 判定は [resolveGate] / `releaseCheck` の政策）。
     *
     * @param root リポジトリのルートディレクトリ
     * @return 現値。ファイル不在・キー不在・重複・空値は `failure`
     */
    public fun read(root: File): Result<String>

    /**
     * バージョン源の現値を [version] に書き換える（**唯一の書き手**。sed を各リポに置かない）。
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
    check(file.canonicalFile.path.startsWith(rootPath)) { "バージョン源がルート外を指しています: $relativePath" }
    return file
}

/**
 * 相対パスのバージョン源ファイルを解決し存在まで検証する（`VersionSource` 実装クラス共通の読み取り入口）。
 *
 * @param root リポジトリのルートディレクトリ
 * @param relativePath ルートからの相対パス（[relativeFile] でルート外検査付き）
 * @param label エラー文言に使うファイルの呼び名（キー名や `pbxproj` など、読み手に何が無いかわかる語）
 * @return 存在するファイル。不在は例外（呼び出し側の `runCatching` が `failure` に変換する）
 */
internal fun requireSourceFile(
    root: File,
    relativePath: String,
    label: String,
): File {
    val file = relativeFile(root, relativePath)
    check(file.isFile) { "$label が見つかりません: ${file.path}" }
    return file
}

/**
 * 書き換えが意図した行数だけ動いたことを検証してから保存する（[VersionSource.write] の実装契約の関門）。
 *
 * 差分行数 == [expectedDiffLines] かつ総行数不変でなければ**保存せずに落ちる**（実装事故を
 * リポジトリに書かない）。検証を 1 本に集約し、実装クラスごとの検証の甘さの漂移を防ぐ。
 *
 * @param sourceFile 保存先（[requireSourceFile] で解決済みのファイル）
 * @param before 書き換え前の全文
 * @param after 書き換え後の全文
 * @param expectedDiffLines 動くべき行数（`gradle.properties` は 1・`MARKETING_VERSION` は該当行数）
 */
internal fun saveVerifiedRewrite(
    sourceFile: File,
    before: String,
    after: String,
    expectedDiffLines: Int,
) {
    check(diffLineCount(before, after) == expectedDiffLines && lineCount(before) == lineCount(after)) {
        "書き換えが ${sourceFile.name} の $expectedDiffLines 行に収まりません（実装事故）。保存しません"
    }
    sourceFile.writeText(after)
}
