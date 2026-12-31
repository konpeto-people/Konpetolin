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

    @Test
    fun `ルート外を指す fileName は read・write とも failure（親階層へ這い上がらせない）`() {
        val repo = tempRepo(mapOf("gradle.properties" to "version=1.0.0\n"))
        // ルートの 1 階層上に実物を置いて誘う（通ったら単一の正がリポジトリ外の値になる）
        val outside = File(repo.parentFile, "outside-${repo.name}.properties")
        outside.writeText("version=9.9.9\n")
        outside.deleteOnExit()
        val escape = GradlePropertySource("version", "../${outside.name}")

        assertTrue(escape.read(repo).isFailure, "ルート外读取は failure のはず")
        assertTrue(escape.write(repo, Semver(2, 0, 0)).isFailure)
        assertEquals("version=9.9.9\n", outside.readText(), "ルート外に書いていてはならない")
    }

    @Test
    fun `キー名はリテラル照合（正規表現メタ文字を含むキーも素直に読む）`() {
        // 既定キーには無い形だが、キー名に `.` `+` 等は現れうる。
        // Regex.escape が効いていないと `a+b(1)` が `ab1` 行を掴んで化ける
        val repo = tempRepo(mapOf("gradle.properties" to "a+b(1)=1.0.0\nab1=9.9.9\n"))
        assertEquals("1.0.0", GradlePropertySource("a+b(1)").read(repo).getOrThrow())
    }
}
