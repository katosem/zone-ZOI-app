package app.zone

import org.junit.Assert.*
import org.junit.Test

class ZoneLogicTest {
    private val out = ZoneState(false)
    private val home = ZoneState(true)
    private fun r(wifi: Boolean?, m: Double?, acc: Double = 0.0) = Reading(wifi, m, acc)

    @Test fun arriveByWifiOnly() = assertTrue(ZoneLogic.step(out, r(true, null), 0).inside)
    @Test fun arriveByLocationOnly() = assertTrue(ZoneLogic.step(out, r(false, 100.0), 0).inside)
    @Test fun arriveByBoth() = assertTrue(ZoneLogic.step(out, r(true, 5.0), 0).inside)
    @Test fun between100And200StaysOut() = assertFalse(ZoneLogic.step(out, r(false, 150.0), 0).inside)
    @Test fun unknownKeepsState() {
        assertFalse(ZoneLogic.step(out, r(null, null), 0).inside)
        assertTrue(ZoneLogic.step(home, r(null, null), 0).inside)
    }
    @Test fun wifiOffAtHomeStaysOn() = assertTrue(run(home, r(false, 10.0)).inside)
    @Test fun locationOffAtHomeStaysOn() = assertTrue(run(home, r(false, null)).inside)
    @Test fun wifiHoldsZoneEvenFarAway() = assertTrue(run(home, r(true, 5000.0)).inside)
    @Test fun at200StaysOn() = assertTrue(run(home, r(false, 200.0)).inside)
    @Test fun vagueLocationIsNotProofOfLeaving() = assertTrue(run(home, r(false, 900.0, 800.0)).inside)
    @Test fun leavingTakesTwoMinutes() {
        var s = ZoneLogic.step(home, r(false, 201.0), 0)
        s = ZoneLogic.step(s, r(false, 300.0), 2 * MINUTE - 1)
        assertTrue(s.inside)
        assertFalse(ZoneLogic.step(s, r(false, 300.0), 2 * MINUTE).inside)
    }
    @Test fun comingBackRestartsTheWait() {
        var s = ZoneLogic.step(home, r(false, 300.0), 0)
        s = ZoneLogic.step(s, r(true, 300.0), MINUTE)
        s = ZoneLogic.step(s, r(false, 300.0), 2 * MINUTE)
        assertTrue(ZoneLogic.step(s, r(false, 300.0), 3 * MINUTE).inside)
    }
    @Test fun looksAgainOnlyWhenPossiblyLeaving() {
        assertTrue(ZoneLogic.lookAgain(home, r(false, null))); assertTrue(ZoneLogic.lookAgain(home, r(false, 150.0)))
        assertFalse(ZoneLogic.lookAgain(home, r(false, 20.0))); assertFalse(ZoneLogic.lookAgain(home, r(true, null)))
        assertFalse(ZoneLogic.lookAgain(out, r(false, null)))
    }
    @Test fun keepsLookingOnlyWhenPossiblyArriving() {
        for (m in listOf(null, 101.0, 300.0)) assertTrue("$m", ZoneLogic.mayBeArriving(out, r(false, m)))
        assertTrue(ZoneLogic.mayBeArriving(out, r(false, 900.0, 800.0)))
        assertFalse(ZoneLogic.mayBeArriving(out, r(false, 301.0))); assertFalse(ZoneLogic.mayBeArriving(home, r(false, 150.0)))
    }
    private fun run(start: ZoneState, r: Reading): ZoneState {
        var s = start
        for (m in 0..60) s = ZoneLogic.step(s, r, m * MINUTE)
        return s
    }
}

class FadeLogicTest {
    private val began = FadeState(start = 0)
    private fun use(s: FadeState, a: FadeApp, week: Int, min: Int) =
        FadeLogic.addUsage(s, a, min * MINUTE, (week - 1) * WEEK + HOUR)
    /** Checks every hour through the end of [week], as the phone would. */
    private fun through(s: FadeState, week: Int): FadeState {
        var x = s; var t = 0L
        while (t < week * WEEK) { x = FadeLogic.check(x, t); t += HOUR }
        return x
    }

    @Test fun nothingGoesInWeeksOneAndTwo() = assertTrue(through(began, 2).gone.isEmpty())
    @Test fun oneAWeekLeastUsedFirst() {
        var s = began
        for (w in 1..3) {
            s = use(s, FadeApp.X, w, 1); s = use(s, FadeApp.TIKTOK, w, 5)
            s = use(s, FadeApp.INSTAGRAM, w, 10); s = use(s, FadeApp.YOUTUBE, w, 200)
        }
        s = through(s, 3); assertEquals(setOf(FadeApp.X), s.gone.keys)
        s = through(s, 4); assertEquals(setOf(FadeApp.X, FadeApp.TIKTOK), s.gone.keys)
    }
    @Test fun oneQuietWeekIsNotEnough() {
        var s = began
        for (a in FadeApp.entries) s = use(s, a, 1, 60)
        assertTrue(through(s, 3).gone.isEmpty())
    }
    @Test fun exactlyFifteenMinutesIsNotUnder() {
        var s = began
        for (a in FadeApp.entries) for (w in 1..2) s = use(s, a, w, 15)
        assertTrue(through(s, 3).gone.isEmpty())
    }
    @Test fun minutesAreKeptPerDayAndAddUpOverTheWeek() {
        var s = began
        for (d in 0..13) s = FadeLogic.addUsage(s, FadeApp.X, 3 * MINUTE, d * DAY + HOUR)
        assertEquals(14, s.usage[FadeApp.X]!!.size)
        assertFalse(FadeApp.X in through(s, 3).gone)
    }
    @Test fun heavyUseStillEndsAtWeekEight() {
        var s = began
        for (a in FadeApp.entries) for (w in 1..8) s = use(s, a, w, 300)
        s = through(s, 7); assertTrue(s.gone.isEmpty())
        s = through(s, 8); assertEquals(FadeApp.entries.toSet(), s.gone.keys)
        assertEquals(setOf(7 * WEEK), s.gone.values.toSet())
    }
    @Test fun phoneOffForWeeksRemovesOnlyOne() = assertEquals(1, FadeLogic.check(began, 5 * WEEK).gone.size)
    @Test fun releasedAppIsLeftAlone() =
        assertFalse(FadeApp.X in through(began.copy(released = setOf(FadeApp.X)), 9).gone)
    @Test fun switchedOffDoesNothing() = assertTrue(through(FadeState(), 9).gone.isEmpty())
}

class RulesTest {
    private val f = FadeState()
    private val r = Rules(locked = true, home = Home(0.0, 0.0, "home"), visible = setOf("a"), fadeOn = true, grey = true)
    private fun waits(c: Change) = RuleLogic.delay(r, c)

    @Test fun looseningWaitsADay() {
        for (c in listOf(Change.SetHome(Home(1.0, 1.0, null)), Change.ShowApp("b"), Change.FadeSwitch(false),
            Change.Grey(false), Change.OnlyHide(setOf("b")))) assertEquals(c.toString(), DAY, waits(c))
    }
    @Test fun tighteningIsInstant() {
        for (c in listOf(Change.HideApp("a"), Change.FadeSwitch(true), Change.Grey(true), Change.OnlyHide(null)))
            assertEquals(c.toString(), 0L, waits(c))
    }
    @Test fun goneListTakesSevenDays() {
        val g = f.copy(gone = mapOf(FadeApp.X to 0L))
        val (p, _) = RuleLogic.request(r, g, Change.Ungone(FadeApp.X), 0)
        assertTrue(FadeApp.X in RuleLogic.applyDue(p, g, 7 * DAY - 1).second.gone)
        val after = RuleLogic.applyDue(p, g, 7 * DAY).second
        assertFalse(FadeApp.X in after.gone); assertTrue(FadeApp.X in after.released)
    }
    @Test fun canBeCancelled() {
        val (p, _) = RuleLogic.request(r, f, Change.ShowApp("b"), 0)
        assertFalse("b" in RuleLogic.applyDue(RuleLogic.cancel(p, p.pending[0]), f, 2 * DAY).first.visible)
    }
    @Test fun appliesOnlyWhenDue() {
        val (p, _) = RuleLogic.request(r, f, Change.ShowApp("b"), 0)
        assertFalse("b" in RuleLogic.applyDue(p, f, DAY - 1).first.visible)
        assertTrue("b" in RuleLogic.applyDue(p, f, DAY).first.visible)
    }
    @Test fun askingAgainRestartsTheWait() {
        val (a, _) = RuleLogic.request(r, f, Change.ShowApp("b"), 0)
        val (b, _) = RuleLogic.request(a, f, Change.ShowApp("b"), HOUR)
        assertEquals(listOf(DAY + HOUR), b.pending.map { it.due })
    }
    @Test fun hidingCancelsAPendingShow() {
        val (a, _) = RuleLogic.request(r, f, Change.ShowApp("b"), 0)
        assertTrue(RuleLogic.request(a, f, Change.HideApp("b"), 1).first.pending.isEmpty())
    }
    @Test fun socialAndCreatorAppsCanNeverBeShown() {
        for (p in listOf("com.ss.android.tt.creator", "com.instagram.basel", "com.facebook.pages.app", "com.instagram.android"))
            assertTrue(p, RuleLogic.request(r, f, Change.ShowApp(p), 0).first.pending.isEmpty())
    }
    @Test fun switchingFadeOffAndOnDoesNotRestartIt() {
        val g = f.copy(start = 5L)
        val (off, h) = RuleLogic.applyDue(r.copy(pending = listOf(Pending(Change.FadeSwitch(false), 10))), g, 10)
        assertFalse(off.fadeOn)
        assertEquals(5L, RuleLogic.request(off, h, Change.FadeSwitch(true), 99).second.start)
    }
}

class CatalogTest {
    private val r = Rules(locked = true, visible = setOf("com.chess", "com.instagram.android"))
    private fun hide(p: String, inside: Boolean, f: FadeState = FadeState(), browser: Boolean = false,
                     essential: Boolean = false, rules: Rules = r) =
        Catalog.shouldHide(AppInfo(p, p, essential = essential), rules, f, inside, browser)

    @Test fun unknownIsHiddenAndListed() = assertEquals(Place.CHECK, Catalog.place(AppInfo("com.who.knows", "Mystery")))
    @Test fun newsIsOffered() = assertEquals(Place.NEWS_PICK, Catalog.place(AppInfo("bbc.mobile.news.uk", "BBC News")))
    @Test fun bankGuessIsStillChecked() = assertEquals(Place.CHECK, Catalog.place(AppInfo("com.example.mybank", "My Bank")))
    @Test fun insideHidesEverythingNotListed() {
        assertTrue(hide("com.who.knows", true)); assertFalse(hide("com.chess", true)); assertFalse(hide("com.who.knows", false))
    }
    @Test fun socialHiddenEvenIfListed() = assertTrue(hide("com.instagram.android", true))
    @Test fun essentialNeverHidden() = assertFalse(hide("com.android.settings", true, essential = true))
    @Test fun emergencyAlertsNeverHidden() {
        for (p in listOf("com.google.android.cellbroadcastreceiver", "com.samsung.android.emergency", "com.sec.android.emergencymode.service"))
            assertFalse(p, hide(p, true))
    }
    @Test fun goneStaysHiddenOutside() = assertTrue(hide("com.twitter.android", false, FadeState(gone = mapOf(FadeApp.X to 0L))))
    @Test fun otherBrowsersGoAfterFirstRemoval() {
        val g = FadeState(gone = mapOf(FadeApp.X to 0L))
        assertTrue(hide("org.mozilla.firefox", false, g, browser = true))
        assertFalse(hide(Catalog.CHROME, false, g, browser = true))
        assertFalse(hide("org.mozilla.firefox", false, browser = true))
    }
    @Test fun playStoreIsSuspendedNotHidden() {
        assertFalse(hide(Catalog.PLAY, true)); assertEquals(Place.SUSPENDED, Catalog.place(AppInfo(Catalog.PLAY, "Google Play Store", system = true)))
        assertTrue(Catalog.shouldSuspendPlay(r, true)); assertFalse(Catalog.shouldSuspendPlay(r, false))
        assertFalse(Catalog.shouldSuspendPlay(r.copy(onlyHide = setOf("x")), true))
        assertFalse(Catalog.shouldSuspendPlay(r.copy(visible = setOf(Catalog.PLAY)), true))
    }
    @Test fun firstDayHidesOnlyTikTok() {
        val d = r.copy(onlyHide = FadeApp.TIKTOK.packages.toSet())
        assertTrue(hide("com.zhiliaoapp.musically", true, rules = d)); assertFalse(hide("com.twitter.android", true, rules = d))
    }
    @Test fun threeCrashesInTenMinutesFails() {
        var t = emptyList<Long>()
        t = CrashLogic.add(t, 0); t = CrashLogic.add(t, MINUTE); assertFalse(CrashLogic.failed(t))
        assertTrue(CrashLogic.failed(CrashLogic.add(t, 2 * MINUTE)))
        assertFalse(CrashLogic.failed(CrashLogic.add(t, 30 * MINUTE)))
    }
}
