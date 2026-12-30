package app.konpetolin.release

import java.io.File

/**
 * `libs.versions.toml` の `[versions]` ブロックからキー 1 個を読む
 * （`releaseCheck` の軸 2/3 突合用 — pin されている `konpetolin` バージョンと `kotlin` バージョン）。
 *
 * TOML パーサは積まない（YAGNI・読取専用で必要な形は `key = "value"` のみ・
 * konpetolin は依存を増やさない約束）。`[versions]` 以外のブロック（`[libraries]` 等の
 * `version.ref = "..."`）は読まない — ブロック境界だけで文脈を区切る浅い走査。
 *
 * @param file `libs.versions.toml` のパス
 * @param key `[versions]` 内のキー名（`konpetolin` / `kotlin` など）
 * @return 値（クォートと空白を除いた文字列）。セクション/キー無し・重複は `failure`
 */
public fun versionsTomlVersion(
    file: File,
    key: String,
): Result<String> =
    runCatching {
        check(file.isFile) { "libs.versions.toml が見つかりません: ${file.path}" }
        var inVersions = false
        val hits =
            file.readLines().mapNotNull { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("[") -> {
                        inVersions = line.removeSuffix("]").removePrefix("[").trim() == "versions"
                        null
                    }

                    inVersions && (line.startsWith("$key =") || line.startsWith("$key=")) ->
                        line.substringAfter('=').trim().trim('"')

                    else -> null
                }
            }
        check(hits.size == 1) {
            when (hits.size) {
                0 -> "${file.name} の [versions] にキー `$key` がありません"
                else -> "${file.name} の [versions] にキー `$key` が ${hits.size} 個あります"
            }
        }
        hits.single().also { check(it.isNotEmpty()) { "[versions] の `$key` が空です" } }
    }
