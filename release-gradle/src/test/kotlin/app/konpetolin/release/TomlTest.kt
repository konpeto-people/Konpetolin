package app.konpetolin.release

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TomlTest {
    private val toml =
        """
        |[versions]
        |kotlin = "2.4.21"
        |konpetolin = "0.2.5"
        |
        |[libraries]
        |kotlin-stdlib = { module = "org.jetbrains.kotlin:kotlin-stdlib", version.ref = "kotlin" }
        |
        |[plugins]
        |kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
        |
        """.trimMargin()

    @Test
    fun `versions セクションのキーを読める - pin 突合（軸 2・軸 3）の入口`() {
        val repo = tempRepo(mapOf("gradle/libs.versions.toml" to toml))
        val tomlFile = File(repo, "gradle/libs.versions.toml")
        assertEquals("0.2.5", versionsTomlVersion(tomlFile, "konpetolin").getOrThrow())
        assertEquals("2.4.21", versionsTomlVersion(tomlFile, "kotlin").getOrThrow())
    }

    @Test
    fun `versions セクション外は文脈違い - version ref をキー取り違えしない・不在は failure`() {
        val repo = tempRepo(mapOf("gradle/libs.versions.toml" to toml))
        val tomlFile = File(repo, "gradle/libs.versions.toml")
        // `kotlin-stdlib` は [libraries] の行頭キー。[versions] 対象なので見えてはならない
        assertTrue(versionsTomlVersion(tomlFile, "kotlin-stdlib").isFailure)
        assertTrue(versionsTomlVersion(tomlFile, "nope").isFailure)
        assertTrue(versionsTomlVersion(File(repo, "missing.toml"), "kotlin").isFailure)
    }

    @Test
    fun `versions 内の重複キーは failure - 他のセクションの同名は数えない`() {
        // 重複（単一の正の破壊）
        val dup = tempRepo(mapOf("t.toml" to "[versions]\nkotlin = \"2.4.21\"\nkotlin = \"2.4.22\"\n"))
        assertTrue(versionsTomlVersion(File(dup, "t.toml"), "kotlin").isFailure)
        // 同名キーが他セクションにあれば 2 行に見えるが、[versions] の 1 個だけ数える（ブロック境界の契約）
        val sections =
            tempRepo(mapOf("t.toml" to "[versions]\nkotlin = \"2.4.21\"\n\n[env]\nkotlin = \"other\"\n"))
        assertEquals("2.4.21", versionsTomlVersion(File(sections, "t.toml"), "kotlin").getOrThrow())
    }

    @Test
    fun `key= の無スペース形と値の空は境界 - 無スペースは読み空は failure`() {
        val noSpace = tempRepo(mapOf("t.toml" to "[versions]\nkonpetolin=\"0.3.0\"\n"))
        assertEquals("0.3.0", versionsTomlVersion(File(noSpace, "t.toml"), "konpetolin").getOrThrow())

        val blank = tempRepo(mapOf("t.toml" to "[versions]\nkonpetolin = \"\"\n"))
        assertTrue(versionsTomlVersion(File(blank, "t.toml"), "konpetolin").isFailure)
    }
}

class VersionSourceSpecTest {
    @Test
    fun `spec 文字列からバージョン源を解決 - 3 リポの実 spec そのもの`() {
        assertTrue(parseVersionSourceSpec("gradleProperty:version").getOrThrow() is GradlePropertySource)
        val kp = parseVersionSourceSpec("gradleProperty:konpainter.app.version").getOrThrow() as GradlePropertySource
        assertEquals("konpainter.app.version", kp.key)
        val kt =
            parseVersionSourceSpec("pbxprojMarketing:KonpeTools.xcodeproj/project.pbxproj")
                .getOrThrow() as PbxprojSource
        assertEquals("KonpeTools.xcodeproj/project.pbxproj", kt.relativePath)
    }

    @Test
    fun `未知 spec・キー空は黙って既定にしない`() {
        assertTrue(parseVersionSourceSpec("gradleProperty:").isFailure)
        assertTrue(parseVersionSourceSpec("pbxprojMarketing:").isFailure)
        assertTrue(parseVersionSourceSpec("version=1.0.0").isFailure)
    }
}
