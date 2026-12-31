package app.konpetolin.release

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PbxprojSourceTest {
    private val source = PbxprojSource("KonpeTools.xcodeproj/project.pbxproj")

    // 実物（project.pbxproj）の buildSettings 該当部を抜いた fixture・TAB インデントのまま
    private fun pbxproj(
        first: String,
        second: String,
    ): String =
        """
        |		AB12CD34 /* Debug */ = {
        |			isa = XCBuildConfiguration;
        |			buildSettings = {
        |				CURRENT_PROJECT_VERSION = 1;
        |				MARKETING_VERSION = $first;
        |				PRODUCT_NAME = KonpeTools;
        |			};
        |			name = Debug;
        |		};
        |		EF56GH78 /* Release */ = {
        |			isa = XCBuildConfiguration;
        |			buildSettings = {
        |				MARKETING_VERSION = $second;
        |			};
        |			name = Release;
        |		};
        |
        """.trimMargin()

    @Test
    fun `全 occurrences 一致で現値`() {
        val repo = tempRepo(mapOf("KonpeTools.xcodeproj/project.pbxproj" to pbxproj("0.9.0", "0.9.0")))
        assertEquals("0.9.0", source.read(repo).getOrThrow())
    }

    @Test
    fun `値の混在は failure（head -n1 で黙って先頭採用しない）`() {
        val repo = tempRepo(mapOf("KonpeTools.xcodeproj/project.pbxproj" to pbxproj("0.9.0", "0.8.2")))
        val failure = source.read(repo).exceptionOrNull()
        assertTrue(
            failure != null && failure.message.orEmpty().contains("混在"),
            "混在を指摘するはず: $failure",
        )
    }

    @Test
    fun `bump は MARKETING_VERSION の 2 行だけ - 他行と CURRENT_PROJECT_VERSION は不変`() {
        val original = pbxproj("0.9.0", "0.9.0")
        val repo = tempRepo(mapOf("KonpeTools.xcodeproj/project.pbxproj" to original))

        assertTrue(source.write(repo, Semver(0, 10, 0)).isSuccess)
        val written = File(repo, "KonpeTools.xcodeproj/project.pbxproj").readText()

        assertEquals(original.lines().size, written.lines().size)
        val changed = original.lines().zip(written.lines()).filter { (a, b) -> a != b }
        assertEquals(2, changed.size, "差分は MARKETING_VERSION の 2 行だけのはず: $changed")
        assertTrue(changed.all { (a, b) -> a.contains("MARKETING_VERSION") && b.contains("0.10.0") })
        assertTrue(written.contains("CURRENT_PROJECT_VERSION = 1;"))
        assertTrue(written.contains("\t\t\t\tMARKETING_VERSION = 0.10.0;"), "TAB インデント保持のはず")
    }

    @Test
    fun `該当行なし pbxproj は read・write とも failure`() {
        val repo = tempRepo(mapOf("KonpeTools.xcodeproj/project.pbxproj" to "isa = XCBuildConfiguration;\n"))
        assertTrue(source.read(repo).isFailure)
        assertTrue(source.write(repo, Semver(1, 0, 0)).isFailure)
    }

    @Test
    fun `CRLF の pbxproj でも値だけ書き換わる（改行コードを正規化しない）`() {
        // Xcode 実物は CRLF 混在がありうる。行アンカー置換が改行を触らないこと（版以外 1 バイトも動かさない契約）
        val original =
            "\t\t\tbuildSettings = {\r\n\t\t\t\tMARKETING_VERSION = 0.9.0;\r\n\t\t\t};\r\n"
        val repo = tempRepo(mapOf("KonpeTools.xcodeproj/project.pbxproj" to original))

        assertTrue(source.write(repo, Semver(1, 0, 0)).isSuccess)
        val written = File(repo, "KonpeTools.xcodeproj/project.pbxproj").readText()
        assertEquals("\t\t\tbuildSettings = {\r\n\t\t\t\tMARKETING_VERSION = 1.0.0;\r\n\t\t\t};\r\n", written)
    }
}
