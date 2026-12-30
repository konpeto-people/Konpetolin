package app.konpetolin.release

import java.io.File

/**
 * `gradle.properties` の `<key>=` をバージョン源として読む書く（KM `version=`・KP `konpainter.app.version=`）。
 *
 * 1 キー = 1 行を契約とする（**重複キーは failure** — bash の `head -n1` は重複を黙って先頭採用して
 * いた。ここは通さない）。改行コード（LF/CRLF）はマッチ範囲の外なので書き換えでも保持される。
 */
public data class GradlePropertySource(
    /** `konpetolin-release.yml` の spec が決めるキー名（`Regex.escape` で扱う） */
    public val key: String,
    /** ファイル名（既定はルート `gradle.properties`・モジュール側を正にしたい場合に変更可） */
    public val fileName: String = "gradle.properties",
) : VersionSource {
    private val lineRegex = Regex("^${Regex.escape(key)}=.*$", RegexOption.MULTILINE)

    override fun read(root: File): Result<String> =
        runCatching {
            val text = requireSourceFile(root, fileName, fileName).readText()
            val hits = lineRegex.findAll(text).toList()
            check(hits.size == 1) {
                when (hits.size) {
                    0 -> "$fileName にキー `$key` がありません"
                    else -> "$fileName にキー `$key` が ${hits.size} 個あります（単一の正が壊れています）"
                }
            }
            hits.single().value.substringAfter('=').trim().also { value ->
                check(value.isNotEmpty()) { "$fileName の `$key` が空です" }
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
            val file = requireSourceFile(root, fileName, fileName)
            val text = file.readText()
            val hit = lineRegex.findAll(text).single()
            val replacement = "$key=$version"
            val updated = text.replaceRange(hit.range, replacement)
            // 1 行だけ変わるはず。行数変化・複数行変化は実装事故なので書かずに落ちる
            saveVerifiedRewrite(file, text, updated, expectedDiffLines = 1)
        }
}

/** 行数（改行コードの差異に耐えるため readLines 基準） */
internal fun lineCount(text: String): Int =
    text.lines().size

/** 行単位で違う行数（書き込み前の「版以外動かさない」検証用） */
internal fun diffLineCount(
    before: String,
    after: String,
): Int =
    before.lines().zip(after.lines()).count { (a, b) -> a != b }
