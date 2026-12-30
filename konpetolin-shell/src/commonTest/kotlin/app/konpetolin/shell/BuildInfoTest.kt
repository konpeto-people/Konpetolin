package app.konpetolin.shell

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * `BuildInfo`（P13 B7・`generateBuildInfo` の生成物）の契約テスト。
 *
 * 「テストが版本源と同じ正を見る」（親 plan §8-2）の実装: ゲートを通過した値だけが
 * `APP_VERSION` に入るので、**厳密 semver 形式であること**をここで張る。
 * 生成配線（commonMain srcDir）が壊れていればそもそもコンパイルが落ちる。
 */
class BuildInfoTest {
    @Test
    fun `APP_VERSION は厳密 semver（版本源の単一正と地続き）`() {
        val strict = Regex("^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$")
        assertTrue(
            strict.matches(BuildInfo.APP_VERSION),
            "BuildInfo.APP_VERSION='${BuildInfo.APP_VERSION}' が厳密 semver でない（生成物の配線・版本源を疑う）",
        )
    }
}
