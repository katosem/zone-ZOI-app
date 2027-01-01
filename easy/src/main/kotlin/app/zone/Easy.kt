package app.zone

/** What is different about Zone Easy's decisions. Everything else is the strong version's logic. */
object Easy {
    private val messengers = setOf("com.facebook.orca", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.viber.voip", "jp.naver.line.android")

    /** Should this app be covered right now? */
    fun shouldBlock(pkg: String, essential: Boolean, r: Rules, f: FadeState, inside: Boolean): Boolean {
        if (!r.locked) return false
        if (FadeApp.of(pkg)?.let { it in f.gone } == true) return true
        if (essential || Catalog.isEmergency(pkg)) return false
        return inside && covers(pkg, r)
    }

    /** Only apps someone chose, which [Rules.onlyHide] holds. Anything new opens until they add it. 1.0 had no such list and covered everything that wasn't allowed. */
    fun covers(pkg: String, r: Rules) = pkg !in r.visible && r.onlyHide?.contains(pkg) != false

    /** What is listed first, so it is easy to find. Nothing is chosen for anyone. [fun_] is Android's own label: a game, social or video app. */
    fun looksDistracting(a: AppInfo, fun_: Boolean): Boolean = when {
        a.pkg in messengers -> false
        Catalog.neverVisible(a.pkg) || a.pkg == Catalog.PLAY -> true
        else -> when (Catalog.place(a)) {
            Place.HIDDEN -> true
            Place.VISIBLE, Place.ESSENTIAL -> false
            else -> fun_ && !Catalog.looksUseful(a)
        }
    }

    /** The strong version never allows social apps. Here people choose for themselves, but it still takes a day. */
    fun request(r: Rules, f: FadeState, c: Change, now: Long): Pair<Rules, FadeState> {
        if (c is Change.HideApp) return RuleLogic.request(r, f, c, now).let { (a, b) -> a.copy(onlyHide = a.onlyHide?.plus(c.pkg)) to b }
        if (c !is Change.ShowApp || !Catalog.neverVisible(c.pkg)) return RuleLogic.request(r, f, c, now)
        val others = r.pending.filter { it.change != c && it.change != Change.HideApp(c.pkg) }
        return if (r.locked) r.copy(pending = others + Pending(c, now + DAY)) to f else r.copy(visible = r.visible + c.pkg) to f
    }
}
