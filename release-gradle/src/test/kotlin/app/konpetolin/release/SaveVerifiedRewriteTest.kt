package app.konpetolin.release

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * [saveVerifiedRewrite]（`VersionSource.write` 実装契約の関門）の境界テスト。
 *
 * 「版以外 1 バイトも動かさない」検証が**保存前に**効くこと（＝実装事故がリポジトリに
 * 書かれないこと）を直接固定する。ここが通っていないと bump タスクの事故が即コミット対象になる。
 */
class SaveVerifiedRewriteTest {
    private fun fileWith(text: String): File =
        tempRepo(mapOf("target.txt" to text)).let { File(it, "target.txt") }

    @Test
    fun `想定どおりの 1 行差分なら保存される（正常系）`() {
        val file = fileWith("a\nb\nc\n")
        saveVerifiedRewrite(file, "a\nb\nc\n", "a\nB\nc\n", expectedDiffLines = 1)
        assertEquals("a\nB\nc\n", file.readText())
    }

    @Test
    fun `想定より多い行が動いたら保存しない（実装事故をリポジトリに書かない）`() {
        val file = fileWith("a\nb\nc\n")
        assertFailsWith<IllegalStateException> {
            saveVerifiedRewrite(file, "a\nb\nc\n", "x\ny\nc\n", expectedDiffLines = 1)
        }
        assertEquals("a\nb\nc\n", file.readText(), "検証失敗時に書いていたら回帰")
    }

    @Test
    fun `行数が変わる書き換えは保存しない（総行数不変の契約）`() {
        val file = fileWith("a\nb\n")
        assertFailsWith<IllegalStateException> {
            // 差分 1 行に見えるが末尾に行が増えている（行数契約の裏口）
            saveVerifiedRewrite(file, "a\nb\n", "a\nb\nc\n", expectedDiffLines = 1)
        }
        assertEquals("a\nb\n", file.readText())
    }

    @Test
    fun `想定 0 行（no-op）に 1 行でも動いていれば保存しない`() {
        val file = fileWith("a\n")
        assertFailsWith<IllegalStateException> {
            saveVerifiedRewrite(file, "a\n", "b\n", expectedDiffLines = 0)
        }
        assertEquals("a\n", file.readText())
    }

    @Test
    fun `差分ゼロは想定 0 行で保存可（no-op 成功の形）`() {
        val file = fileWith("a\nb\n")
        saveVerifiedRewrite(file, "a\nb\n", "a\nb\n", expectedDiffLines = 0)
        assertEquals("a\nb\n", file.readText())
        assertTrue(file.isFile)
    }
}
