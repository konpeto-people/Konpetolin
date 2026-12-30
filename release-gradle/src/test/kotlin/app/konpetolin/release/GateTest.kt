package app.konpetolin.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GateTest {
    @Test
    fun `対象なしは失敗でなく NoTarget`() {
        assertEquals(GateOutcome.NoTarget, resolveGate(null, "1.0.0"))
        assertEquals(GateOutcome.NoTarget, resolveGate("", "1.0.0"))
        assertEquals(GateOutcome.NoTarget, resolveGate("   ", "1.0.0"))
    }

    @Test
    fun `現値維持は Unchanged（bump しない・ドラフトだけ）`() {
        assertEquals(GateOutcome.Unchanged, resolveGate("1.0.0", "1.0.0"))
        assertEquals(GateOutcome.Unchanged, resolveGate(" 1.0.0 ", "1.0.0"))
    }

    @Test
    fun `上がりは Bump - 解決版を持つ`() {
        assertEquals(GateOutcome.Bump(Semver(1, 1, 0)), resolveGate("1.1.0", "1.0.0"))
        assertEquals(GateOutcome.Bump(Semver(1, 10, 0)), resolveGate("1.10.0", "1.9.0"))
    }

    @Test
    fun `ダウングレードは黙らず Rejected`() {
        val outcome = resolveGate("1.0.10", "1.1.0")
        assertTrue(outcome is GateOutcome.Rejected, "1.1.0 → 1.0.10 は失敗のはず: $outcome")
    }

    @Test
    fun `非厳密 semver は現値・解決値とも Rejected（採番解析が壊れるため）`() {
        assertTrue(resolveGate("1.1.0", "1.0") is GateOutcome.Rejected)
        assertTrue(resolveGate("v1.1.0", "1.0.0") is GateOutcome.Rejected)
    }
}
