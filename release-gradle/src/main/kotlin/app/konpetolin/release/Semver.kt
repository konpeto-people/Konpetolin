package app.konpetolin.release

/**
 * 厳密 semver（`MAJOR.MINOR.PATCH`）。リリース採番の政策は 3 数字のみ —
 * prerelease / build metadata は**解釈しない**（Release Drafter が前のタグを解析できなくする
 * 原因そのものが非厳密文字列なので、入口で弾く。教訓: KP `kb-semver-release`）。
 *
 * 各パートの桁に上限は無い（`1.10.0`・`1.0.150` を素直に許す）。
 * これは 3 リポのコピーゲートが割れていた地点で、KP 側の `10000*MAJOR+100*MINOR+PATCH`
 * key 演算は各パート 2 桁超で誤判定する潜在バグだった（親 plan §1 実測）。
 * **このクラスの比較がその統合正**。先頭ゼロ（`01.0.0`）は非厳密として弾く。
 */
public data class Semver(
    public val major: Int,
    public val minor: Int,
    public val patch: Int,
) : Comparable<Semver> {
    /** ドラフトタグ・`version=` 行・`MARKETING_VERSION` に書く文字列そのもの */
    override fun toString(): String =
        "$major.$minor.$patch"

    /** 辞書式（major → minor → patch）。桁数に依存しない数値比較（key 演算の罜を構造的に消す） */
    override fun compareTo(other: Semver): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
}

private val STRICT_SEMVER = Regex("^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$")

/**
 * 厳密 semver として読めるか。読めなければ null（**例外ではなく null** —
 * ゲートが「非厳密は失敗」という**政策を明示的に判定**するため、ここで落ちない）。
 *
 * @receiver 採番解決値やバージョン源から読んだ生文字列（前後空白は許容）
 */
public fun String.asSemverOrNull(): Semver? {
    val match = STRICT_SEMVER.matchEntire(trim()) ?: return null
    // 形式は通っても値が Int を越える採番（10 桁超）は semver として読めない。
    // `toInt()` の例外が素抜けすると resolveGate が Rejected でなくクラッシュするので
    // **非厳密として null** に潰す（ゲートが政策として弾ける形にする）
    val parts = match.destructured.toList().map { it.toIntOrNull() ?: return null }
    return Semver(parts[0], parts[1], parts[2])
}

/**
 * `releaseCheck` 用の述語。バージョン源の現値が厳密 semver かどうか。
 *
 * @receiver バージョン源から読んだ現値
 */
public val String.isStrictSemver: Boolean
    get() = asSemverOrNull() != null
