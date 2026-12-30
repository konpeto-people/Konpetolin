package app.konpetolin.release

/**
 * `konpetolin-release.yml`（各リポの**リリース設定・単一の正**）を読む。
 *
 * YAML ライブラリは積まない（konpetolin の依存を増やさない約束・YAGNI）。
 * 対応形式は平坦な `key: value` と行頭 `#` コメントのみ — 値側の `:` は保持する
 * （`versionSource: gradleProperty:version` の value は `gradleProperty:version`）。
 * 平坦構成が壊れるネスト（インデント付き行）は黙って読み飛ばさず失敗にする。
 *
 * @return `key → value`（trim 済）。重複キー・ネスト行は `failure`
 */
public fun parseReleaseConfig(text: String): Result<Map<String, String>> =
    runCatching {
        text.lines().fold(mutableMapOf<String, String>()) { acc, raw ->
            val line = raw.trim()
            when {
                line.isEmpty() || line.startsWith("#") -> Unit

                raw.startsWith(" ") || raw.startsWith("\t") ->
                    error("konpetolin-release.yml は平坦な `key: value` のみ対応（ネスト行: '$raw'）")

                line.contains(':') -> {
                    val key = line.substringBefore(':').trim()
                    val value = line.substringAfter(':').trim()
                    check(key.isNotEmpty()) { "キー名が空の行: '$raw'" }
                    check(!acc.containsKey(key)) { "設定キーの重複: `$key`" }
                    acc[key] = value
                }

                else -> error("konpetolin-release.yml の行が `key: value` 形式ではありません: '$raw'")
            }
            acc
        }
    }

/** 設定キーの必須/既定をまとめて扱う（`releaseYmlRender` が要求するキー集） */
internal val REQUIRED_CONFIG_KEYS = listOf("versionSource", "konpetolinRef")
