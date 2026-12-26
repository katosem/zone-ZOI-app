import java.util.Properties

plugins { id("com.android.application") }

// The release key lives outside this repo. Set ZONE_SIGNING to its folder, or put it in ~/zone-signing.
val signingFolder = File(System.getenv("ZONE_SIGNING") ?: "${System.getProperty("user.home")}/zone-signing")
val signing = Properties().apply { File(signingFolder, "keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

android {
    namespace = "app.zone"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.zone"
        minSdk = 36
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    // lab  = emulator only: fake location, fake Wi-Fi, fake usage, test clock.
    // real = the phone. None of the lab code is compiled into it.
    flavorDimensions += "where"
    productFlavors {
        create("lab") { dimension = "where"; versionNameSuffix = "-lab" }
        create("real") { dimension = "where" }
    }
    if (!signing.isEmpty) signingConfigs.create("release") {
        storeFile = File(signingFolder, signing.getProperty("storeFile"))
        storePassword = signing.getProperty("storePassword")
        keyAlias = signing.getProperty("keyAlias")
        keyPassword = signing.getProperty("keyPassword")
    }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.findByName("release") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-location:21.4.0")
    // Play services needs this when it is missing or updating, but does not bring it along.
    implementation("androidx.core:core:1.16.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// Never fall back to the public debug key, or to an unsigned app.
tasks.matching { it.name == "packageRealRelease" }.configureEach {
    val ready = !signing.isEmpty; val where = signingFolder.path
    doFirst { if (!ready) throw GradleException("No release key in $where. See SETUP.md.") }
}
