plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** The version, e.g. "0.6.1". */
val appVersion = "2.0.5"
/** The once-in-a-lifetime fourth number. Never reset it; it only shows when [showTiny] is on. */
val tinyNumber = 1
val showTiny = false

/** Discord's SDK, if it's here. Its terms keep it out of the repository; without it the app has no Discord page. */
val discordSdk = file("libs/discord_partner_sdk.aar").takeIf { it.exists() }

android {
    namespace = "com.rigatoni534.pastaplayer"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.rigatoni534.pastaplayer"
        minSdk = 26
        targetSdk = 37
        versionCode = 32
        // The tiny fourth number never resets. It's only added to the version (0.6.0.1) in a
        // release that bumps it: bump tinyNumber and set showTiny = true, then false again after.
        versionName = if (showTiny) "$appVersion.$tinyNumber" else appVersion
        buildConfigField("String", "CHANNEL", "\"stable\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Built unsigned, then signed by the release workflow (.github/workflows/release.yml).
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            val folder = if (discordSdk != null) "src/discord/java" else "src/nodiscord/java"
            java.srcDir(folder)
            kotlin.srcDir(folder)
            if (discordSdk != null) assets.srcDir("src/discord/assets")
            // Home screen widgets: the phone's only (the TV and PC don't compile this folder).
            java.srcDir("src/widgets/java")
            kotlin.srcDir("src/widgets/java")
            res.srcDir("src/widgets/res")
        }
        getByName("test") {
            java.srcDir("src/widgets/test")
            kotlin.srcDir("src/widgets/test")
        }
    }

    packaging {
        // Discord's SDK is only for the phones there are by now: 9 MB for each kind otherwise.
        if (discordSdk != null) jniLibs.excludes += listOf("armeabi", "armeabi-v7a", "x86", "x86_64", "mips", "mips64").flatMap { listOf("lib/$it/libdiscord_partner_sdk.so", "lib/$it/libjnidispatch.so") }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.material.kolor)
    implementation(libs.kyant.backdrop) {
        // Annotations only; the stdlib already brings a copy.
        exclude(group = "org.jetbrains", module = "annotations")
    }

    // Playback (ExoPlayer), the media session / notification, and album art loading.
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.palette)
    implementation(libs.coil.compose)

    // Home screen widgets.
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.text.google.fonts)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // What's playing, on Discord. JNA calls the SDK's functions.
    discordSdk?.let {
        implementation(files(it))
        implementation("${libs.jna.get()}@aar")
    }

    testImplementation(kotlin("test-junit"))
}
