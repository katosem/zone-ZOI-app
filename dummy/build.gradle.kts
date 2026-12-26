plugins { id("com.android.application") }

// Tiny stand-ins that use the real package names. Emulator only.
val stand = mapOf(
    "tiktok" to ("com.zhiliaoapp.musically" to "TikTok"),
    "instagram" to ("com.instagram.android" to "Instagram"),
    "x" to ("com.twitter.android" to "X"),
    "studio" to ("com.ss.android.tt.creator" to "TikTok Studio"),
    "chess" to ("com.chess" to "Chess"),
    "whatsapp" to ("com.whatsapp" to "WhatsApp"),
    "bank" to ("com.example.mybank" to "My Bank"),
    "game" to ("com.example.game" to "Block Game"),
    "firefox" to ("org.mozilla.firefox" to "Firefox"),
)
android {
    namespace = "dummy"
    compileSdk = 37
    defaultConfig { minSdk = 36; targetSdk = 36; versionCode = 1; versionName = "1" }
    flavorDimensions += "app"
    productFlavors {
        stand.forEach { (n, v) ->
            create(n) {
                dimension = "app"
                applicationId = v.first
                manifestPlaceholders["label"] = v.second
                manifestPlaceholders["scheme"] = if (n == "firefox") "http" else "dummy-$n"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
