plugins { id("com.android.application") }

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
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") } }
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
