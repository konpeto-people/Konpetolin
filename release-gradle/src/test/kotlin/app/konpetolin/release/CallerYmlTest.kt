package app.konpetolin.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReleaseConfigTest {
    @Test
    fun `平坦 key colon value - 値側のコロンは保持（spec 表記が生きたまま通る）`() {
        val config =
            parseReleaseConfig(
                """
                # コメント行は無視
                versionSource: gradleProperty:version
                konpetolinRef: release-v1
                """.trimIndent(),
            ).getOrThrow()
        assertEquals("gradleProperty:version", config.getValue("versionSource"))
        assertEquals("release-v1", config.getValue("konpetolinRef"))
    }

    @Test
    fun `重複キーとネスト行は黙らない（平坦構成の契約）`() {
        assertTrue(parseReleaseConfig("a: 1\na: 2").isFailure)
        assertTrue(parseReleaseConfig("a: 1\n  b: 2").isFailure)
        assertTrue(parseReleaseConfig("key without colon").isFailure)
    }
}

class CallerYmlTest {
    private val config =
        mapOf(
            "versionSource" to "pbxprojMarketing:KonpeTools.xcodeproj/project.pbxproj",
            "konpetolinRef" to "release-v1",
        )

    @Test
    fun `生成 yml は thin caller - reusable workflow のピンと入力だけ`() {
        val yml = renderCallerReleaseYml(config).getOrThrow()
        assertTrue(yml.contains("uses: konpeto-people/Konpetolin/.github/workflows/release-lib.yml@release-v1"))
        // tool-ref は reusable ピンと同値が乗る（wire と tool の 1 ピン同期・§11-4）
        assertTrue(yml.contains("tool-ref: \"release-v1\""))
        assertTrue(yml.contains("version-source: \"pbxprojMarketing:KonpeTools.xcodeproj/project.pbxproj\""))
        // 生成物にテンプレ痕跡が残っていないこと＝置換漏れ検査
        // （`{{` 全体を見ない — GitHub Actions 式 `${{ ... }}` は正当な含まれ方をする）
        assertFalse(yml.contains("{{versionSource}}"))
        assertFalse(yml.contains("{{konpetolinRef}}"))
    }

    @Test
    fun `必須キー欠けは既定を入れない（失敗で合図）`() {
        assertTrue(renderCallerReleaseYml(config - "konpetolinRef").isFailure)
        assertTrue(renderCallerReleaseYml(config + ("konpetolinRef" to "  ")).isFailure)
    }

    @Test
    fun `設定→生成は決定的（releaseYmlCheck の diff ゼロ成立の前提）`() {
        assertEquals(renderCallerReleaseYml(config).getOrThrow(), renderCallerReleaseYml(config).getOrThrow())
    }

    @Test
    fun `buildinfo キーは既定空で乗る（未設定リポはステップスキップ）と設定値はそのまま乗る`() {
        val plain = renderCallerReleaseYml(config).getOrThrow()
        assertFalse(plain.contains("{{buildinfoDir}}"))
        assertTrue(plain.contains("buildinfo-dir: \"\""))
        val withB =
            renderCallerReleaseYml(config + ("buildinfoDir" to "shared/src/commonMain/kotlin")).getOrThrow()
        assertTrue(withB.contains("buildinfo-dir: \"shared/src/commonMain/kotlin\""))
    }
}
