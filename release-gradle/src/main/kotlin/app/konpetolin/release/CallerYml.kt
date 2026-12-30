package app.konpetolin.release

/**
 * 各リポに置く thin caller の `release.yml` を、同梱テンプレ + リリース設定から描く
 * （親 plan §9-3「yml は生成物・正は `konpetolin-release.yml`」）。
 *
 * テンプレは `src/main/resources/app/konpetolin/release/caller-release.yml.tmpl`
 * （`{{key}}` を設定値で置換するだけ。**テンプレにビジネスロジックを置かない** —
 * ゲート/bump の実体は reusable workflow + tool タスク側。`{{` を含まない行は素通し）。
 *
 * @param config [parseReleaseConfig] の結果。必須キーは [REQUIRED_CONFIG_KEYS]
 * @return 生成 yml の全文。必須キー欠けは `failure`（黙って既定を入れない）
 */
public fun renderCallerReleaseYml(config: Map<String, String>): Result<String> =
    runCatching {
        REQUIRED_CONFIG_KEYS.forEach { key ->
            check(!config[key].isNullOrBlank()) {
                "konpetolin-release.yml に必須キー `$key` がありません"
            }
        }
        val withDefaults = OPTIONAL_CONFIG_KEYS.entries.fold(config) { acc, entry ->
            acc + (entry.key to (acc[entry.key]?.takeIf { it.isNotBlank() } ?: entry.value))
        }
        (REQUIRED_CONFIG_KEYS + OPTIONAL_CONFIG_KEYS.keys).fold(loadCallerTemplate()) { text, key ->
            text.replace("{{$key}}", withDefaults.getValue(key))
        }
    }

private const val TEMPLATE_PATH = "caller-release.yml.tmpl"

/** 無くても生成できるキー（既定は空 = reusable workflow 側で「対象無し」扱いのステップスキップ） */
internal val OPTIONAL_CONFIG_KEYS = mapOf("buildinfoDir" to "", "buildinfoPackage" to "")

/**
 * テンプレを読む（同 package のリソース）。読み込み失敗は実装事故として例外。
 *
 * 注: リソース参照に [Semver] の classloader を使うのは「同じビルドに同居している」ことの
 * 明示（tool build の classpath にリソースが乗る構成・親 plan §10）。
 */
private fun loadCallerTemplate(): String =
    requireNotNull(Semver::class.java.getResourceAsStream(TEMPLATE_PATH)) {
        "リリース caller テンプレが見つかりません: $TEMPLATE_PATH（ビルド事故）"
    }.reader().readText()
