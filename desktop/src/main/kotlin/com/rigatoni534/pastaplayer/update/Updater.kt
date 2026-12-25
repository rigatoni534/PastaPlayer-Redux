package com.rigatoni534.pastaplayer.update

import android.content.Context
import com.rigatoni534.pastaplayer.PcFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A PastaPlayer release, from GitHub Releases. */
data class Release(
    val version: String,
    val name: String,
    val notes: String,
    val apkUrl: String?,
    val pageUrl: String,
    /** The installer's SHA-256 (hex), when GitHub lists it: the download is checked against it. */
    val sha256: String? = null,
)

/**
 * Updates for the PC version: the newest published GitHub release with a Windows installer in it.
 * Windows gets it downloaded, checked and started; elsewhere the release's page opens.
 */
object Updater {
    private const val Releases = "https://api.github.com/repos/rigatoni534/PastaPlayer-Redux/releases?per_page=15"

    /** The newest version there is for PC, or null if there's none yet. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val conn = URL(Releases).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            check(conn.responseCode == 200) { "GitHub returned ${conn.responseCode}" }
            newest(JSONArray(conn.inputStream.bufferedReader().readText()), PcFiles.windows)
        } finally {
            conn.disconnect()
        }
    }

    /** Some releases are only for the phone, and Experimental's aren't for this app. */
    internal fun newest(releases: JSONArray, windows: Boolean): Release? = (0 until releases.length()).mapNotNull { i ->
        val r = releases.getJSONObject(i)
        val version = r.getString("tag_name").removePrefix("v")
        if (r.optBoolean("draft") || r.optBoolean("prerelease") || !Regex("\\d+\\.\\d+(\\.\\d+){0,2}").matches(version)) return@mapNotNull null
        val files = r.getJSONArray("assets")
        val installer = (0 until files.length()).map(files::getJSONObject).firstOrNull { it.getString("name").endsWith(".msi") } ?: return@mapNotNull null
        val url = installer.getString("browser_download_url")
        val sha = installer.optString("digest").removePrefix("sha256:")
        Release(
            version = version,
            name = r.optString("name").ifEmpty { "PastaPlayer $version" },
            notes = r.optString("body").substringBefore("\n**APK:**").trim(),
            // Never run something that can't be checked: then it's the page.
            apkUrl = url.takeIf { windows && it.startsWith("https://github.com/rigatoni534/PastaPlayer-Redux/") && sha.length == 64 },
            pageUrl = r.optString("html_url"),
            sha256 = sha.takeIf { it.length == 64 },
        )
    }.maxWithOrNull { a, b -> compareVersions(a.version, b.version) }

    fun isNewer(release: Release, appVersion: String) = compareVersions(release.version, appVersion) > 0

    /** Downloads the installer, reporting progress 0..1, and checks it against GitHub's checksum. */
    suspend fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val url = requireNotNull(release.apkUrl) { "This release has no installer" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "PastaPlayer-${release.version}.msi")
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

    fun canInstall(@Suppress("UNUSED_PARAMETER") context: Context) = true

    fun openInstallPermission(@Suppress("UNUSED_PARAMETER") context: Context) = Unit

    /** Starts the installer, and gets out of its way (it replaces the app's files). */
    fun install(@Suppress("UNUSED_PARAMETER") context: Context, apk: File) {
        ProcessBuilder("msiexec", "/i", apk.path).start()
        PcFiles.quit()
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
