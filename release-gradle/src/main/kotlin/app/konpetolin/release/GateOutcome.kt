package app.konpetolin.release

/**
 * 採番ゲートの判定結果（release.yml の bash ゲート「解決 → 審査 → bump 可否」を集約した唯一の正）。
 *
 * 各分岐を `sealed interface` で明示する — bash 実装では「何をスキップして何を失敗にするか」が
 * comments と exit code に散っていた（しかも 3 リポで漂移）。判定の政策はここに 1 本。
 */
public sealed interface GateOutcome {
    /** 採番対象の PR が無い / 基準 published Release が無い → **何もしない**（失敗ではない） */
    public data object NoTarget : GateOutcome

    /** 解決版 == 現値 → bump しない（ドラフト更新だけ走る） */
    public data object Unchanged : GateOutcome

    /** [version] へ bump してよい（書き手は `VersionSource.write` のみ） */
    public data class Bump(
        public val version: Semver,
    ) : GateOutcome

    /**
     * 失敗として弾くケース（非厳密 semver・ダウングレード）。
     * 放置すると次の採番解析が全部壊れるので、**黙ってスキップにしない**の意図を型に残す。
     */
    public data class Rejected(
        public val reason: String,
    ) : GateOutcome
}

/**
 * Release Drafter が解決した版 [resolved] とバージョン源の現値 [current] から bump 可否を判定する。
 *
 * 大小比較は [Semver] の数値比較（`sort -V` と key 演算の分裂をここで統合）。
 *
 * @param resolved ドラフター解決値。空/空白/無しは「対象なし」＝ [GateOutcome.NoTarget]
 * @param current バージョン源（gradle.properties / pbxproj）から読んだ現値
 */
public fun resolveGate(
    resolved: String?,
    current: String,
): GateOutcome {
    val resolvedTrimmed = resolved?.trim().orEmpty()
    if (resolvedTrimmed.isEmpty()) {
        return GateOutcome.NoTarget
    }
    val currentSemver =
        current.asSemverOrNull()
            ?: return GateOutcome.Rejected(
                "現値 '$current' が厳密 semver (MAJOR.MINOR.PATCH・先頭ゼロ無し) ではありません。" +
                    "非厳密が混ざると次回以降の採番解析が全部壊れます",
            )
    val resolvedSemver =
        resolvedTrimmed.asSemverOrNull()
            ?: return GateOutcome.Rejected("解決値 '$resolvedTrimmed' が厳密 semver ではありません")
    return when {
        resolvedSemver == currentSemver -> GateOutcome.Unchanged

        resolvedSemver < currentSemver -> GateOutcome.Rejected(
            "解決値 $resolvedSemver は現値 $currentSemver より古いバージョンです。" +
                "published Release のタグとバージョン源を確認してください",
        )

        else -> GateOutcome.Bump(resolvedSemver)
    }
}
