import java.util.Properties

plugins { id("com.android.application") }

// Zone Easy: no computer and no signing out. It covers apps instead of hiding them.
val signingFolder = File(System.getenv("ZONE_SIGNING") ?: "${System.getProperty("user.home")}/zone-signing")
val signing = Properties().apply { File(signingFolder, "keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

/** The decisions, the dish and the page pieces are the strong version's own files, copied in at build time so there is only one copy to fix. */
abstract class SharedLogic : DefaultTask() {
    @get:InputFiles abstract val files: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty
    @TaskAction fun copy() {
        val dir = out.get().asFile; dir.deleteRecursively(); dir.mkdirs()
        files.forEach { it.copyTo(File(dir, it.name)) }
    }
}
val sharedLogic = tasks.register<SharedLogic>("sharedLogic") {
    files.from(listOf("ZoneLogic", "FadeOut", "Usage", "Rules", "Catalog", "Store", "Env", "Dish", "Look", "Pages").map { rootProject.file("app/src/main/kotlin/app/zone/$it.kt") })
}

android {
    namespace = "app.zone"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.zone.easy"
        minSdk = 26 // Android 8
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }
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
androidComponents.onVariants { it.sources.kotlin?.addGeneratedSourceDirectory(sharedLogic, SharedLogic::out) }

dependencies {
    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("androidx.core:core:1.16.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// Never fall back to the public debug key, or to an unsigned app.
tasks.matching { it.name == "packageRealRelease" }.configureEach {
    val ready = !signing.isEmpty; val where = signingFolder.path
    doFirst { if (!ready) throw GradleException("No release key in $where. See SETUP.md.") }
}
