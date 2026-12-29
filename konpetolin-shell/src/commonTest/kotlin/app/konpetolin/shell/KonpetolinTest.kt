package app.konpetolin.shell

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 骨格の配線証明（P1）: `commonMain` が wasmJs / jvm 両方で組めることと
 * `jvmTest` が緑に出ることの確認。テスト名は ASCII（wasm の test コンパイルでも
 * JS 識別子の制約に引っ掛からないように）。
 */
class KonpetolinTest {
    @Test
    fun artifactIdMatchesMavenCoordinate() {
        assertEquals("konpetolin-shell", Konpetolin.ARTIFACT_ID)
    }
}
