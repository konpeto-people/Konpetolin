package app.konpetolin.release

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `buildInfoSource`（チェックイン生成物の実体）の形に対する回帰テスト */
class BuildInfoSourceTest {
    @Test
    fun `生成ソースは EOF が改行 1 個で終わる（末尾空行 0・KP セッション指摘の回帰）`() {
        val src = buildInfoSource("app.konpetolin.shell", "BuildInfo", "1.2.3")
        assertTrue(src.endsWith("}\n"), "EOF が `}`+改行 1 個で終わらない: ${src.takeLast(8).replace("\n", "\\n")}")
        assertFalse(src.endsWith("\n\n"))
    }

    @Test
    fun `package と APP_VERSION と GENERATED ヘッダが決定的に入っている`() {
        val src = buildInfoSource("com.konpainter.webdom", "BuildInfo", "3.0.1")
        assertTrue(src.lines().first().startsWith("// konpetolin `generateBuildInfo` の生成物"))
        assertTrue(src.contains("package com.konpainter.webdom"))
        assertTrue(src.contains("public const val APP_VERSION: String = \"3.0.1\""))
    }
}
