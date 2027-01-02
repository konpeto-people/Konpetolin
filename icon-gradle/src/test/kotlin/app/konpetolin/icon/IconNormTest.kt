package app.konpetolin.icon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * [IconNorm] の単体テスト（「よしな」規則の固定）。
 *
 * センター クリップの正方形化と下限拒否、`konpetolin.icon.files` の書式解析を検証する。
 * 描画（ImageIO/Graphics2D）は JVM 実体に依存するためここでは叩かない。
 */
class IconNormTest {
    @Test
    fun `正方形はそのまま一辺になる`() {
        assertEquals(512, IconNorm.squareSide(512, 512))
    }

    @Test
    fun `横長は高さが一辺になり左右を中央で捨てる`() {
        val side = IconNorm.squareSide(1000, 400)
        assertEquals(400, side)
        assertEquals(300, IconNorm.cropX(1000, side))
        assertEquals(0, IconNorm.cropY(400, side))
    }

    @Test
    fun `縦長は幅が一辺になり上下を中央で捨てる`() {
        val side = IconNorm.squareSide(400, 1000)
        assertEquals(400, side)
        assertEquals(0, IconNorm.cropX(400, side))
        assertEquals(300, IconNorm.cropY(1000, side))
    }

    @Test
    fun `若干縦横比が違う程度なら切り出しはわずかで済む`() {
        // 実写写真の典型 4:3 より甘い 1080x1000。1 辺 1000・左右 40px ずつの切り出し
        val side = IconNorm.squareSide(1080, 1000)
        assertEquals(1000, side)
        assertEquals(40, IconNorm.cropX(1080, side))
    }

    @Test
    fun `奇数寸法の余りは切り捨てて中央に寄せる`() {
        val side = IconNorm.squareSide(401, 400)
        assertEquals(400, side)
        assertEquals(0, IconNorm.cropX(401, side))
    }

    @Test
    fun `下限ちょうどの短い辺は通る`() {
        assertEquals(IconNorm.MIN_SIDE, IconNorm.squareSide(180, 1000))
    }

    @Test
    fun `下限未満は小さすぎで弾く`() {
        val e = assertFailsWith<IllegalArgumentException> { IconNorm.squareSide(64, 90) }
        checkNotNull(e.message).let {
            assertEquals(true, it.contains("小さすぎ"))
            assertEquals(true, it.contains("64px"))
        }
    }

    @Test
    fun `parseList は trim と空要素除去まで（重複除去は上位の裁量）`() {
        assertEquals(listOf("a", "b"), IconNorm.parseList(" a , ,b "))
        assertEquals(listOf("a", "a"), IconNorm.parseList("a,a")) // この層は重複を保つ
        assertEquals(emptyList(), IconNorm.parseList(null))
        assertEquals(emptyList(), IconNorm.parseList(" , , "))
    }

    @Test
    fun `dist 複数指定はカンマ区切りを trim して順に読む`() {
        assertEquals(
            listOf("app/dist", "build/devDist"),
            IconNorm.parseDists("app/dist, build/devDist"),
        )
    }

    @Test
    fun `dist 指定の空要素と重複は落ちる（同じ dist へ二重焼きしない）`() {
        assertEquals(listOf("app/dist"), IconNorm.parseDists("app/dist,,app/dist, "))
    }

    @Test
    fun `dist 指定の無いは空一覧（プラグイン側でビルド失敗に裁く）`() {
        assertEquals(emptyList(), IconNorm.parseDists(null))
        assertEquals(emptyList(), IconNorm.parseDists("   "))
    }

    @Test
    fun `files 指定の無いは既定の 3 枚`() {
        assertEquals(
            listOf(
                IconFile("apple-touch-icon.png", 180),
                IconFile("icon-192.png", 192),
                IconFile("icon-512.png", 512),
            ),
            IconNorm.parseFiles(null),
        )
        assertEquals(IconNorm.DEFAULT_FILES, IconNorm.parseFiles("   "))
    }

    @Test
    fun `files 指定は名前とpxのペアを順に読む`() {
        assertEquals(
            listOf(IconFile("icon-192.png", 192), IconFile("icon-512.png", 512)),
            IconNorm.parseFiles("icon-192.png:192, icon-512.png:512"),
        )
    }

    @Test
    fun `files 指定の書式違反と下限未満pxは弾く`() {
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles("icon-192.png") }
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles("icon-192.png:abc") }
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles(":192") }
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles("icon-96.png:96") }
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles("icon-2048.png:2048") }
    }

    @Test
    fun `下限境界は 179 で弾いて 180 は通す（1px 差の契約）`() {
        // 「ちょうど 180 は通る」だけでは境界の 1 ずれ（`>` vs `>=`）を固定できない
        assertFailsWith<IllegalArgumentException> { IconNorm.squareSide(179, 1000) }
        assertEquals(180, IconNorm.squareSide(180, 1000))
    }

    @Test
    fun `files の px は 180 と 1024 の両端が通り 1025 は弾く（閉区間）`() {
        assertEquals(listOf(IconFile("a.png", 180)), IconNorm.parseFiles("a.png:180"))
        assertEquals(listOf(IconFile("a.png", 1024)), IconNorm.parseFiles("a.png:1024"))
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles("a.png:1025") }
    }

    @Test
    fun `末尾カンマの空項目は書式違反（黙って 1 枚減らさない）`() {
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles("a.png:192,") }
        assertFailsWith<IllegalArgumentException> { IconNorm.parseFiles(",a.png:192") }
    }
}
