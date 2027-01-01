package app.zone

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class EasyTest {
    private val r = Rules(locked = true, home = Home(0.0, 0.0, "h"), visible = setOf("com.chess"))
    private val f = FadeState()
    private fun block(p: String, inside: Boolean = true, essential: Boolean = false, rules: Rules = r, fade: FadeState = f) = Easy.shouldBlock(p, essential, rules, fade, inside)

    @Test fun blocksAtHomeOnly() { assertTrue(block("com.game")); assertFalse(block("com.game", inside = false)); assertFalse(block("com.chess")) }
    @Test fun nothingIsBlockedBeforeSetupEnds() = assertFalse(block("com.game", rules = r.copy(locked = false)))
    @Test fun essentialAndEmergencyAreNeverBlocked() {
        assertFalse(block("com.android.settings", essential = true)); assertFalse(block("com.google.android.cellbroadcastreceiver")); assertFalse(block("com.samsung.android.emergency"))
    }
    @Test fun fadedAppsAreBlockedEverywhereAndOnlyThose() {
        val g = f.copy(gone = mapOf(FadeApp.X to 0L))
        assertTrue(block("com.twitter.android", inside = false, fade = g)); assertFalse(block("com.game", inside = false, fade = g)); assertFalse(block("com.instagram.android", inside = false, fade = g))
    }
    @Test fun allowingTakesADayEvenForSocialApps() {
        for (p in listOf("com.game", "com.instagram.android")) {
            val (a, _) = Easy.request(r, f, Change.ShowApp(p), 0)
            assertEquals(p, listOf(DAY), a.pending.map { it.due })
            assertFalse(p in RuleLogic.applyDue(a, f, DAY - 1).first.visible); assertTrue(p in RuleLogic.applyDue(a, f, DAY).first.visible)
        }
    }
    @Test fun blockingIsInstantAndDropsAPendingAllow() {
        val (a, _) = Easy.request(r, f, Change.ShowApp("com.instagram.android"), 0)
        val (b, _) = Easy.request(a, f, Change.HideApp("com.instagram.android"), 1)
        assertTrue(b.pending.isEmpty()); assertFalse("com.chess" in Easy.request(r, f, Change.HideApp("com.chess"), 0).first.visible)
    }
    @Test fun askingTwiceRestartsTheWait() {
        val (a, _) = Easy.request(r, f, Change.ShowApp("com.instagram.android"), 0)
        assertEquals(listOf(DAY + HOUR), Easy.request(a, f, Change.ShowApp("com.instagram.android"), HOUR).first.pending.map { it.due })
    }
    @Test fun onlyChosenAppsAreCovered() {
        val c = r.copy(visible = emptySet(), onlyHide = setOf("com.game"))
        assertTrue(block("com.game", rules = c)); assertFalse(block("com.instagram.android", rules = c)); assertFalse(block("com.installed.later", rules = c))
        val added = Easy.request(c, f, Change.HideApp("com.instagram.android"), 0).first
        assertTrue(block("com.instagram.android", rules = added)); assertTrue(block("com.game", rules = added))
        val later = RuleLogic.applyDue(Easy.request(added, f, Change.ShowApp("com.game"), 0).first, f, DAY).first
        assertFalse(block("com.game", rules = later)); assertTrue(block("com.game", rules = Easy.request(later, f, Change.HideApp("com.game"), DAY).first))
    }
    @Test fun commonDistractionsComeFirst() {
        fun s(p: String, label: String = p, fun_: Boolean = false) = Easy.looksDistracting(AppInfo(p, label), fun_)
        for (p in listOf("com.instagram.android", "com.android.chrome", "com.reddit.frontpage", Catalog.PLAY)) assertTrue(p, s(p))
        assertTrue(s("com.some.game", fun_ = true)); assertFalse(s("com.some.tool")); assertFalse(s("com.whatsapp", fun_ = true)); assertFalse(s("com.facebook.orca", fun_ = true))
        assertFalse(s("com.example.mybank", "My Bank", fun_ = true))
        assertTrue(s("com.netflix.mediaclient", "Netflix", fun_ = true)); assertFalse(s("uk.gov.tfl.gotfl", "TfL Go", fun_ = true))
    }
    @Test fun noInternetAndNoUninstallingByItself() {
        val main = File("src/main").walk().filter { it.isFile && it.extension in setOf("kt", "xml") }.map { it.readText() }.toList()
        assertEquals(0, main.sumOf { it.split("packageInstaller.uninstall", "DevicePolicyManager", "HttpURLConnection").size - 1 })
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("""android.permission.INTERNET" tools:node="remove""""))
    }
}
