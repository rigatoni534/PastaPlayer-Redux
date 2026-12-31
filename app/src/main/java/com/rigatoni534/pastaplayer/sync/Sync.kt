package com.rigatoni534.pastaplayer.sync

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.integrations.Discord
import com.rigatoni534.pastaplayer.integrations.DiscordDoor
import com.rigatoni534.pastaplayer.lyrics.LyricsRepository
import com.rigatoni534.pastaplayer.music.FullCover
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playback.LivePlayer
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.stats.HearLess
import com.rigatoni534.pastaplayer.stats.ListeningStats
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/** How things are with a paired device right now. */
data class Around(
    val here: Boolean = false,
    /** What went wrong last, for the user. */
    val problem: String? = null,
    val playing: Playing? = null,
    /** When [playing] was heard ([SystemClock.elapsedRealtime]). */
    val heardAt: Long = 0,
) {
    /** Where its song is by now. */
    fun positionMs(): Long = playing?.let { p ->
        val on = if (p.playing) SystemClock.elapsedRealtime() - heardAt else 0L
        (p.positionMs + on).coerceAtMost(p.song.key.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)
    } ?: 0L
}

/**
 * Sync, for the app: off by default, and off means no server and nothing sent. While it's on, the
 * server runs as long as somebody [hold]s it: on the phone that's the app being open or music
 * playing (with both off, it syncs the next time), on the PC the app itself.
 * Everything here is for the main thread.
 */
object Sync {
    /** The user wants it. Compose state, like the rest. */
    var on by mutableStateOf(false)
        private set
    var wanted by mutableStateOf(Shared.entries.toSet())
        private set
    /** Devices on this network that aren't paired yet. */
    val nearby = mutableStateMapOf<String, Found>()
    /** Paired devices, by id. */
    val around = mutableStateMapOf<String, Around>()
    /** Why the server isn't running although it should be. */
    var trouble by mutableStateOf<String?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: Context
    private val holders = HashSet<String>()
    private var work: Job? by mutableStateOf(null)
    /** The server is up. */
    val running: Boolean get() = work != null
    private val nudges = Channel<Unit>(Channel.CONFLATED)
    private val prefs by lazy { app.getSharedPreferences("sync", Context.MODE_PRIVATE) }

    /** This device. Only there once the app has started. */
    val node: SyncNode by lazy {
        SyncNode(Nearby.kind(app), Nearby.name(app), AppData, prefs.getString("book", null), save = { prefs.edit().putString("book", it).apply() })
    }

    private var ready by mutableStateOf(false)

    /** Reads what was picked last time. */
    fun prepare(context: Context) {
        if (ready) return
        app = context.applicationContext
        on = prefs.getBoolean("on", false)
        prefs.getString("wanted", null)?.let { w -> wanted = w.split(',').mapNotNull { n -> Shared.entries.firstOrNull { it.name == n } }.toSet() }
        Group.prepare(prefs)
        ready = true
    }

    fun hold(context: Context, who: String) {
        prepare(context)
        leaving.remove(who)?.cancel()
        holders += who
        update()
    }

    private val leaving = HashMap<String, Job>()

    /** Not right away: what was just changed still gets sent, and a quick look at another app doesn't stop anything. */
    fun release(who: String) {
        if (who !in holders) return
        leaving.remove(who)?.cancel()
        leaving[who] = scope.launch {
            delay(20_000)
            holders -= who
            update()
        }
    }

    fun turn(on: Boolean) {
        this.on = on
        prefs.edit().putBoolean("on", on).apply()
        update()
    }

    fun want(what: Shared, yes: Boolean) {
        wanted = if (yes) wanted + what else wanted - what
        prefs.edit().putString("wanted", wanted.joinToString(",") { it.name }).apply()
        if (yes) nudge()
    }

    fun rename(name: String) {
        node.rename(name)
        if (running) announce()
    }

    /** Something changed here: other devices should hear about it soon. */
    fun nudge() {
        nudges.trySend(Unit)
    }

    /** Starts or stops, whichever things call for. */
    fun update() {
        val should = on && holders.isNotEmpty() && Nearby.allowed(app)
        if (should == running) return
        if (!should) {
            work?.cancel()
            work = null
            Nearby.stop()
            nearby.clear()
            around.clear()
            scope.launch(Dispatchers.IO) { if (!running) node.stop() }
            return
        }
        work = scope.launch {
            trouble = withContext(Dispatchers.IO) { runCatching { node.start() }.exceptionOrNull() }?.let { "Couldn't start: ${it.message}" }
            if (trouble != null) return@launch
            announce()
            launch { watchPeers() }
            launch { Group.run() }
            launch { watchNetwork() }
            launch { GroupNotice.watch(app) }
            // Things often change several at a time.
            while (true) {
                nudges.receive()
                delay(1_500)
                for (p in node.peers.value) launch { syncWith(p.id) }
            }
        }
    }

    private fun announce() {
        val port = node.port ?: return
        Nearby.start(app, node.id, node.name.value, Nearby.kind(app), port) { f ->
            scope.launch {
                if (!running || f.id == node.id) return@launch
                if (node.peer(f.id) == null) nearby[f.id] = f
                else {
                    withContext(Dispatchers.IO) { node.hint(f.id, f.address) }
                    if (around[f.id]?.here != true) syncWith(f.id)
                }
            }
        }
    }

    /** Another Wi-Fi, or a new address: announce again and try everyone right away, not in a minute. */
    private suspend fun watchNetwork() {
        var last = withContext(Dispatchers.IO) { ownAddresses() }
        var looked = SystemClock.elapsedRealtime()
        while (true) {
            delay(10_000)
            val now = withContext(Dispatchers.IO) { ownAddresses() }
            // Looking for devices can stall by itself: start over now and then while one's missing.
            val stale = SystemClock.elapsedRealtime() - looked > 5 * 60_000L && node.peers.value.any { around[it.id]?.here != true }
            if (now != last) node.moved()
            if (now != last || stale) {
                looked = SystemClock.elapsedRealtime()
                announce()
            }
            if (now != last) wake.values.forEach { it.trySend(Unit) }
            last = now
        }
    }

    /** Cuts short the wait before the next try with a device. */
    private val wake = HashMap<String, Channel<Unit>>()

    /** Looks after each paired device for as long as it's paired. */
    private suspend fun watchPeers() = coroutineScope {
        val jobs = HashMap<String, Job>()
        node.peers.collectLatestIds { ids ->
            (jobs.keys - ids).forEach { jobs.remove(it)?.cancel(); around.remove(it); wake.remove(it); misses.remove(it) }
            for (id in ids - jobs.keys) {
                nearby.remove(id)
                jobs[id] = this@coroutineScope.launch {
                    val woken = Channel<Unit>(Channel.CONFLATED).also { wake[id] = it }
                    launch {
                        var failed = 0
                        while (true) {
                            failed = if (syncWith(id)) 0 else failed + 1
                            if (withTimeoutOrNull(retryMs(failed)) { woken.receive() } != null) failed = 0
                        }
                    }
                    while (true) {
                        // Only while someone's looking.
                        if (lookers > 0 && Shared.Song in wanted && around[id]?.here == true) listen(id)
                        delay(listenMs(id))
                    }
                }
            }
        }
    }

    /** How often to ask a device what's playing. */
    private fun listenMs(id: String): Long = when {
        Device.isTv -> 1_000
        !Group.on -> 4_000
        // Only the phone's notification is watching, and nothing sounds here: easy on the battery.
        lookers == 1 && !Device.isPc && !Group.sounds -> if (id == Group.host) 2_000 else 8_000
        else -> 1_000
    }

    private suspend fun kotlinx.coroutines.flow.StateFlow<List<Peer>>.collectLatestIds(use: (Set<String>) -> Unit) {
        var last: Set<String>? = null
        collectLatest { peers ->
            val ids = peers.mapTo(LinkedHashSet()) { it.id }
            if (ids != last) {
                last = ids
                use(ids)
            }
        }
    }

    /** The syncs under way, and how each goes. */
    private val busy = HashMap<String, CompletableDeferred<Boolean>>()
    /** Asked for while a sync was under way, which may have been too late to be in it. */
    private val again = HashSet<String>()

    /** False if it didn't work. */
    suspend fun syncWith(id: String): Boolean {
        val peer = node.peer(id) ?: return true
        busy[id]?.let {
            again += id
            return it.await()
        }
        val done = CompletableDeferred<Boolean>().also { busy[id] = it }
        var worked = false
        try {
            do {
                again -= id
                node.sync(node.peer(id) ?: peer)
            } while (id in again)
            worked = true
            misses.remove(id)
            around[id] = (around[id] ?: Around()).copy(here = true, problem = null)
        } catch (e: SyncProblem) {
            around[id] = Around(problem = e.message)
        } catch (e: java.io.IOException) {
            around[id] = Around(problem = "Lost ${peer.name} on the way")
        } catch (e: org.json.JSONException) {
            Log.w("Sync", "Didn't understand ${peer.name}", e)
            around[id] = Around(problem = "${peer.name} has another version of PastaPlayer. Update both.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Anything else would take the whole app down.
            Log.w("Sync", "Syncing with ${peer.name} failed", e)
            around[id] = Around(problem = "Couldn't sync with ${peer.name}")
        } finally {
            busy -= id
            again -= id
            done.complete(worked)
        }
        if (lookers > 0) listen(id)
        return worked
    }

    /** How many times in a row each device hasn't answered. */
    private val misses = HashMap<String, Int>()

    /** One lost answer is nothing on Wi-Fi. A few in a row and it's gone, and tried again soon. */
    private fun missed(id: String, e: IOException) {
        val n = (misses[id] ?: 0) + 1
        misses[id] = n
        if (n < 3 && (e as? SyncProblem)?.unpaired != true) return
        misses.remove(id)
        around[id] = Around(problem = e.message)
        wake[id]?.trySend(Unit)
    }

    private suspend fun listen(id: String) {
        val peer = node.peer(id) ?: return
        if (around[id]?.here != true) return
        try {
            val asked = SystemClock.elapsedRealtime()
            val playing = node.playing(peer)
            // It was so about halfway between asking and hearing.
            misses.remove(id)
            around[id] = Around(here = true, playing = playing, heardAt = (asked + SystemClock.elapsedRealtime()) / 2)
        } catch (e: IOException) {
            missed(id, e)
        }
    }

    // ---- What's playing where ----

    private var lookers by mutableIntStateOf(0)

    /** While this is on screen, [around] knows what's playing. */
    @Composable
    fun Look() = DisposableEffect(Unit) {
        startLooking()
        onDispose { stopLooking() }
    }

    /** The same without a screen, until [stopLooking]. */
    fun startLooking() {
        lookers++
        if (lookers == 1) for (id in around.keys.toList()) scope.launch { listen(id) }
    }

    fun stopLooking() {
        lookers--
    }

    /** Asks for something on another device, and shows what came of it. */
    fun control(peer: Peer, action: String, ms: Long = 0) {
        scope.launch { controlNow(peer, action, ms) }
    }

    suspend fun controlNow(peer: Peer, action: String, ms: Long = 0) {
        try {
            node.control(peer, action, ms)
            listen(peer.id)
        } catch (e: IOException) {
            missed(peer.id, e)
        }
    }

    /** Goes on here with what's playing on [peer], and pauses it there. Returns what's wrong, or null. */
    suspend fun carryOnHere(peer: Peer): String? = try {
        val there = node.playing(peer, queue = true)
        when {
            there == null -> "Nothing's playing there any more"
            !play(peer, there) -> "\"${there.song.key.title}\" isn't on this ${Device.name}"
            else -> {
                if (there.playing) node.control(peer, "pause")
                listen(peer.id)
                null
            }
        }
    } catch (e: java.io.IOException) {
        e.message
    }

    /** Goes on with what's playing here on [peer]. Returns what's wrong, or null. */
    suspend fun carryOnThere(peer: Peer): String? = try {
        val mine = AppData.playing(queue = true)
        when {
            mine == null -> "Nothing's playing"
            !node.control(peer, "take", playing = mine) -> "\"${mine.song.key.title}\" isn't on ${peer.name}"
            else -> {
                LivePlayer.now?.pause()
                listen(peer.id)
                null
            }
        }
    } catch (e: java.io.IOException) {
        e.message
    }

    /** Puts on what [peer] had on, as far as it's on this device too. False if the song itself isn't. */
    private suspend fun play(peer: Peer, p: Playing): Boolean {
        val (items, at) = itemsOf(peer, p) ?: return false
        // The queue comes in the order it was playing in, so shuffling it again would only mix it up.
        PlayerController.playItems(items, at, p.positionMs, p.repeat, p.playing)
        return true
    }

    /**
     * [p]'s queue as songs this device can play, and where in it the current one is; null if that one
     * can't be. With [stream], songs that aren't here are played from [peer].
     */
    internal suspend fun itemsOf(peer: Peer, p: Playing, stream: Boolean = false): Pair<List<MediaItem>, Int>? {
        val library = MusicLibrary.state.value as? LibraryState.Ready
        val all = p.queue.ifEmpty { listOf(p.song) }
        val at = if (p.queue.isEmpty()) 0 else p.at.coerceIn(all.indices)
        val items = withContext(Dispatchers.Default) { all.map { q -> library?.song(q.key)?.let(PlayerController::itemOf) ?: RemoteSongs.item(peer, q, stream) } }
        if (items[at] == null) return null
        return items.filterNotNull() to items.take(at).count { it != null }
    }

    // ---- Playing somewhere else from here ----

    private val _lending = MutableStateFlow(false)
    /**
     * Another device (the TV) is playing songs that are on this one, so this one has to stay
     * reachable, closed or not. Until ten minutes after the last of it was fetched.
     */
    val lending: StateFlow<Boolean> = _lending.asStateFlow()
    @Volatile private var lentAt = 0L

    private fun lent() {
        lentAt = SystemClock.elapsedRealtime()
        if (_lending.value) return
        scope.launch(Dispatchers.Main) {
            if (_lending.value) return@launch
            _lending.value = true
            hold(app, "lending")
            while (SystemClock.elapsedRealtime() - lentAt < 10 * 60_000L) delay(30_000)
            _lending.value = false
            release("lending")
        }
    }

    /** A file on its way to another device. */
    private class Lent(file: InputStream) : FilterInputStream(file) {
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { lent() }
    }

    // ---- What this device shares ----

    private object AppData : SyncData {
        override val playlists get() = Playlists.store(app)
        override val favorites get() = Favorites.store(app)
        override val suggestions get() = HearLess.stores(app)
        override val plays get() = ListeningStats.store(app)
        override val settings get() = SettingsRepository.store(app)
        override val wanted get() = Sync.wanted

        override suspend fun playing(queue: Boolean): Playing? = withContext(Dispatchers.Main) {
            val p = LivePlayer.now ?: return@withContext null
            val item = p.currentMediaItem ?: return@withContext null
            val order = if (queue) window(p) else emptyList()
            Playing(
                queued(item, p.duration.takeIf { it != C.TIME_UNSET && it > 0 }), p.currentPosition, p.isPlaying, p.shuffleModeEnabled, p.repeatMode,
                order.map { queued(p.getMediaItemAt(it)) }, order.indexOf(p.currentMediaItemIndex).coerceAtLeast(0),
                Group.on, Group.holding, Group.heldMs(), Group.outputs?.toList(),
                DiscordDoor.isThere && Discord.sharing,
                modes = true,
            )
        }

        /** The queue in the order it plays in: up to 100 songs from before this one, and 900 after. */
        private fun window(p: Player): List<Int> {
            val t = p.currentTimeline
            val here = p.currentMediaItemIndex
            fun walk(limit: Int, step: (Int) -> Int) = generateSequence(step(here)) { step(it) }.takeWhile { it != C.INDEX_UNSET }.take(limit).toList()
            return walk(100) { t.getPreviousWindowIndex(it, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled) }.reversed() + here +
                walk(900) { t.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled) }
        }

        private fun queued(item: MediaItem, length: Long? = null): QueuedSong {
            val m = item.mediaMetadata
            val key = SongKey(m.title?.toString().orEmpty(), PlayerController.artistTag(item), m.albumTitle?.toString().orEmpty(), m.durationMs ?: length ?: 0L)
            return QueuedSong(key, item.mediaId.toLongOrNull() ?: -1L)
        }

        override suspend fun control(from: Peer, action: String, ms: Long, playing: Playing?): Boolean = withContext(Dispatchers.Main) {
            if (action == "take") return@withContext playing != null && play(from, playing)
            if (action.startsWith("outputs:")) {
                Group.chosen(action.removePrefix("outputs:"))
                return@withContext true
            }
            val p = LivePlayer.now ?: return@withContext false
            // Songs picked from the queue elsewhere, by how many on from this one they are, in the order it's playing in.
            fun ahead(n: Int?): Int {
                var at = p.currentMediaItemIndex
                repeat(n ?: return C.INDEX_UNSET) {
                    if (at != C.INDEX_UNSET) at = p.currentTimeline.getNextWindowIndex(at, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
                }
                return at
            }
            // "before:3:2": the third one on is to play just before the second.
            if (action.startsWith("before:")) {
                val (from, to) = action.removePrefix("before:").split(':').takeIf { it.size == 2 }?.map { ahead(it.toIntOrNull()) } ?: return@withContext false
                if (from == C.INDEX_UNSET || to == C.INDEX_UNSET) return@withContext false
                PlayerController.playBefore(from, to)
                return@withContext true
            }
            if (action.startsWith("jump:")) {
                val at = ahead(action.removePrefix("jump:").toIntOrNull())
                if (at == C.INDEX_UNSET) return@withContext false
                p.seekToDefaultPosition(at)
                p.play()
                return@withContext true
            }
            when (action) {
                "pause" -> p.pause()
                "play" -> p.play()
                "next" -> p.seekToNext()
                "previous" -> p.seekToPrevious()
                "seek" -> p.seekTo(ms.coerceAtLeast(0))
                // What it's to be, not a flip: asked twice, it stays.
                "shuffle" -> p.shuffleModeEnabled = ms != 0L
                "repeat" -> p.repeatMode = ms.toInt().takeIf { it == Player.REPEAT_MODE_ONE || it == Player.REPEAT_MODE_ALL } ?: Player.REPEAT_MODE_OFF
                else -> return@withContext false
            }
            true
        }

        private fun song(id: Long): Song? = (MusicLibrary.state.value as? LibraryState.Ready)?.song(id)

        override suspend fun library(): List<ThereSong> {
            // Someone's picking a song from here: stay reachable, or it can't be played once this app's left.
            // Asked for now, while the app is most likely still on screen.
            lent()
            withContext(Dispatchers.Main) { LendingService.start(app) }
            return (MusicLibrary.state.value as? LibraryState.Ready)?.songs.orEmpty()
                .map { ThereSong(it.id, SongKey(it.title, it.artist, it.album, it.durationMs), it.albumArtist, it.track + it.disc * 1_000) }
        }

        // Only songs in the library, by their number: nothing else on the device can be asked for.
        override fun file(kind: String, id: Long): SharedFile? {
            val song = song(id) ?: return null
            if (kind == "cover") {
                val bytes = runCatching { FullCover(song.id, song.artUri).bytes(app) }.getOrNull() ?: return null
                return SharedFile(bytes.size.toLong()) { bytes.inputStream() }
            }
            if (kind != "song") return null
            val length = runCatching { app.contentResolver.openFileDescriptor(song.uri, "r")?.use { it.statSize } }.getOrNull()?.takeIf { it > 0 } ?: return null
            return SharedFile(length) {
                Lent(ParcelFileDescriptor.AutoCloseInputStream(app.contentResolver.openFileDescriptor(song.uri, "r") ?: throw IOException("The file is gone")))
            }
        }

        override suspend fun lyrics(id: Long): String? = song(id)?.let { LyricsRepository.asText(app, it) }

        override suspend fun changed(what: Set<Shared>) {
            if (Shared.Playlists in what) {
                Playlists.load(app)
                Favorites.load(app)
                HearLess.load(app)
            }
            if (Shared.Statistics in what) ListeningStats.changed()
            // Pass it on: the device it came from has it, but another may only hear it from here.
            nudge()
        }
    }
}

/** How long to wait before trying a device again, after [failed] tries in a row: soon at first, then less and less often. */
internal fun retryMs(failed: Int): Long = if (failed == 0) 60_000L else (1_000L shl failed.coerceAtMost(6)).coerceAtMost(60_000L)
