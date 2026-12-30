package app.konpetolin.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemverTest {
    @Test
    fun `厳密 semver は読める - 桁数上限なし`() {
        assertEquals(Semver(1, 0, 0), "1.0.0".asSemverOrNull())
        assertEquals(Semver(0, 9, 0), " 0.9.0 ".asSemverOrNull())
        // KP の key 演算が壊れた領域（各パート 2 桁超）は正当な値として通る
        assertEquals(Semver(1, 10, 0), "1.10.0".asSemverOrNull())
        assertEquals(Semver(1, 0, 150), "1.0.150".asSemverOrNull())
    }

    @Test
    fun `非厳密は例外でなく null（ゲートが政策として弾く）`() {
        assertNull("1.0".asSemverOrNull())
        assertNull("01.0.0".asSemverOrNull()) // 先頭ゼロ
        assertNull("1.0.0-beta".asSemverOrNull())
        assertNull("v1.0.0".asSemverOrNull())
        assertNull("".asSemverOrNull())
        assertTrue(!"1.0.0.0".isStrictSemver)
        assertTrue("2.4.21".isStrictSemver)
    }

    @Test
    fun `数値比較 - key 演算の潜在バグ回帰`() {
        // KP 実装（10000*m+100*n+p）だと 1.1.0=10100 < 1.0.150=10150 と誤判定していた
        assertTrue(Semver(1, 1, 0) > Semver(1, 0, 150))
        assertTrue(Semver(1, 10, 0) > Semver(1, 9, 0))
        assertTrue(Semver(2, 0, 0) > Semver(1, 999, 999))
        assertEquals(0, Semver(3, 0, 0).compareTo(Semver(3, 0, 0)))
    }

    @Test
    fun `toString はバージョン源に書く文字列そのもの`() {
        assertEquals("0.9.0", Semver(0, 9, 0).toString())
    }
}
