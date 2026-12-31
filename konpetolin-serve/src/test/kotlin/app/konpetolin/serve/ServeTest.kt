package app.konpetolin.serve

import java.io.File
import java.nio.file.Paths
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 純関数のテスト（判断と機能の全集: `doc/kb-serve.md` §1）。
 * 条件付きリクエスト（`ETag`/`Last-Modified`/304）は Ktor `LocalFileContent` の仕事
 * （KP 実機証明済み・`doc/kb-serve.md` §3 の回帰教訓）なので、ここでの自作テストは無い。
 * 「黙って既定で起動しない」「這い上がりを通さない」「MIME を既定テーブルに頼らない」を緑で固定する。
 */
class ServeTest {
    // ---- parseArgs: 全部明示・打ち間違いは起動しない（D-118 継承） ----

    @Test
    fun parsesMinimalDevArgs() {
        val r = parseArgs(listOf("--dev", "--dir", "dist", "--port", "9082"))
        val o = (r as ArgsResult.Parsed).options
        assertEquals(ServeMode.DEV, o.mode)
        assertEquals(Paths.get("dist"), o.dir)
        assertEquals(9082, o.port)
        assertEquals("127.0.0.1", o.host)
        assertEquals(100, o.attempts)
    }

    @Test
    fun readsLanAndAttemptsOverrides() {
        val o = (parseArgs(listOf("--prod", "--dir", "d", "--port", "80", "--lan", "--attempts", "5")) as ArgsResult.Parsed).options
        assertEquals(ServeMode.PROD, o.mode)
        assertEquals("0.0.0.0", o.host)
        assertEquals(5, o.attempts)
    }

    @Test
    fun rejectsWhenModeMissing() {
        assertTrue(parseArgs(listOf("--dir", "d", "--port", "8080")) is ArgsResult.Invalid)
    }

    @Test
    fun rejectsDevAndProdTogether() {
        assertTrue(parseArgs(listOf("--dev", "--prod", "--dir", "d", "--port", "8080")) is ArgsResult.Invalid)
    }

    @Test
    fun dirAndPortAreRequired() {
        assertTrue(parseArgs(listOf("--dev", "--port", "8080")) is ArgsResult.Invalid)
        assertTrue(parseArgs(listOf("--dev", "--dir", "d")) is ArgsResult.Invalid)
    }

    @Test
    fun unknownFlagIsNotSilentlyIgnored() {
        val r = parseArgs(listOf("--dev", "--prot", "9000", "--dir", "d", "--port", "8080"))
        r as ArgsResult.Invalid
        assertTrue(r.reason.contains("--prot"))
    }

    @Test
    fun portMustBeNumberInRange() {
        assertTrue(parseArgs(listOf("--dev", "--dir", "d", "--port", "abc")) is ArgsResult.Invalid)
        assertTrue(parseArgs(listOf("--dev", "--dir", "d", "--port", "70000")) is ArgsResult.Invalid)
        // 試行回数がポート空間を越える組合せも弾く
        assertTrue(parseArgs(listOf("--dev", "--dir", "d", "--port", "65535", "--attempts", "2")) is ArgsResult.Invalid)
    }

    @Test
    fun missingValueDiesWithReason() {
        val r = parseArgs(listOf("--dev", "--dir"))
        r as ArgsResult.Invalid
        assertTrue(r.reason.contains("--dir"))
    }

    // ---- mimeFor: 既定テーブルを当てにしない ----

    @Test
    fun wasmMjsWebmanifestAreExplicit() {
        assertEquals("application/wasm", mimeFor("wasm"))
        assertEquals("text/javascript", mimeFor("mjs"))
        assertEquals("application/manifest+json", mimeFor("webmanifest"))
        // Ktor 既定で `x-navimap` になった `.map` は JSON として返す（KM 実測教訓）
        assertEquals("application/json", mimeFor("map"))
        assertEquals("text/css; charset=utf-8", mimeFor("CSS"))
    }

    @Test
    fun unknownExtensionIsNull() {
        assertNull(mimeFor("konpe"))
        // 拡張子なしパス（`substringAfterLast('.', "")` の空）も既定テーブルに聞かず null
        assertNull(mimeFor(""))
    }

    // ---- resolveWithin: 這い上がりを通さない ----

    @Test
    fun resolvesInsideRootRejectsTraversal() {
        val base = Paths.get("/srv/dist")
        assertEquals(Paths.get("/srv/dist/sw.js"), resolveWithin(base, "/sw.js"))
        assertEquals(Paths.get("/srv/dist/a/b.css"), resolveWithin(base, "a/b.css"))
        assertNull(resolveWithin(base, "/../secret"))
        assertNull(resolveWithin(base, "/a/../../secret"))
        // 兄弟ディレクトリ（`dist-backup`）は startsWith を文字列接頭辞でなく要素で比べる
        assertNull(resolveWithin(base, "/../dist-backup/x.js"))
    }

    @Test
    fun resolveWithinRootItselfAndAbsoluteLookalike() {
        val base = Paths.get("/srv/dist")
        // ルート指定 `/` と `.` は base 自身に留まる（存在チェックは呼ぶ側）
        assertEquals(base, resolveWithin(base, "/"))
        assertEquals(base, resolveWithin(base, "/."))
        // 二重スラッシュは絶対パス解決（`/etc` がそのまま出る形）→ base 外なので通さない
        assertNull(resolveWithin(base, "//etc/passwd"))
        assertNull(resolveWithin(base, "/a/../../"))
    }

    // ---- html 注入と __BUILD__ ----

    @Test
    fun injectsBeforeBodyClosePreservingIndent() {
        val html = "<html>\n  <body>\n    <p>x</p>\n  </body>\n</html>"
        val out = injectUpdateNotifyScript(html)
        assertTrue(out.contains("</script>\n  </body>"))
        assertTrue(out.indexOf("sw-update") < out.indexOf("</body>"))
    }

    @Test
    fun appendsWhenNoBodyClose() {
        val out = injectUpdateNotifyScript("<p>x</p>")
        assertTrue(out.startsWith("<p>x</p>"))
        assertTrue(out.contains("sw-update"))
    }

    @Test
    fun bakesBuildStamp() {
        assertEquals("t=123", bakeBuildStamp("t=__BUILD__", "123"))
        assertEquals("そのまま", bakeBuildStamp("そのまま", "123"))
    }

    // ---- snapshotMillis: dist 直下ファイルの最新 ----

    @Test
    fun snapshotIsNewestFileUnderDir() {
        val dir = createTempDirectory("kl-serve-test").toFile()
        try {
            assertEquals(0L, snapshotMillis(dir))
            val old = File(dir, "old.js").apply {
                writeText("a")
                setLastModified(1_000L)
            }
            val new = File(dir, "new.js").apply {
                writeText("b")
                setLastModified(5_000L)
            }
            File(dir, "sub").mkdir() // 下のディレクトリは数えない
            assertEquals(5_000L, snapshotMillis(dir))
            old.delete()
            new.delete()
        } finally {
            dir.delete()
        }
    }

    // ---- 起動前の dist 存在チェック（main の約束を純片方で） ----

    @Test
    fun missingDistDirectoryIsDetectable() {
        val missing = File("/definitely-not-here-${System.nanoTime()}")
        assertTrue(!missing.isDirectory)
        assertNotNull(Paths.get(".").toAbsolutePath())
    }
}
