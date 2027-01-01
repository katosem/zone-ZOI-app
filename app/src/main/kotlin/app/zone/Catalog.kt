package app.zone

data class AppInfo(
    val pkg: String, val label: String, val system: Boolean = false,
    val news: Boolean = false, val essential: Boolean = false,
)

enum class Place { ESSENTIAL, VISIBLE, HIDDEN, SUSPENDED, NEWS_PICK, CHECK }

/** Sorts apps for the setup list. Anything not recognised is hidden and marked CHECK. */
object Catalog {
    private val visible = setOf(
        // Voice recorder, chess, WhatsApp, Claude
        "com.sec.android.app.voicenote", "com.google.android.apps.recorder", "com.chess",
        "org.lichess.mobileapp", "org.lichess.mobileV2", "com.whatsapp", "com.anthropic.claude",
        // Trading 212, Bloomberg
        "com.avuscapital.trading212", "com.bloomberg.android.plus",
        // Phone, Contacts, Messages, Clock, Camera, Calendar, Maps
        "com.samsung.android.dialer", "com.google.android.dialer", "com.samsung.android.app.contacts",
        "com.google.android.contacts", "com.samsung.android.messaging", "com.google.android.apps.messaging",
        "com.sec.android.app.clockpackage", "com.google.android.deskclock", "com.sec.android.app.camera",
        "com.android.camera2", "com.samsung.android.calendar", "com.google.android.calendar",
        "com.google.android.apps.maps",
        // Wallets, authenticators, health, travel
        "com.samsung.android.spay", "com.google.android.apps.walletnfcrel",
        "com.google.android.apps.authenticator2", "com.azure.authenticator", "com.authy.authy",
        "com.sec.android.app.shealth", "com.google.android.apps.fitness", "com.google.android.apps.healthdata",
        "com.nhs.online.nhsonline", "com.ubercab", "com.citymapper.app.release", "com.thetrainline",
        "com.booking", "com.airbnb.android",
    )

    /** Social and creator apps. These can never be made visible at home. */
    private val social = setOf(
        "com.ss.android.tt.creator", "com.instagram.basel", "com.facebook.pages.app",
        "com.zhiliaoapp.musically.go", "com.instagram.lite", "com.instagram.barcelona",
        "com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.snapchat.android",
        "com.reddit.frontpage", "com.pinterest", "com.linkedin.android", "com.discord", "com.tumblr",
        "com.lemon.lvoverseas", "com.google.android.apps.youtube.creator", "com.google.android.apps.youtube.music",
        "tv.twitch.android.app", "com.bsky.app", "xyz.blueskyweb.app", "org.joinmastodon.android",
    )

    private val hidden = setOf(
        "com.sec.android.app.samsungapps", "com.moodle.moodlemobile",
        "com.leetcode", "com.android.chrome", "com.sec.android.app.sbrowser", "org.mozilla.firefox",
        "com.microsoft.emmx", "com.brave.browser", "com.opera.browser", "com.duckduckgo.mobile.android",
    )

    private val news = listOf("news", "bbc", "guardian", "times", "economist", "reuters", "kindle",
        "books", "pocket", "reader", "substack", "medium", "feedly", "journal", "telegraph", "libby", "audible")
    private val useful = listOf("bank", "monzo", "revolut", "starling", "barclays", "lloyds", "natwest", "hsbc",
        "santander", "halifax", "nationwide", "amex", "paypal", "authenticator", "health", "nhs", "airways",
        "airline", "easyjet", "ryanair", "railway", "trainline")
    /** Too short to look for inside other words: "tfl" is in Netflix. */
    private val usefulWords = setOf("tfl")

    /** Emergency alerts and SOS, whoever made them. Never hidden. */
    fun isEmergency(pkg: String) = listOf("cellbroadcast", "emergency").any { it in pkg.lowercase() }

    fun neverVisible(pkg: String) = FadeApp.of(pkg) != null || pkg in social

    fun place(a: AppInfo): Place {
        val text = (a.pkg + " " + a.label).lowercase()
        return when {
            neverVisible(a.pkg) -> Place.HIDDEN
            a.pkg == PLAY -> Place.SUSPENDED
            a.essential -> Place.ESSENTIAL
            a.pkg in visible -> Place.VISIBLE
            a.pkg in hidden -> Place.HIDDEN
            a.news || news.any { it in text } -> Place.NEWS_PICK
            // A guess from the name is not certain, so it is still listed for checking.
            else -> Place.CHECK
        }
    }

    /** A hint shown beside CHECK apps that look like banking, health or travel. */
    fun looksUseful(a: AppInfo) = (a.pkg + " " + a.label).lowercase().let { t -> useful.any { it in t } || t.split(Regex("[^a-z]+")).any { it in usefulWords } }

    /** The full answer to "should this app be hidden right now?" */
    fun shouldHide(a: AppInfo, r: Rules, f: FadeState, inside: Boolean, browser: Boolean): Boolean {
        val fade = FadeApp.of(a.pkg)
        if (fade != null && fade in f.gone) return true
        if (a.essential || isEmergency(a.pkg) || a.pkg == PLAY) return false
        // Once a site is blocked, only the browser that obeys the block may stay.
        if (browser && f.gone.isNotEmpty() && a.pkg != CHROME) return true
        if (!inside) return false
        r.onlyHide?.let { return a.pkg in it }
        return a.pkg !in r.visible || neverVisible(a.pkg)
    }

    /**
     * The Play Store is never hidden. At home it's suspended or, where Android refuses that, closed by [PlayGuard].
     * Either way banking apps can still use its background services to check that the phone is genuine.
     */
    fun shouldSuspendPlay(r: Rules, inside: Boolean) = inside && r.onlyHide == null && PLAY !in r.visible

    const val PLAY = "com.android.vending"
    const val CHROME = "com.android.chrome"
}
