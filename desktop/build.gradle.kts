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
    "lyrics/StageCover.kt",
    "music/DeleteSong.kt",
    "ui/Pace.kt",
    "ui/PageBackdrop.kt",
    "ui/TitleBar.kt",
    "ui/WholeScreen.kt",
    "ui/Buzzer.kt",
    "settings/FirstRun.kt",
    "ui/theme/GoogleFonts.kt",
    "playback/PlaybackService.kt",
    "playback/MirrorPlayer.kt",
    "playback/SongDecoder.kt",
    "playback/Outputs.kt",
    "lyrics/LyricsFolder.kt",
    "extras/PastaSongs.kt",
    "integrations/CoolIntegrations.kt",
    "integrations/NowPlayingLink.kt",
    "integrations/TogetherPlayer.kt",
    "sync/LendingService.kt",
    "sync/GroupNotice.kt",
    "sync/Nearby.kt",
    "sync/RemoteSongs.kt",
    "update/Updater.kt",
    "share/ShareExport.kt",
    "share/PresetFiles.kt",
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

// The font is the phone app's.
tasks.processResources { from(rootProject.file("app/src/main/res/font")) { into("fonts") } }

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
    // Finds other devices on the network (Android has this built in too).
    implementation(libs.jmdns)
    runtimeOnly(libs.slf4j.nop)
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
        macOS {
            iconFile = file("icons/PastaPlayer.icns")
            bundleID = "com.rigatoni534.pastaplayer"
            dockName = "PastaPlayer"
        }
    }
}

// The phone app's own tests, on the PC's version of things too, but for the ones about Android.
sourceSets.test {
    kotlin.srcDir(rootProject.file("app/src/test/java"))
    kotlin.exclude("**/PastaSongsTest.kt")
    // The phone and TV apps update themselves; the PC has its own updater.
    kotlin.exclude("**/UpdateFileTest.kt")
    // The equalizer's place in ExoPlayer; the PC runs its sound through it itself.
    kotlin.exclude("**/EqProcessorTest.kt")
}

tasks.test {
    systemProperty("pastaplayer.home", temporaryDir.resolve("home").path)
    systemProperty("pastaplayer.music", rootProject.file("songs").path)
    systemProperty("pastaplayer.songs", rootProject.file("songs").path)
}

// ---- The app as it's released: compiled to machine code by GraalVM, with no Java in it. ----
// packageNative makes it and its installer. GRAALVM_HOME says where GraalVM 25 is. On Windows it also takes
// Microsoft's C++ Build Tools.

val onWindows = platform.startsWith("windows")
val nativeWork = layout.buildDirectory.dir("native")
fun graalvm(tool: String): String {
    val home = System.getenv("GRAALVM_HOME") ?: error("Set GRAALVM_HOME to where GraalVM is")
    return file("$home/bin/$tool" + if (!onWindows) "" else if (tool == "native-image") ".cmd" else ".exe").path
}
/** Runs something with Microsoft's compiler within reach. */
fun ExecSpec.withCompiler(vararg command: String) {
    if (!onWindows) { commandLine(*command); return }
    val studio = file("${System.getenv("ProgramFiles(x86)")}/Microsoft Visual Studio")
    val setUp = listOf("Program Files", "Program Files (x86)").map { file("C:/$it/Microsoft Visual Studio") }.plus(studio).filter { it.exists() }
        .flatMap { it.listFiles().orEmpty().filter { y -> y.name.all(Char::isDigit) }.sortedByDescending { y -> y.name } }
        .flatMap { it.listFiles().orEmpty().toList() }.map { it.resolve("VC/Auxiliary/Build/vcvars64.bat") }.firstOrNull { it.exists() }
        ?: error("Microsoft's C++ Build Tools aren't installed")
    val script = nativeWork.get().file("with-compiler.cmd").asFile
    script.parentFile.mkdirs()
    script.writeText("@echo off\r\ncall \"$setUp\" >nul\r\n" + command.joinToString(" ") { "\"$it\"" } + "\r\nexit /b %ERRORLEVEL%\r\n")
    commandLine("cmd", "/c", script.path)
}

abstract class Runs @Inject constructor(@get:Internal val exec: ExecOperations, @get:Internal val fs: FileSystemOperations) : DefaultTask()

val nativeApp by tasks.registering(Runs::class) {
    description = "Compiles the app to machine code: build/native/app/PastaPlayer"
    val classes = tasks.jar.flatMap { it.archiveFile }
    val libraries = configurations.runtimeClasspath
    val known = file("native")
    val icon = file("icons/PastaPlayer.ico")
    inputs.files(classes, libraries, known, icon)
    outputs.dir(nativeWork.map { it.dir("app") })
    // Compose repacks Skia's library next to the app; here it's taken out of its jar.
    doLast {
        val work = nativeWork.get().asFile
        val app = work.resolve("app/PastaPlayer")
        fs.delete { delete(app) }
        val bin = if (onWindows) app else app.resolve("bin")
        bin.mkdirs()
        val path = (listOf(classes.get().asFile) + libraries.get().files.filter { it.name.endsWith(".jar") }).joinToString(File.pathSeparator)
        exec.exec { commandLine(graalvm("java"), known.resolve("Reachable.java").path, work.resolve("reachable").path, path) }
        // Most of what was written down on Windows is the app's own, and the same everywhere. What isn't there is skipped.
        val lists = listOf(work.resolve("reachable"), known.resolve("windows"), known.resolve(platform.substringBefore('-'))).distinct().filter { it.exists() }
        val options = mutableListOf(
            "-cp", path,
            // SQLite's own instructions are for a part that isn't packed.
            "--exclude-config", ".*natives-.*[.]jar", "META-INF.native-image.org.xerial.*",
            "-J-Xmx${System.getenv("NATIVE_MEMORY") ?: "7g"}", "-O2",
            // Takes every core there is otherwise, for minutes.
            "--parallelism=${System.getenv("NATIVE_THREADS") ?: (Runtime.getRuntime().availableProcessors() / 3).coerceAtLeast(2)}",
            "-H:+UnlockExperimentalVMOptions", "-H:ConfigurationFileDirectories=" + lists.joinToString(",") { it.path },
            "-H:+AddAllCharsets", "--enable-native-access=ALL-UNNAMED", "-Djava.awt.headless=false",
            // What works on every computer the Java version did.
            "-march=compatibility",
        )
        if (onWindows) {
            val number = (appVersion.split('.') + listOf("0", "0", "0")).take(4).joinToString(",")
            fun String.quoted() = "\"" + replace("\\", "\\\\") + "\""
            work.resolve("app.rc").writeText(
                """
                1 ICON ${icon.path.quoted()}
                1 24 ${known.resolve("PastaPlayer.manifest").path.quoted()}
                1 VERSIONINFO
                FILEVERSION $number
                PRODUCTVERSION $number
                FILETYPE 1
                { BLOCK "StringFileInfo" { BLOCK "040904b0" {
                  VALUE "CompanyName", "rigatoni534"
                  VALUE "FileDescription", "PastaPlayer"
                  VALUE "FileVersion", "$appVersion"
                  VALUE "ProductName", "PastaPlayer"
                  VALUE "ProductVersion", "$appVersion"
                } } BLOCK "VarFileInfo" { VALUE "Translation", 0x409, 1200 } }
                """.trimIndent(),
            )
            exec.exec { withCompiler("rc.exe", "/nologo", "/fo", work.resolve("app.res").path, work.resolve("app.rc").path) }
            options += listOf(work.resolve("app.res").path, "/SUBSYSTEM:WINDOWS", "/ENTRY:mainCRTStartup", "/MANIFEST:NO").map { "-H:NativeLinkerOption=$it" }
        }
        options += listOf("-o", bin.resolve("PastaPlayer").path, "com.rigatoni534.pastaplayer.PcMainKt")
        val list = work.resolve("options.txt")
        list.writeText(options.joinToString("\n") { "\"" + it.replace("\\", "/") + "\"" })
        exec.exec { withCompiler(graalvm("native-image"), "@" + list.path) }

        // What it loads while it runs, where Java's own parts look for it.
        val home = File(System.getenv("GRAALVM_HOME"))
        val library = if (onWindows) "skiko-windows-x64.dll" else "libskiko-${platform}.so".replace("x86_64", "x64")
        fs.copy {
            from(libraries.get().files.filter { it.name.startsWith("skiko-awt-runtime") }.map(::zipTree)) { include(library, "icudtl.dat") }
            into(bin)
        }
        if (onWindows) {
            fs.copy { from(bin) { include("*.dll"); exclude("skiko*", "java.dll", "jvm.dll") }; into(bin.resolve("bin")) }
            fs.copy { from(home.resolve("lib")) { include("fontconfig.bfc", "psfontj2d.properties", "tzdb.dat", "tzmappings") }; into(bin.resolve("lib")) }
        }
        else {
            fs.copy { from(home.resolve("lib")) { include("libjawt.so", "libfreetype.so") }; into(bin) }
            fs.copy { from(bin) { include("*.so"); exclude("libskiko*") }; into(bin.resolve("lib")) }
            fs.copy { from(file("icons/PastaPlayer.png")); into(app.resolve("lib")) }
        }
        fs.copy { from(home) { include("LICENSE*", "legal/java.desktop/**", "legal/java.base/**") }; into(app.resolve("legal")) }
    }
}

val packageNative by tasks.registering(Runs::class) {
    description = "Makes the native app's installer: build/native/installer"
    dependsOn(nativeApp)
    // What Windows installers are made with. Compose brings it.
    if (onWindows) dependsOn(rootProject.tasks.matching { it.name == "unzipWix" }, tasks.matching { it.name == "unzipWix" })
    outputs.dir(nativeWork.map { it.dir("installer") })
    outputs.upToDateWhen { false }
    doLast {
        val work = nativeWork.get().asFile
        val image = work.resolve("app/PastaPlayer")
        // How the packager knows a folder it didn't make itself.
        val state = image.resolve(if (onWindows) "app/.jpackage.xml" else "lib/app/.jpackage.xml")
        state.parentFile.mkdirs()
        val packager = System.getProperty("java.version")
        val number = appVersion.split('.').take(3).joinToString(".")
        state.writeText(
            """
            <?xml version="1.0" ?>
            <jpackage-state version="$packager" platform="${if (onWindows) "windows" else "linux"}"><app-version>$number</app-version><main-launcher>PastaPlayer</main-launcher><main-class>com.rigatoni534.pastaplayer.PcMainKt</main-class><signed>false</signed><app-store>false</app-store></jpackage-state>
            """.trimIndent(),
        )
        val to = work.resolve("installer")
        fs.delete { delete(to) }
        val common = listOf(
            System.getProperty("java.home") + "/bin/jpackage", "--type", if (onWindows) "msi" else "deb", "--app-image", image.path, "--dest", to.path,
            "--name", "PastaPlayer", "--app-version", number, "--vendor", "rigatoni534", "--description", "A Material 3 Expressive music player",
        )
        exec.exec {
            // For native/installer/overrides.wxi.
            environment("PASTAPLAYER_ICON", file("icons/PastaPlayer.ico").path)
            if (onWindows) environment("PATH", rootProject.file("build/wix311").path + File.pathSeparator + System.getenv("PATH"))
            // The same id as ever: it's how Windows knows a new version replaces the old one.
            commandLine(common + if (onWindows) listOf("--resource-dir", file("native/installer").path, "--win-menu", "--win-shortcut", "--win-dir-chooser", "--win-per-user-install", "--win-upgrade-uuid", "6f0c2a5e-3b4d-4c1c-9a57-2f7d0e9b81c4") // FFmpeg asks for these two, and the packager can't see inside the app.
                else listOf("--linux-shortcut", "--linux-package-deps", "libva2, libva-drm2"))
        }
    }
}
