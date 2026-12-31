package app.konpetolin.release

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * `releaseCheck` 軸 4（[checkBuildInfoDrift]）の境界テスト。
 *
 * チェックイン済み `BuildInfo.kt` と版本源の突合は「黙って緑にしない」が契約。
 * 対象未設定（null＝スキップ）と、設定時に赤くなるケース（ファイル無し・const 無し・
 * ズレ・版本源unreadable）を 1 つずつ固定する。
 */
class BuildInfoDriftTest {
    private val repo = tempRepo(emptyMap())
    private val config =
        mapOf(
            "buildinfoDir" to "shared/src/commonMain/kotlin",
            "buildinfoPackage" to "app.sample",
        )

    private fun writeBuildInfo(
        content: String,
        className: String = "BuildInfo",
    ) {
        val file = File(File(repo, "shared/src/commonMain/kotlin"), "app/sample/$className.kt")
        file.parentFile.mkdirs()
        file.writeText(content)
    }

    @Test
    fun `対象未設定（dir・package が無しと空）は検査しない（null スキップ）`() {
        assertNull(checkBuildInfoDrift(repo, emptyMap(), "1.0.0"))
        assertNull(checkBuildInfoDrift(repo, config - "buildinfoDir", "1.0.0"))
        assertNull(checkBuildInfoDrift(repo, config + ("buildinfoPackage" to "  "), "1.0.0"))
    }

    @Test
    fun `版本源が読めない時は突合不可を返す（黙って緑にしない）`() {
        writeBuildInfo(buildInfoSource("app.sample", "BuildInfo", "1.0.0"))
        assertNotNull(checkBuildInfoDrift(repo, config, null))
    }

    @Test
    fun `一致は null（緑） - buildInfoSource 生成物そのものが正の形`() {
        writeBuildInfo(buildInfoSource("app.sample", "BuildInfo", "1.2.3"))
        assertNull(checkBuildInfoDrift(repo, config, "1.2.3"))
    }

    @Test
    fun `ズレはメッセージ（APP_VERSION と版本源の 1 桁差も逃さない）`() {
        writeBuildInfo(buildInfoSource("app.sample", "BuildInfo", "1.2.3"))
        val message = checkBuildInfoDrift(repo, config, "1.2.4")
        assertNotNull(message)
        assertEquals(true, message.contains("1.2.3") && message.contains("1.2.4"))
    }

    @Test
    fun `ファイル無しと const 無しは別々の指摘（生成物事故の切り分け）`() {
        // ファイル無し
        assertNotNull(checkBuildInfoDrift(tempRepo(emptyMap()), config, "1.0.0"))
        // ファイルはあるが APP_VERSION const が無い（手で壊した生成物）
        val stray = tempRepo(emptyMap())
        val file = File(File(stray, "shared/src/commonMain/kotlin"), "app/sample/BuildInfo.kt")
        file.parentFile.mkdirs()
        file.writeText("package app.sample\n\nobject BuildInfo\n")
        val message = checkBuildInfoDrift(stray, config, "1.0.0")
        assertNotNull(message)
        assertEquals(true, message.contains("APP_VERSION"))
    }

    @Test
    fun `buildinfoClass 指定は対象ファイル名に効く（既定 BuildInfo 以外との取り違え防止）`() {
        val withClass = config + ("buildinfoClass" to "AppVersion")
        writeBuildInfo(buildInfoSource("app.sample", "AppVersion", "2.0.0"), className = "AppVersion")
        assertNull(checkBuildInfoDrift(repo, withClass, "2.0.0"))
        // 既定名で探すと存在しない＝赤（クラス指定が効いていること）
        assertNotNull(checkBuildInfoDrift(repo, config, "2.0.0"))
    }
}
