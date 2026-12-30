package app.konpetolin.release

import java.io.File

/**
 * Xcode プロジェクト（project.pbxproj）の `MARKETING_VERSION` を版本源として読む書く（KT）。
 *
 * **設計判断: plist パーサで parse しない**（親 plan §8-3）。project.pbxproj は OpenStep plist で、
 * パーサで parse→serialize するとファイル全体が再構成され、巨大 diff と UUID 並べ替えで
 * Xcode プロジェクトを壊すリスク源になる。よって**行アンカー置換**（該当行の値部分だけ・
 * 差分は該当行数と一致することを保存前に検証）が正。
 *
 * `CURRENT_PROJECT_VERSION`（build number）は射程外（親 plan §7）。
 */
public data class PbxprojSource(
    /** ルートからの相対パス（KT: `KonpeTools.xcodeproj/project.pbxproj`） */
    public val relativePath: String,
) : VersionSource {
    private val entryRegex =
        Regex("^([ \\t]*)MARKETING_VERSION = ([^;\\r\\n]+);[ \\t]*$", RegexOption.MULTILINE)

    override fun read(root: File): Result<String> =
        runCatching {
            val hits = entryRegex.findAll(requireText(root)).toList()
            check(hits.isNotEmpty()) { "$relativePath に `MARKETING_VERSION` がありません" }
            val values = hits.map { it.groupValues[2].trim() }.distinct()
            // 複数 buildConfiguration（Debug/Release 等）で値が割れている = 単一正が壊れている。
            // 現 bash の `head -n1` はこれを黙って隠していた。ここは通さない
            check(values.size == 1) {
                "`MARKETING_VERSION` の値が混在しています（${hits.size} 箇所・${values.joinToString()}）。" +
                    "全箇所一致が単一正の条件です"
            }
            values.single().also { value ->
                check(value.isNotEmpty()) { "`MARKETING_VERSION` の値が空です" }
            }
        }

    override fun write(
        root: File,
        version: Semver,
    ): Result<Unit> =
        read(root).mapCatching { currentValue ->
            if (currentValue == version.toString()) {
                return@mapCatching
            }
            val text = requireText(root)
            val hits = entryRegex.findAll(text).toList()
            val updated =
                hits.foldRight(text) { hit, acc ->
                    val indent = hit.groupValues[1]
                    acc.replaceRange(hit.range, "$indent" + "MARKETING_VERSION = $version;")
                }
            // 差分は MARKETING_VERSION 行数とちょうど一致するはず（版以外動かさない契約）
            check(diffLineCount(text, updated) == hits.size && lineCount(text) == lineCount(updated)) {
                "書き換えが MARKETING_VERSION の ${hits.size} 行に収まりません（実装事故）。保存しません"
            }
            File(relativeFile(root, relativePath).path).writeText(updated)
        }

    private fun requireText(root: File): String {
        val file = relativeFile(root, relativePath)
        check(file.isFile) { "pbxproj が見つかりません: ${file.path}" }
        return file.readText()
    }
}
