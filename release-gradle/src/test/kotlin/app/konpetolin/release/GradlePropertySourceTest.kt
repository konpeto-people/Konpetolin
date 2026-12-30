package app.konpetolin.release

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GradlePropertySourceTest {
    private val source = GradlePropertySource("version")

    @Test
    fun `現値を読める - 他のキーとコメントは無関係`() {
        val repo =
            tempRepo(
                mapOf(
                    "gradle.properties" to
                        """
                        kotlin.code.style=official
                        version=1.0.0
                        # version=9.9.9 はコメントなので対象ではない
                        konpetolin=0.2.5
                        """.trimIndent() + "\n",
                ),
            )
        assertEquals("1.0.0", source.read(repo).getOrThrow())
    }

    @Test
    fun `キー不在 - 重複キーは failure（bash の head -n1 が隠していた事故）`() {
        val missing = tempRepo(mapOf("gradle.properties" to "kotlin.code.style=official\n"))
        assertTrue(source.read(missing).isFailure)

        val duplicated = tempRepo(mapOf("gradle.properties" to "version=1.0.0\nversion=2.0.0\n"))
        val failure = source.read(duplicated).exceptionOrNull()
        assertTrue(failure != null && failure.message.orEmpty().contains("2 個"), "重複を指摘するはず: $failure")
    }

    @Test
    fun `書き換えは対象 1 行だけ - 他の行と CRLF を保持`() {
        val original = "kotlin.code.style=official\r\nkonpainter.app.version=3.0.0\r\n"
        val repo = tempRepo(mapOf("gradle.properties" to original))
        val kpSource = GradlePropertySource("konpainter.app.version")

        assertTrue(kpSource.write(repo, Semver(3, 1, 0)).isSuccess)
        val written = File(repo, "gradle.properties").readText()
        assertEquals("kotlin.code.style=official\r\nkonpainter.app.version=3.1.0\r\n", written)
    }

    @Test
    fun `同値書き込みは no-op - 空値は failure`() {
        val repo = tempRepo(mapOf("gradle.properties" to "version=1.0.0\n"))
        assertTrue(source.write(repo, Semver(1, 0, 0)).isSuccess)
        assertEquals("version=1.0.0\n", File(repo, "gradle.properties").readText())

        val empty = tempRepo(mapOf("gradle.properties" to "version=\n"))
        assertTrue(source.read(empty).isFailure)
    }
}
