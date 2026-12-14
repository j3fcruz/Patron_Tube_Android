import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// ---------------------------------------------------------------------------
// Versioning: versionName = semantic version; versionCode = monotonically increasing build
// number. Displayed in About as "v<versionName> (build <versionCode>)".
// ---------------------------------------------------------------------------
val appVersionName = "1.0.0"
val appVersionCode = 1

// ABIs that ship in the APK. Single source of truth for: the cargo-ndk targets, the APK ABI filter
// (so no ABI is packaged without libtube_core.so) and the post-build check of the Rust output.
val rustAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")

// ---------------------------------------------------------------------------
// Secrets: never committed. Read from local.properties (gitignored) or environment.
// ---------------------------------------------------------------------------
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
fun secret(name: String): String =
    (localProps.getProperty(name) ?: System.getenv(name) ?: "").trim()

// A malformed GOOGLE_WEB_CLIENT_ID is a build error (never silently replaced). Empty is allowed: users can enter their
// own Web client ID in the app (Account › API diagnostics). A client SECRET must never be placed here.
secret("GOOGLE_WEB_CLIENT_ID").let { id ->
    if (id.isNotEmpty() && !Regex("^[0-9]{6,}-[a-z0-9_-]{16,}\\.apps\\.googleusercontent\\.com$").matches(id)) {
        throw GradleException(
            "GOOGLE_WEB_CLIENT_ID is set but is not an OAuth client ID (expected 123456789012-xxxx.apps.googleusercontent.com). " +
                "Use the *Web application* client ID, never a client secret, or leave it empty.",
        )
    }
}

fun String.asBuildConfigString(): String =
    "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
val hasReleaseSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProps.getProperty(it).isNullOrBlank() }

android {
    namespace = "com.patronhubdevs.tube"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.patronhubdevs.tube"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Only ABIs for which tube-core is built (the native core is required for link parsing and the stream guard).
        ndk { abiFilters += rustAbis }

        // Public, restrictable identifiers — still kept out of source control.
        // YOUTUBE_API_KEY must be restricted in Google Cloud to: Android apps
        // (com.patronhubdevs.tube + release SHA-1) and API = YouTube Data API v3.
        buildConfigField("String", "YOUTUBE_API_KEY", secret("YOUTUBE_API_KEY").asBuildConfigString())
        // OAuth *Web* client ID used as serverClientId for Sign in with Google.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", secret("GOOGLE_WEB_CLIENT_ID").asBuildConfigString())
        buildConfigField("int", "YOUTUBE_DAILY_QUOTA_UNITS", (secret("YOUTUBE_DAILY_QUOTA_UNITS").ifBlank { "10000" }))
        buildConfigField("String", "PUBLISHER_NAME", "\"PatronHubDevs IT Services\"")
        buildConfigField("String", "PUBLISHER_WEBSITE", "\"https://patronhubdevs.com\"")
        // Product website not yet assigned -> empty -> omitted from About (never fabricated).
        buildConfigField("String", "PRODUCT_WEBSITE", secret("TUBE_PRODUCT_WEBSITE").asBuildConfigString())
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                enableV1Signing = false // minSdk 26 -> v2+ only
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            isJniDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        allWarningsAsErrors = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*", "/META-INF/NOTICE*")
        jniLibs.useLegacyPackaging = false
    }
    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("rustJniLibs"))
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
    }
}

// ---------------------------------------------------------------------------
// Rust core (rust/tube-core) -> libtube_core.so via cargo-ndk.
// Requires: rustup targets aarch64-linux-android armv7-linux-androideabi x86_64-linux-android,
//           `cargo install cargo-ndk`, and ANDROID_NDK_HOME (or NDK installed via SDK Manager).
// ---------------------------------------------------------------------------
val skipRust = (findProperty("tube.skipRust") as String?)?.toBoolean() == true
val rustDir = rootProject.file("rust/tube-core")
val rustOut = layout.buildDirectory.dir("rustJniLibs")

val buildRustCore by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds rust/tube-core for Android ABIs with cargo-ndk."
    onlyIf { !skipRust }
    inputs.dir(rustDir.resolve("src"))
    inputs.file(rustDir.resolve("Cargo.toml"))
    inputs.file(rustDir.resolve("Cargo.lock"))
    outputs.dir(rustOut)
    workingDir = rustDir
    commandLine(
        buildList {
            add("cargo"); add("ndk")
            rustAbis.forEach { add("-t"); add(it) }
            addAll(listOf("--platform", "26", "-o", rustOut.get().asFile.absolutePath))
            addAll(listOf("build", "--release", "--locked", "--features", "android"))
        },
    )
    // cargo can exit 0 without producing a library for an ABI; never package such a build.
    doLast {
        val missing = rustAbis.filter { abi ->
            val so = rustOut.get().asFile.resolve("$abi/libtube_core.so")
            !so.isFile || so.length() == 0L
        }
        if (missing.isNotEmpty()) throw GradleException("tube-core was not built for: ${missing.joinToString()}")
        logger.lifecycle("tube-core verified for ${rustAbis.joinToString()}")
    }
}
// preBuild is a dependency of every variant, so test*, lint*, assemble* and bundle* all build the Rust core.
tasks.named("preBuild") { dependsOn(buildRustCore) }

// A build made with -Ptube.skipRust=true has no native core (stream guard and link parsing fail closed):
// refuse to produce a release artifact from it.
gradle.taskGraph.whenReady {
    if (skipRust && allTasks.any { t ->
            t.project == project && t.name.contains("Release") && (t.name.startsWith("assemble") || t.name.startsWith("bundle") || t.name.startsWith("package"))
        }
    ) {
        throw GradleException("Refusing to build a release artifact with -Ptube.skipRust=true (no native core).")
    }
}

// Policy documents are bundled from the repository root (single source of truth) so the
// privacy policy and license list are readable offline inside the app.
val policyAssetsDir = layout.buildDirectory.dir("generated/policyAssets")
val copyPolicyAssets by tasks.registering(Copy::class) {
    from(rootProject.file("PRIVACY.md"))
    from(rootProject.file("THIRD_PARTY_LICENSES.md")) { rename { "third_party_licenses.txt" } }
    into(policyAssetsDir)
}
android.sourceSets["main"].assets.srcDir(policyAssetsDir)
tasks.named("preBuild") { dependsOn(copyPolicyAssets) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.play.services.auth)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.androidx.webkit)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
