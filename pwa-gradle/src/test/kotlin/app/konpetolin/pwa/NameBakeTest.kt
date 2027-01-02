package app.konpetolin.pwa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * [NameBake] の単体テスト（P20・`doc/plan-p20-app-name-title.md`）。
 *
 * KM/KP の実物（`index.html` の `<title>` 1 箇所・`manifest.webmanifest` の name/short_name）を
 * 模した皿で、1 箇所置換・番人の赤・冪等を固定する。
 */
class NameBakeTest {
    private val html = """
        <!DOCTYPE html>
        <html lang="ja">
        <head>
            <meta charset="utf-8">
            <title>Konpainter</title>
            <link rel="manifest" href="manifest.webmanifest">
        </head>
        <body><div id="root"></div></body>
        </html>
    """.trimIndent()

    private val manifest = """
        {
          "name": "Konpainter",
          "short_name": "Konpainter",
          "description": "どこでも描けるお絵描きアプリ",
          "start_url": "./",
          "display": "standalone"
        }
    """.trimIndent()

    @Test
    fun titleReplacedOnce() {
        val out = NameBake.bakeTitle(html, "テストペイント")
        assert(out.contains("<title>テストペイント</title>"))
        // title 以外のバイトは動かさない
        assert(out.contains("<meta charset=\"utf-8\">"))
        assertEquals(1, Regex("<title>").findAll(out).count())
    }

    @Test
    fun titleMissingOrMultipleIsRed() {
        assertFailsWith<IllegalArgumentException> { NameBake.bakeTitle("<html><body></body></html>", "x") }
        val two = html + "<title>もう 1 個</title>"
        assertFailsWith<IllegalArgumentException> { NameBake.bakeTitle(two, "x") }
    }

    @Test
    fun manifestNameAndShortNameReplaced() {
        val out = NameBake.bakeManifest(manifest, "テストペイント", "テスト")
        assert(out.contains("\"name\": \"テストペイント\""))
        assert(out.contains("\"short_name\": \"テスト\""))
        // 範囲外キー（description 等）は無変更
        assert(out.contains("\"description\": \"どこでも描けるお絵描きアプリ\""))
    }

    @Test
    fun shortNameFollowsNameWhenUnset() {
        val out = NameBake.bakeManifest(manifest, "テストペイント", null)
        assert(out.contains("\"name\": \"テストペイント\""))
        // short-name 未指定なら short_name は name に追随（1 レバーでそろう）
        assert(out.contains("\"short_name\": \"テストペイント\""))
    }

    @Test
    fun manifestShortNameKeyMissing() {
        val noShort = manifest.replace("\"short_name\": \"Konpainter\",", "")
        // 明示指定なのにキーが無いのは赤（黙って指定を捨てない）
        assertFailsWith<IllegalArgumentException> { NameBake.bakeManifest(noShort, "x", "y") }
        // 未指定なら key 欠落でも通る（挿入はしない・YAGNI）
        NameBake.bakeManifest(noShort, "x", null)
    }

    @Test
    fun shortNameKeyIsNotConfusedWithNameKey() {
        // "short_name" を先に持つ並び順でも "name" が 1 箇所として置換される（キー前置詞込み一致）
        val swapped = "{\n  \"short_name\": \"a\",\n  \"name\": \"b\"\n}"
        val out = NameBake.bakeManifest(swapped, "新名", "しおと")
        assertEquals("{\n  \"short_name\": \"しおと\",\n  \"name\": \"新名\"\n}", out)
    }

    @Test
    fun bakeIsIdempotent() {
        val once = NameBake.bakeTitle(html, "なまえ")
        assertEquals(once, NameBake.bakeTitle(once, "なまえ"))
        val m1 = NameBake.bakeManifest(manifest, "なまえ", "な")
        assertEquals(m1, NameBake.bakeManifest(m1, "なまえ", "な"))
    }

    @Test
    fun dollarInNameDoesNotBreakReplacement() {
        // Regex.replace のグループ参照罠の回帰（$0 がそのまま入る）
        val out = NameBake.bakeTitle(html, "\$app")
        assert(out.contains("<title>\$app</title>"))
    }

    @Test
    fun unsafeNameIsRejected() {
        for (bad in listOf("", "  ", " a", "a ", "a\"b", "a<b", "a>b", "a&b", "a\nb")) {
            assertFailsWith<IllegalArgumentException>(message = "通るはずがない: <$bad>") {
                NameBake.requireSafeName(bad, "konpetolin.pwa.name")
            }
        }
        assertEquals("Konpetomoide", NameBake.requireSafeName("Konpetomoide", "konpetolin.pwa.name"))
    }
}
