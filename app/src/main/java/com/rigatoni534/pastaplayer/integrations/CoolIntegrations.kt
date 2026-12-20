package com.rigatoni534.pastaplayer.integrations

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.annotation.WorkerThread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Cool Integrations (protocol v1): Pastaboard's way for apps to talk to it. PastaPlayer tells the
 * keyboard which song is playing, so it can take on the song's colors (Song colors) and type the
 * song into a text field (Share Song).
 *
 * Pastaboard exports a content provider that declares [ActionHost]; we find it with
 * `queryIntentContentProviders` and call methods on it with `ContentResolver.call`. Android tells
 * Pastaboard which app is calling, and nothing we send is used until the user allows PastaPlayer in
 * Pastaboard (More → Experimental → Cool Integrations → Apps). The names here are the protocol's;
 * Pastaboard depends on each of them, so they never change.
 */
object CoolIntegrations {
    const val ActionHost = "com.rigatoni534.coolintegration.HOST"
    const val ActionManage = "com.rigatoni534.coolintegration.MANAGE"

    const val MethodHello = "hello"
    const val MethodNowPlaying = "now_playing"
    const val MethodClearNowPlaying = "clear_now_playing"

    // Reply keys.
    const val KeyProtocol = "protocol"
    const val KeyStatus = "status"
    const val KeyError = "error"
    const val KeyHost = "host"
    const val KeyHostVersion = "host_version"
    const val KeyFeatures = "features"
    const val KeySongColors = "song_colors"
    const val KeyShareSong = "share_song"

    // now_playing keys.
    const val KeyTitle = "title"
    const val KeyArtist = "artist"
    const val KeyAlbum = "album"
    const val KeyPlaying = "playing"
    const val KeyDurationMs = "duration_ms"
    const val KeyPositionMs = "position_ms"
    const val KeySeedColor = "seed_color"
    const val KeyPrimaryColor = "primary_color"
    const val KeySecondaryColor = "secondary_color"
    const val KeyBackgroundColor = "background_color"
    const val KeyAudioUri = "audio_uri"
    const val KeyAudioMime = "audio_mime"
    const val KeyAudioName = "audio_name"

    const val StatusAllowed = "allowed"
    const val StatusPending = "pending"
    const val StatusBlocked = "blocked"
    const val StatusError = "error"
    /** Ours, not the protocol's: the provider is there but the call failed (updating, or too old). */
    const val StatusUnreachable = "unreachable"

    private const val Tag = "CoolIntegrations"

    data class CoolHost(val packageName: String, val uri: Uri)

    /** What a host last told us. */
    data class HostStatus(
        val host: CoolHost,
        val status: String,
        val name: String = "Pastaboard",
        val version: String? = null,
        val features: List<String> = emptyList(),
        val songColors: Boolean = false,
        val shareSong: Boolean = false,
        val error: String? = null,
    ) {
        val needsAllowing: Boolean get() = status == StatusPending || status == StatusBlocked
        val allowed: Boolean get() = status == StatusAllowed
    }

    /** Every host found, with its latest reply (empty: Pastaboard isn't installed). Compose state. */
    var hosts by mutableStateOf<List<HostStatus>>(emptyList())
        private set

    /** True once we've looked for hosts at least once. */
    var checked by mutableStateOf(false)
        private set

    /** A host is waiting for the user to allow PastaPlayer (or they turned it off). */
    val needsAllowing: HostStatus? get() = hosts.firstOrNull { it.needsAllowing }

    @WorkerThread
    fun findHosts(context: Context): List<CoolHost> = try {
        context.packageManager.queryIntentContentProviders(Intent(ActionHost), 0)
            .mapNotNull { it.providerInfo }
            .filter { it.exported && it.authority != null }
            .map { CoolHost(it.packageName, Uri.parse("content://" + it.authority.substringBefore(';'))) }
            .distinctBy { it.uri }
    } catch (e: Exception) {
        Log.w(Tag, "Couldn't look for hosts", e)
        emptyList()
    }

    /** A cross-app call that may start Pastaboard's process: never on the main thread. Null: not there. */
    @WorkerThread
    fun call(context: Context, host: CoolHost, method: String, extras: Bundle? = null): Bundle? {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Log.e(Tag, "$method called on the main thread; skipped")
            return null
        }
        return try {
            context.contentResolver.call(host.uri, method, null, extras)
        } catch (e: Exception) {
            Log.i(Tag, "$method to ${host.packageName} failed: $e")
            null
        }
    }

    /** Reads a reply (or its absence) into a [HostStatus], logging anything odd. */
    fun read(host: CoolHost, method: String, reply: Bundle?): HostStatus {
        if (reply == null) return HostStatus(host, StatusUnreachable)
        val status = reply.getString(KeyStatus) ?: StatusError
        val protocol = reply.getInt(KeyProtocol, 0)
        if (status == StatusError) {
            Log.w(Tag, "$method to ${host.packageName}: error: ${reply.getString(KeyError)}")
        } else {
            Log.d(Tag, "$method to ${host.packageName}: $status (protocol $protocol)")
        }
        return HostStatus(
            host = host,
            status = status,
            name = reply.getString(KeyHost) ?: "Pastaboard",
            version = reply.getString(KeyHostVersion),
            features = reply.getStringArray(KeyFeatures)?.toList().orEmpty(),
            songColors = reply.getBoolean(KeySongColors, false),
            shareSong = reply.getBoolean(KeyShareSong, false),
            error = reply.getString(KeyError),
        )
    }

    /**
     * Updates what we know from a reply. An `error` reply keeps the last real status (the call was
     * wrong, the user's choice didn't change), but shows the error.
     */
    suspend fun record(found: List<CoolHost>, replies: Map<CoolHost, HostStatus>) = withContext(Dispatchers.Main) {
        val old = hosts.associateBy { it.host }
        hosts = found.map { h ->
            val new = replies[h] ?: old[h] ?: HostStatus(h, StatusUnreachable)
            val before = old[h]
            if (new.status == StatusError && before != null) before.copy(error = new.error) else new
        }
        checked = true
    }

    /** Says hello to every host, which lists PastaPlayer in Pastaboard the first time. */
    suspend fun hello(context: Context) = withContext(Dispatchers.IO) {
        val found = findHosts(context)
        val replies = found.associateWith { read(it, MethodHello, call(context, it, MethodHello)) }
        record(found, replies)
    }

    /** Forgets the song in every host, so keyboards go back to their own colors now. */
    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        for (h in findHosts(context)) call(context, h, MethodClearNowPlaying)
    }

    /** Calls that outlive whatever screen started them (a clear must still go out if the page closes). */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun helloLater(context: Context) {
        val app = context.applicationContext
        background.launch { hello(app) }
    }

    fun clearLater(context: Context) {
        val app = context.applicationContext
        background.launch { clear(app) }
    }

    /** How to call a host in PastaPlayer: Pastaboard Experimental is its own app. */
    fun displayName(s: HostStatus): String =
        if (s.host.packageName.endsWith(".experimental")) "${s.name} Experimental" else s.name

    /** Opens PastaPlayer's page in [host]'s Cool Integrations settings. */
    fun manage(context: Context, host: CoolHost) {
        try {
            context.startActivity(Intent(ActionManage).setPackage(host.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // An older Pastaboard without the page: open the app instead.
            context.packageManager.getLaunchIntentForPackage(host.packageName)
                ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
