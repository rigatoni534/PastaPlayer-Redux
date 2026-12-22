package com.rigatoni534.pastaplayer.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import com.rigatoni534.pastaplayer.AppChannel
import com.rigatoni534.pastaplayer.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A PastaPlayer release, from the website or from GitHub Releases. */
data class Release(
    val version: String,
    val name: String,
    val notes: String,
    val apkUrl: String?,
    val pageUrl: String,
    /** The APK's SHA-256 (hex), when the website lists it: the download is checked against it. */
    val sha256: String? = null,
)

/**
 * In-app updates. The website (GitHub Pages, the `pages` branch) is the main source: each channel
 * has a version file next to its APK. GitHub Releases is the backup, used only when the website
 * can't be reached. The APK is downloaded and handed to Android's package installer, which asks
 * the user to confirm (and refuses anything not signed with the same key as the installed app).
 */
object Updater {
    private const val ReleasesApi = "https://api.github.com/repos/rigatoni534/PastaPlayer-Redux/releases?per_page=20"
    private const val Website = "https://rigatoni534.github.io/PastaPlayer-Redux/"
    const val ActionInstallStatus = "com.rigatoni534.pastaplayer.INSTALL_STATUS"

    /**
     * This channel's version file: on the website, and (as a backup) the same file straight from
     * the repository's `pages` branch. The file's "apk" is relative to where it was found.
     */
    private val manifests: List<String>
        get() {
            val file = if (AppChannel.experimental) "experimental.json" else "stable.json"
            return listOf(
                "${Website}stuff/apks/$file",
                "https://raw.githubusercontent.com/rigatoni534/PastaPlayer-Redux/pages/stuff/apks/$file",
            )
        }

    /** The newest version for this app: from the website, else GitHub Releases. */
    suspend fun latest(): Release? =
        manifests.firstNotNullOfOrNull { runCatching { fromManifest(it) }.getOrNull() }
            ?: releases().maxWithOrNull { a, b -> compare(a.version, b.version) }

    /** Reads a version file like {"version": "0.2.0", "name": ..., "notes": ..., "apk": "stable.apk", "sha256": ...}. */
    private suspend fun fromManifest(url: String): Release = withContext(Dispatchers.IO) {
        // The query only gets past caches that might still hold an older version file.
        val conn = URL(url + "?t=" + System.currentTimeMillis() / 60_000).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        try {
            check(conn.responseCode == 200) { "$url returned ${conn.responseCode}" }
            val o = JSONObject(conn.inputStream.bufferedReader().readText())
            val version = o.getString("version")
            check(validVersion(version)) { "Bad version $version" }
            Release(
                version = version,
                name = o.optString("name", "PastaPlayer $version"),
                notes = o.optString("notes"),
                apkUrl = o.optString("apk").takeIf { it.isNotEmpty() }?.let { URL(URL(url), it).toString() },
                pageUrl = o.optString("page", Website),
                sha256 = o.optString("sha256").takeIf { it.length == 64 },
            )
        } finally {
            conn.disconnect()
        }
    }

    /** Published GitHub releases for this channel. */
    private suspend fun releases(): List<Release> = withContext(Dispatchers.IO) {
        val conn = URL(ReleasesApi).openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        try {
            check(conn.responseCode == 200) { "GitHub returned ${conn.responseCode}" }
            val arr = JSONArray(conn.inputStream.bufferedReader().readText())
            (0 until arr.length()).map { arr.getJSONObject(it) }
                .filter { !it.optBoolean("draft") }
                .mapNotNull { r ->
                    val version = versionOf(r.optString("tag_name")) ?: return@mapNotNull null
                    val assets = r.optJSONArray("assets")
                    val apk = assets?.let { a ->
                        (0 until a.length()).map { a.getJSONObject(it) }
                            .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
                    }
                    Release(version, r.optString("name"), r.optString("body"), apk, r.optString("html_url"))
                }
        } finally {
            conn.disconnect()
        }
    }

    fun isNewer(release: Release, appVersion: String) = compare(release.version, appVersion) > 0

    /** Stable versions look like "1.2.0" (or, once in a lifetime, "0.6.0.1"); Experimental ones like "v12". */
    private fun validVersion(v: String): Boolean =
        if (AppChannel.experimental) v.startsWith("v") && v.length > 1 && v.drop(1).all(Char::isDigit)
        else Regex("\\d+\\.\\d+(\\.\\d+){0,2}").matches(v)

    /**
     * The version a release tag stands for in this app's channel, or null if it's for the other one.
     * Stable: "v1.0.0" -> "1.0.0". Experimental: "experimental-v12" -> "v12".
     */
    private fun versionOf(tag: String): String? =
        if (AppChannel.experimental) {
            tag.removePrefix(AppChannel.experimentalTagPrefix)
                .takeIf { tag.startsWith(AppChannel.experimentalTagPrefix) && it.isNotEmpty() && it.all(Char::isDigit) }
                ?.let { "v$it" }
        } else {
            if (tag.startsWith("experimental")) null else Regex("\\d+\\.\\d+(\\.\\d+){0,2}").find(tag)?.value
        }

    private fun compare(a: String, b: String): Int =
        if (AppChannel.experimental) (a.removePrefix("v").toIntOrNull() ?: 0).compareTo(b.removePrefix("v").toIntOrNull() ?: 0)
        else compareVersions(a, b)

    /** Downloads the release APK, reporting progress 0..1, and checks it against the website's checksum. */
    suspend fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val url = requireNotNull(release.apkUrl) { "This release has no APK attached" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "pastaplayer-${release.version}.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        try {
            check(conn.responseCode == 200) { "Download failed (${conn.responseCode})" }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        release.sha256?.let { expected ->
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expected, ignoreCase = true)) {
                file.delete()
                error("The download was damaged (checksum didn't match). Try again.")
            }
        }
        file
    }

    /** Android requires the user to allow installs from PastaPlayer once. */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Starts installing [apk]; Android then shows its confirmation screen (see MainActivity). */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply { setAppPackageName(context.packageName) }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("pastaplayer.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val status = PendingIntent.getActivity(
                context,
                sessionId,
                Intent(context, MainActivity::class.java).setAction(ActionInstallStatus).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(status.intentSender)
        }
    }
}

/** Compares dotted versions ("1.10.0" > "1.9.2"); anything after a dash is ignored. */
fun compareVersions(a: String, b: String): Int {
    fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val pa = parts(a)
    val pb = parts(b)
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val d = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
        if (d != 0) return d
    }
    return 0
}
