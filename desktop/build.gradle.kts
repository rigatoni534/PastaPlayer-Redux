import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
}

/**
 * PastaPlayer for PC. It's the phone app's own source, compiled for the desktop: everything in
 * app/src/main/java except the files listed in [androidOnly], which talk to Android itself and have
 * a counterpart here (the files of the same names here). What's left of Android in the shared files (Context, Uri,
 * MediaItem…) is stood in for by small classes of the same names in src/main/kotlin/android and
 * src/main/kotlin/androidx. So a change to the app is a change to both.
 */
val androidOnly = listOf(
    "MainActivity.kt",
    "Device.kt",
    "music/MusicSource.kt",
    "music/FullCover.kt",
    "music/CoverPixels.kt",
    "ui/Pace.kt",
    "ui/PageBackdrop.kt",
    "ui/TitleBar.kt",
    "ui/WholeScreen.kt",
    "ui/theme/GoogleFonts.kt",
    "playback/PlaybackService.kt",
    "playback/SongDecoder.kt",
    "lyrics/LyricsFolder.kt",
    "extras/PastaSongs.kt",
    "integrations/CoolIntegrations.kt",
    "integrations/DiscordUi.kt",
    "integrations/NowPlayingLink.kt",
    "update/Updater.kt",
)

val appVersion = Regex("""val appVersion = "(.*)"""").find(rootProject.file("app/build.gradle.kts").readText())!!.groupValues[1]
version = appVersion

/** The app's icons: an `R.drawable` with a number for each, and the drawings themselves as resources. */
val icons by tasks.registering {
    val drawables = rootProject.fileTree("app/src/main/res/drawable") { include("*.xml") }
    val pictures = rootProject.fileTree("app/src/main/res/mipmap-xxxhdpi")
    val code = layout.buildDirectory.dir("generated/icons/kotlin")
    val files = layout.buildDirectory.dir("generated/icons/resources")
    inputs.files(drawables, pictures)
    inputs.property("version", appVersion)
    outputs.dirs(code, files)
    doLast {
        val names = drawables.files.sortedBy { it.name }
        val shots = pictures.files.sortedBy { it.name }
        files.get().dir("drawable").asFile.apply { deleteRecursively(); mkdirs() }.let { d -> 
            shots.forEach { it.copyTo(d.resolve(it.name)) }
            // The one thing in them only Android knows.
            names.forEach { d.resolve(it.name).writeText(it.readText().replace("@android:color/white", "#FFFFFFFF")) }
        }
        code.get().file("com/rigatoni534/pastaplayer/R.kt").asFile.apply { parentFile.mkdirs() }.writeText(
            buildString {
                appendLine("package com.rigatoni534.pastaplayer\n")
                appendLine("object R {\n    object drawable {")
                names.forEachIndexed { i, f -> appendLine("        const val ${f.nameWithoutExtension} = ${i + 1}") }
                appendLine("    }\n    object mipmap {")
                shots.forEachIndexed { i, f -> appendLine("        const val ${f.nameWithoutExtension} = ${names.size + i + 1}") }
                appendLine("    }\n    object array {\n        const val com_google_android_gms_fonts_certs = 0\n    }")
                appendLine("    val drawables = listOf(${(names + shots).joinToString { "\"${it.name}\"" }})\n}\n")
                appendLine("object BuildConfig {\n    const val VERSION_NAME = \"$appVersion\"\n    const val CHANNEL = \"stable\"\n    const val APPLICATION_ID = \"com.rigatoni534.pastaplayer\"\n    const val DEBUG = false\n}")
            },
        )
    }
}

sourceSets.main {
    kotlin.srcDir(rootProject.file("app/src/main/java"))
    kotlin.srcDir(icons.map { it.outputs.files.first { f -> f.name == "kotlin" } })
    val phone = rootProject.file("app/src/main/java/com/rigatoni534/pastaplayer")
    kotlin.exclude { it.file.startsWith(phone) && it.file.relativeTo(phone).invariantSeparatorsPath in androidOnly }
    resources.srcDir(rootProject.file("app/src/main/resources"))
    resources.srcDir(icons.map { it.outputs.files.first { f -> f.name == "resources" } })
}

kotlin {
    jvmToolchain(21)
    compilerOptions.optIn.addAll(
        "androidx.compose.material3.ExperimentalMaterial3Api",
        "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
    )
}

/** What this computer is, in FFmpeg's words. Each PC version only carries its own. */
val platform = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = if (System.getProperty("os.arch").let { it == "aarch64" || it == "arm64" }) "arm64" else "x86_64"
    when {
        "win" in os -> "windows-$arch"
        "mac" in os -> "macosx-$arch"
        else -> "linux-$arch"
    }
}

/**
 * Some libraries bring their native parts for every system there is, or tools the app doesn't use.
 * They're repacked with just what this computer needs. (Skia's is the packager's own job.)
 */
val wholesale: Configuration by configurations.creating {
    isCanBeConsumed = false
    // Found the way the app's own libraries are.
    fun <T : Any> same(key: Attribute<T>) = configurations.runtimeClasspath.get().attributes.getAttribute(key)?.let { attributes.attribute(key, it) }
    configurations.runtimeClasspath.get().attributes.keySet().forEach { same(it) }
}
configurations.configureEach {
    if (name == "runtimeClasspath" || name == "testRuntimeClasspath") {
        exclude("org.xerial", "sqlite-jdbc")
    }
}
val slim by tasks.registering(Jar::class) {
    archiveFileName = "natives-$platform.jar"
    destinationDirectory = layout.buildDirectory.dir("natives")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    val (os, arch) = platform.split('-')
    val sqlite = mapOf("windows" to "Windows", "macosx" to "Mac", "linux" to "Linux")[os] + "/" + (if (arch == "arm64") "aarch64" else "x86_64") + "/"
    from(wholesale.elements.map { jars ->
        jars.map { it.asFile }.filter { j -> j.name.startsWith("sqlite-jdbc-") || j.name.startsWith("ffmpeg-") }.map(::zipTree)
    })
    eachFile {
        val part = path
        val unused = when {
            part.startsWith("org/sqlite/native/") -> !part.startsWith("org/sqlite/native/$sqlite")
            // Video filters, cameras and the command line tools.
            part.startsWith("org/bytedeco/ffmpeg/$platform/") -> listOf("avfilter", "avdevice", "swscale").any { it in name } || name.substringBefore('.') in setOf("ffmpeg", "ffprobe")
            part.startsWith("META-INF/") -> name == "module-info.class" || name.endsWith(".SF") || name.endsWith(".RSA")
            else -> name == "module-info.class"
        }
        if (unused) exclude()
    }
    includeEmptyDirs = false
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:${libs.versions.composeDesktop.get()}")
    implementation(libs.lifecycle.desktop)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.material.kolor)
    implementation(libs.kyant.backdrop)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.swing)
    // Android has these two built in.
    implementation(libs.json)
    implementation(libs.sqlite.jdbc)
    // Talks to Windows, for the title bar.
    implementation(libs.jna)
    // Reads every kind of music file (LGPL build).
    implementation(libs.ffmpeg)
    val ffmpeg = libs.versions.ffmpeg.get()
    runtimeOnly("org.bytedeco:javacpp:${ffmpeg.substringAfter('-')}:$platform")
    wholesale("org.bytedeco:ffmpeg:$ffmpeg:$platform")
    wholesale(libs.sqlite.jdbc)
    runtimeOnly(files(slim))

    testImplementation(kotlin("test-junit"))
}

compose.desktop.application {
    mainClass = "com.rigatoni534.pastaplayer.PcMainKt"
    nativeDistributions {
        targetFormats(TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Dmg)
        packageName = "PastaPlayer"
        // Installers only know three numbers.
        packageVersion = appVersion.split('.').take(3).joinToString(".")
        description = "A Material 3 Expressive music player"
        vendor = "rigatoni534"
        // crypto.ec: secure connections (lyrics, fonts, updates). charsets: lyrics in old encodings.
        modules("java.sql", "java.naming", "jdk.unsupported", "jdk.accessibility", "jdk.crypto.ec", "jdk.charsets")
        windows {
            iconFile = file("icons/PastaPlayer.ico")
            menu = true
            shortcut = true
            dirChooser = true
            // No administrator needed, so updates install without asking for one.
            perUserInstall = true
            // Always this one: it's how Windows knows a new version replaces the old one.
            upgradeUuid = "6f0c2a5e-3b4d-4c1c-9a57-2f7d0e9b81c4"
        }
        linux { iconFile = file("icons/PastaPlayer.png") }
    }
}

// The phone app's own tests, on the PC's version of things too, but for the ones about Android.
sourceSets.test {
    kotlin.srcDir(rootProject.file("app/src/test/java"))
    kotlin.exclude("**/PastaSongsTest.kt")
}

tasks.test {
    systemProperty("pastaplayer.home", temporaryDir.resolve("home").path)
    systemProperty("pastaplayer.music", rootProject.file("songs").path)
    systemProperty("pastaplayer.songs", rootProject.file("songs").path)
}
