plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/**
 * PastaPlayer for Android TV: a now playing screen for the phone's or PC's music, which also plays
 * it. It's the phone app's own source with another activity ([TvActivity]) and only what a TV needs
 * in its manifest; R8 leaves the rest out.
 */
val phone = rootProject.file("app/build.gradle.kts").readText()
val appVersion = Regex("""val appVersion = "(.*)"""").find(phone)!!.groupValues[1]
val appCode = Regex("""versionCode = (\d+)""").find(phone)!!.groupValues[1].toInt()

android {
    // The same as the phone's, so the shared code finds its R and BuildConfig.
    namespace = "com.rigatoni534.pastaplayer"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.rigatoni534.pastaplayer.tv"
        minSdk = 26
        targetSdk = 37
        versionCode = appCode
        versionName = appVersion
        buildConfigField("String", "CHANNEL", "\"tv\"")
    }

    sourceSets {
        getByName("main") {
            java.srcDir("../app/src/main/java")
            kotlin.srcDir("../app/src/main/java")
            java.srcDir("../app/src/nodiscord/java")
            kotlin.srcDir("../app/src/nodiscord/java")
            res.srcDir("../app/src/main/res")
            resources.srcDir("../app/src/main/resources")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "../app/proguard-rules.pro")
            // Built unsigned, then signed by the release workflow, like the phone's.
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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
        exclude(group = "org.jetbrains", module = "annotations")
    }
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.palette)
    implementation(libs.coil.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.text.google.fonts)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
}
