package app.zone

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SafetyTest {
    private val source = File("src/main").walk().filter { it.isFile && it.extension in setOf("kt", "xml") }.toList()
    private fun count(s: String) = source.sumOf { it.readText().split(s).size - 1 }

    @Test fun onlyOneLineCanUninstallAndItNeedsAFadeApp() {
        assertEquals(1, count(".uninstall("))
        assertTrue(File("src/main/kotlin/app/zone/Enforcer.kt").readText().contains("private fun remove(app: FadeApp)"))
    }
    @Test fun onlyTheFourAppsAreListed() = assertEquals(
        setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.instagram.android", "com.twitter.android", "com.google.android.youtube"),
        FadeApp.entries.flatMap { it.packages }.toSet(),
    )
    @Test fun neverBlocksResetDebuggingOrWipes() {
        for (s in listOf("DISALLOW_FACTORY_RESET", "DISALLOW_DEBUGGING", "wipeData", "wipeDevice", "DISALLOW_OUTGOING_CALLS", "DISALLOW_SAFE_BOOT"))
            assertEquals(s, 0, count(s))
    }
    @Test fun everythingIsRememberedAfterARestart() {
        val s = State(
            Rules(true, Home(1.5, -2.5, "net"), setOf("a"), true, true, setOf("b"), listOf(
                Pending(Change.SetHome(Home(1.0, 2.0, null)), 5), Pending(Change.ShowApp("x"), 6), Pending(Change.HideApp("x"), 6),
                Pending(Change.FadeSwitch(false), 7), Pending(Change.Grey(false), 8), Pending(Change.OnlyHide(setOf("q")), 9),
                Pending(Change.OnlyHide(null), 9), Pending(Change.Ungone(FadeApp.X), 10))),
            FadeState(3, 4, mapOf(FadeApp.TIKTOK to mapOf(1 to 60L, 2 to 5L)), mapOf(FadeApp.X to 99L), setOf(FadeApp.YOUTUBE)),
            ZoneState(true, 12), setOf("h"), true, false, 33.0, 44, 55,
            OpenApps(setOf("com.twitter.android/A"), mapOf("com.twitter.android/B" to 50L)),
        )
        assertEquals(s, Json.read(Json.write(s)))
        assertEquals(State(), Json.read(Json.write(State())))
    }
}
