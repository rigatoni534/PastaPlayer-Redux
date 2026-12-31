package com.rigatoni534.pastaplayer.sync

import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playlists.Favorite
import com.rigatoni534.pastaplayer.playlists.FavoriteStore
import com.rigatoni534.pastaplayer.playlists.Playlist
import com.rigatoni534.pastaplayer.playlists.PlaylistStore
import com.rigatoni534.pastaplayer.settings.SettingsStore
import com.rigatoni534.pastaplayer.settings.SyncedSetting
import com.rigatoni534.pastaplayer.stats.SuggestionStores
import com.rigatoni534.pastaplayer.stats.Play
import com.rigatoni534.pastaplayer.stats.PlayStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** What can be synced. */
enum class Shared(val label: String) {
    Playlists("Playlists"),
    Statistics("Statistics"),
    Settings("Settings"),
    Song("What's playing"),
}

/** Another device this one is paired with. It's known by its [id] and [key]; its addresses are only places to try. */
data class Peer(
    val id: String,
    val name: String,
    /** "phone", "pc" or "tv". */
    val kind: String,
    internal val key: String,
    /** Newest first, each with its port. */
    val addresses: List<String> = emptyList(),
    /** When everything was last the same on both, or 0. */
    val synced: Long = 0,
    /** How far through its statistics this device has got (see PlayStore), and it through this one's. */
    internal val seen: Long = 0,
    internal val had: Long = 0,
) {
    override fun toString() = "$name ($kind, $id)"
}

/** A song in another device's queue: what it is, and that device's own number for it. */
data class QueuedSong(val key: SongKey, val id: Long)

/** A song in another device's library, for browsing it from here. */
data class ThereSong(val id: Long, val key: SongKey, val albumArtist: String = "", val track: Int = 0)

/** What a device is playing. */
data class Playing(
    val song: QueuedSong,
    val positionMs: Long,
    val playing: Boolean,
    val shuffle: Boolean,
    val repeat: Int,
    /** What's in the queue, in the order it plays in, and where in it the song is. Only when asked for. */
    val queue: List<QueuedSong> = emptyList(),
    val at: Int = 0,
    // For sync groups (see Group): whether it's in one, holds the music, for how long, and who sounds (null: all).
    val group: Boolean = false,
    val holding: Boolean = false,
    val heldMs: Long = 0,
    val outputs: List<String>? = null,
    /** It's putting this song on Discord itself, so the others in the group needn't. */
    val discord: Boolean = false,
    /** It can be told to shuffle and repeat (older versions can't). */
    val modes: Boolean = false,
)

/** A file another device may have. */
class SharedFile(val length: Long, val open: () -> InputStream)

/** What a device has to share, and what's done with what comes in. Two of these make two devices, in a test. */
interface SyncData {
    val playlists: PlaylistStore
    /** Shared along with the playlists. */
    val favorites: FavoriteStore
    /** Songs to hear less, and suggestions turned down: shared the same way. */
    val suggestions: SuggestionStores
    val plays: PlayStore
    val settings: SettingsStore
    val wanted: Set<Shared>

    /** What's on here, with the queue or without. */
    suspend fun playing(queue: Boolean): Playing?
    /** Another device's asked for something: "pause", "play", "next", "previous", "seek", "shuffle", "repeat" or "take". False if it can't be done. */
    suspend fun control(from: Peer, action: String, ms: Long, playing: Playing?): Boolean
    /** A "song" or its "cover". */
    fun file(kind: String, id: Long): SharedFile?
    /** Every song here. */
    suspend fun library(): List<ThereSong> = emptyList()
    /** A song's lyrics, however they're written down here, or null. */
    suspend fun lyrics(id: Long): String?
    /** These came in, and are different now. */
    suspend fun changed(what: Set<Shared>)
}

/** Why something with another device didn't work, in words for the user. */
class SyncProblem(message: String, val unpaired: Boolean = false) : IOException(message)

/**
 * One device, as far as sync goes: who it is, which devices it's paired with, a small web server
 * for them and a client to ask them things. After pairing, everything between two devices is
 * encrypted with the key only they have; anything else gets no answer.
 */
class SyncNode(
    private val kind: String,
    defaultName: String,
    private val data: SyncData,
    load: String?,
    private val save: (String) -> Unit,
    private val ownPort: Int = SyncPort,
    private val addresses: () -> List<String> = ::ownAddresses,
    /** Off, it says nothing that older versions didn't: for testing against them. */
    private val extras: Boolean = true,
) {
    private val book = load?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** Made once. */
    val id: String = book?.optString("id")?.takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString()

    private val _name = MutableStateFlow(book?.optString("name")?.takeIf { it.isNotEmpty() } ?: defaultName)
    val name: StateFlow<String> = _name.asStateFlow()

    private val _peers = MutableStateFlow(
        book?.optJSONArray("peers").objects().map { p ->
            Peer(
                p.getString("id"), p.getString("name"), p.optString("kind"), p.getString("key"),
                p.optJSONArray("addresses").strings(), p.optLong("synced"), p.optLong("seen"), p.optLong("had"),
            )
        },
    )
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()
    fun peer(id: String): Peer? = _peers.value.firstOrNull { it.id == id }

    init {
        if (book == null) keep()
    }

    @Synchronized
    private fun keep() {
        val all = JSONArray()
        for (p in _peers.value) all.put(
            JSONObject().put("id", p.id).put("name", p.name).put("kind", p.kind).put("key", p.key)
                .put("addresses", JSONArray(p.addresses)).put("synced", p.synced).put("seen", p.seen).put("had", p.had),
        )
        save(JSONObject().put("id", id).put("name", _name.value).put("peers", all).toString())
    }

    fun rename(name: String) {
        _name.value = name.trim().take(60).ifEmpty { return }
        keep()
    }

    @Synchronized
    private fun change(id: String, how: (Peer) -> Peer) {
        val before = _peers.value
        val after = before.map { if (it.id == id) how(it) else it }
        if (after == before) return
        _peers.value = after
        keep()
    }

    @Synchronized
    private fun add(peer: Peer) {
        _peers.value = _peers.value.filter { it.id != peer.id } + peer
        routes.remove(peer.id)
        keep()
    }

    @Synchronized
    private fun drop(id: String) {
        _peers.value = _peers.value.filter { it.id != id }
        routes.remove(id)
        keep()
    }

    /** It was just at [address]: that's the first place to look next time. */
    private fun seenAt(id: String, address: String, others: List<String> = emptyList()) =
        change(id) { p -> p.copy(addresses = (listOf(address) + others + p.addresses).distinct().take(8)) }

    /** Someone who says they're paired device [id] is at [address]. Worth a try, no more. */
    fun hint(id: String, address: String) {
        val p = peer(id) ?: return
        // Behind the one that last worked, which stays in front.
        if (address !in p.addresses) change(id) { it.copy(addresses = (it.addresses.take(1) + address + it.addresses.drop(1)).take(8)) }
    }

    // ---- The server ----

    private var server: HttpServer? = null

    /** The port it listens on, or null when it doesn't. */
    val port: Int? get() = server?.port

    /** Changes now and then; what's asked is only good for the one it was asked in, and only once. */
    @Volatile private var session = Secrets.bytes(16).hex()
    private val used = HashSet<String>()

    @Synchronized
    fun start() {
        if (server != null) return
        server = HttpServer(limit = { h -> if (h["x-from"]?.let(::peer) != null) 16 * 1024 * 1024 else 4 * 1024 }, handle = ::answer).also { it.start(ownPort) }
    }

    @Synchronized
    fun stop() {
        server?.close()
        server = null
        closePairing()
    }

    /** True the first time only. */
    @Synchronized
    private fun fresh(nonce: String): Boolean {
        if (!used.add(nonce)) return false
        if (used.size > 5_000) {
            session = Secrets.bytes(16).hex()
            used.clear()
        }
        return true
    }

    private fun answer(r: HttpRequest): HttpReply {
        val parts = r.path.trim('/').split('/')
        return when {
            r.method == "GET" && r.path == "/hello" -> plain(hello())
            r.method == "POST" && r.path == "/pair/start" -> pairStart(JSONObject(String(r.body)))
            r.method == "POST" && r.path == "/pair/finish" -> pairFinish(r)
            r.method == "POST" && parts.size == 2 && parts[0] == "do" -> doAnswer(r, parts[1])
            r.method == "GET" && parts.size == 3 && parts[0] == "file" -> fileAnswer(r, parts[1], parts[2].toLongOrNull() ?: return HttpReply(404))
            else -> HttpReply(404)
        }
    }

    private fun plain(o: JSONObject, status: Int = 200) = HttpReply(status, o.toString().toByteArray())

    private fun hello() = JSONObject().put("app", "pastaplayer").put("v", 1).put("id", id).put("name", _name.value).put("kind", kind).put("session", session)

    private fun purpose(way: String, from: String, to: String, session: String, path: String) = "$way\n$from\n$to\n$session\n$path"

    private fun doAnswer(r: HttpRequest, what: String): HttpReply {
        val peer = r.headers["x-from"]?.let(::peer) ?: return HttpReply(401)
        val asked = r.headers["x-session"]
        val now = session
        if (asked != now) return plain(JSONObject().put("session", now), 409)
        val key = peer.key.unhex()
        val body = Secrets.open(key, purpose("ask", peer.id, id, now, r.path), r.body) ?: return HttpReply(401)
        val nonce = r.body.copyOf(Secrets.NonceSize).hex()
        if (!fresh(nonce)) return HttpReply(401)
        val said = JSONObject(String(body))
        // Only now is it sure who that was.
        said.optInt("port").takeIf { it in 1..65535 }?.let { port -> seenAt(peer.id, written(r.from, port)) }
        val reply = runBlocking { carryOut(peer, what, said) }
        return HttpReply(200, Secrets.seal(key, purpose("answer", id, peer.id, nonce, r.path), reply.toString().toByteArray()))
    }

    private suspend fun carryOut(peer: Peer, what: String, said: JSONObject): JSONObject = when (what) {
        "hi" -> JSONObject()
        "sync" -> turn.withLock {
            take(peer.id, said)
            payload(peer.id, said.optLong("after", 0L))
        }
        "playing" -> JSONObject().putOpt("playing", if (Shared.Song in data.wanted) data.playing(said.optBoolean("queue"))?.json() else null)
        "control" -> JSONObject().put("ok", Shared.Song in data.wanted && data.control(peer, said.optString("action"), said.optLong("ms"), said.optJSONObject("playing")?.let(::playingOf)))
        "lyrics" -> JSONObject().putOpt("lyrics", data.lyrics(said.optLong("id")))
        "library" -> JSONObject().put("songs", JSONArray().also { a ->
            if (Shared.Song in data.wanted) data.library().forEach { a.put(it.key.into(JSONObject().put("id", it.id).put("by", it.albumArtist).put("track", it.track))) }
        })
        "unpair" -> JSONObject().also { drop(peer.id) }
        else -> JSONObject()
    }

    private fun filePurpose(from: String, to: String, session: String, path: String, range: String, nonce: String) = "file\n$from\n$to\n$session\n$path\n$range\n$nonce"

    private fun fileAnswer(r: HttpRequest, kind: String, number: Long): HttpReply {
        val peer = r.headers["x-from"]?.let(::peer) ?: return HttpReply(401)
        val now = session
        if (r.headers["x-session"] != now) return plain(JSONObject().put("session", now), 409)
        val nonce = r.headers["x-nonce"].orEmpty()
        val range = r.headers["range"].orEmpty()
        val sign = r.headers["x-sign"]?.let { runCatching { it.unhex() }.getOrNull() } ?: return HttpReply(401)
        if (!Secrets.same(sign, Secrets.sign(peer.key.unhex(), filePurpose(peer.id, id, now, r.path, range, nonce))) || !fresh(nonce)) return HttpReply(401)
        val file = data.file(kind, number) ?: return HttpReply(404)
        val (from, to) = Regex("bytes=(\\d+)-(\\d*)").matchEntire(range)?.destructured?.let { (a, z) -> a.toLong() to (z.toLongOrNull() ?: (file.length - 1)).coerceAtMost(file.length - 1) }
            ?: (0L to file.length - 1)
        if (range.isNotEmpty() && (from >= file.length || to < from)) return HttpReply(416)
        val headers = if (range.isEmpty()) emptyMap() else mapOf("Content-Range" to "bytes $from-$to/${file.length}")
        return HttpReply(if (range.isEmpty()) 200 else 206, to - from + 1, headers) { out ->
            file.open().use { input ->
                var skip = from
                while (skip > 0) skip -= input.skip(skip).also { if (it <= 0) throw IOException("Can't get there") }
                val buffer = ByteArray(64 * 1024)
                var left = to - from + 1
                while (left > 0) {
                    val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    left -= n
                }
            }
        }
    }

    // ---- Pairing ----

    private class Attempt(val key: ByteArray, val id: String, val name: String, val kind: String, val port: Int)

    private val _code = MutableStateFlow<String?>(null)
    /** The code to type in on the other device, while one's showing. */
    val code: StateFlow<String?> = _code.asStateFlow()
    private var tries = 0
    private var codeUntil = 0L
    private var attempt: Pair<String, Attempt>? = null

    /** Shows a new code. It's good for a few minutes and a few tries. */
    @Synchronized
    fun openPairing(forMs: Long = 5 * 60_000L): String {
        tries = Tries
        codeUntil = System.nanoTime() / 1_000_000 + forMs
        attempt = null
        return Secrets.code().also { _code.value = it }
    }

    @Synchronized
    fun closePairing() {
        _code.value = null
        attempt = null
    }

    @Synchronized
    private fun pairStart(o: JSONObject): HttpReply {
        if (System.nanoTime() / 1_000_000 > codeUntil) closePairing()
        val code = _code.value ?: return HttpReply(403)
        val theirId = o.getString("id")
        if (theirId == id || theirId.length !in 8..64) return HttpReply(400)
        val mine = CodeExchange(code)
        val theirs = BigInteger(o.getString("public"), 16)
        val key = mine.key(theirs, theirId, id, theirs, mine.public) ?: return HttpReply(400)
        // One at a time, and each is good for a single try.
        val number = Secrets.bytes(16).hex()
        attempt = number to Attempt(key, theirId, o.optString("name").trim().take(60).ifEmpty { "Another device" }, o.optString("kind").take(10), o.optInt("port"))
        return plain(hello().put("public", mine.public.toString(16)).put("attempt", number))
    }

    @Synchronized
    private fun pairFinish(r: HttpRequest): HttpReply {
        val o = JSONObject(String(r.body))
        val a = attempt?.takeIf { _code.value != null && it.first == o.optString("attempt") }?.second ?: return HttpReply(403)
        attempt = null
        if (!Secrets.same(Secrets.sign(a.key, "asker"), o.getString("proof").unhex())) {
            if (--tries <= 0) closePairing()
            return plain(JSONObject().put("tries", tries), 403)
        }
        closePairing()
        add(Peer(a.id, a.name, a.kind, Secrets.sign(a.key, "keep").hex(), listOfNotNull(a.port.takeIf { it in 1..65535 }?.let { written(r.from, it) })))
        return plain(JSONObject().put("proof", Secrets.sign(a.key, "answerer").hex()))
    }

    /** Pairs with the device at [address], which is showing [code]. */
    suspend fun pair(address: String, code: String): Peer = withContext(Dispatchers.IO) {
        val to = addressOf(address) ?: throw SyncProblem("That isn't an address")
        val digits = code.filter { it.isDigit() }
        val mine = CodeExchange(digits)
        fun ask(path: String, o: JSONObject): Pair<Int, JSONObject> = try {
            httpAsk(to, "POST", path, body = o.toString().toByteArray(), connectMs = 5_000).use { it.status to (runCatching { JSONObject(String(it.bytes(64 * 1024))) }.getOrNull() ?: JSONObject()) }
        } catch (e: IOException) {
            throw SyncProblem("Nothing answers at $address. Both devices have to be on the same network, with sync on.")
        }
        val (status, first) = ask("/pair/start", JSONObject().put("id", id).put("name", _name.value).put("kind", kind).put("port", port ?: 0).put("public", mine.public.toString(16)))
        if (status == 403) throw SyncProblem("That device isn't showing a code")
        if (status != 200 || first.optString("app") != "pastaplayer") throw SyncProblem("That isn't PastaPlayer, or it's this very device")
        val theirId = first.getString("id")
        val theirs = runCatching { BigInteger(first.getString("public"), 16) }.getOrNull() ?: throw SyncProblem("That didn't work. Try again.")
        val key = mine.key(theirs, id, theirId, mine.public, theirs) ?: throw SyncProblem("That didn't work. Try again.")
        val (done, last) = ask("/pair/finish", JSONObject().put("attempt", first.getString("attempt")).put("proof", Secrets.sign(key, "asker").hex()))
        if (done != 200) throw SyncProblem(
            when (val left = last.optInt("tries", 0)) {
                0 -> "That's not the code. Show a new one and try again."
                1 -> "That's not the code. One more try."
                else -> "That's not the code. $left more tries."
            },
        )
        // They have to know the code too, or it's someone pretending.
        if (!Secrets.same(Secrets.sign(key, "answerer"), last.getString("proof").unhex())) throw SyncProblem("That device didn't know its own code, so it wasn't paired")
        Peer(theirId, first.optString("name").take(60).ifEmpty { "Another device" }, first.optString("kind"), Secrets.sign(key, "keep").hex(), listOf("${to.hostString.let { if (':' in it) "[$it]" else it }}:${to.port}")).also(::add)
    }

    /** Forgets a device, and tells it so if it's there to hear it. */
    suspend fun unpair(peer: Peer) {
        runCatching { ask(peer, "unpair") }
        drop(peer.id)
    }

    // ---- Asking other devices ----

    private class Route(val to: InetSocketAddress, @Volatile var session: String)

    /** Where each device answered last. */
    private val routes = ConcurrentHashMap<String, Route>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** This device has moved to another network: where the others answered before may not work from here. */
    fun moved() = routes.clear()

    /** Everywhere [peer] has ever been, all at once: the first place that proves it's that device is it. */
    private suspend fun find(peer: Peer): Route {
        val found = CompletableDeferred<Route>()
        val tries: List<Job> = (this.peer(peer.id) ?: peer).addresses.map { address ->
            scope.launch {
                runCatching {
                    val to = addressOf(address) ?: return@runCatching
                    val hi = httpAsk(to, "GET", "/hello").use { JSONObject(String(it.bytes(64 * 1024))) }
                    if (hi.optString("id") != peer.id) return@runCatching
                    val route = Route(to, hi.getString("session"))
                    askAt(route, peer, "hi", JSONObject())
                    found.complete(route)
                }.onFailure { if (it is SyncProblem && it.unpaired) found.completeExceptionally(it) }
            }
        }
        scope.launch {
            tries.forEach { it.join() }
            found.completeExceptionally(SyncProblem("Can't find ${peer.name} on this network"))
        }
        return found.await().also { route ->
            routes[peer.id] = route
            seenAt(peer.id, "${route.to.hostString.let { if (':' in it) "[$it]" else it }}:${route.to.port}")
        }
    }

    private fun askAt(route: Route, peer: Peer, what: String, say: JSONObject): JSONObject {
        val key = peer.key.unhex()
        val path = "/do/$what"
        port?.let { say.put("port", it) }
        val plain = say.toString().toByteArray()
        // A second time if its session just changed.
        repeat(2) {
            val session = route.session
            val body = Secrets.seal(key, purpose("ask", id, peer.id, session, path), plain)
            httpAsk(route.to, "POST", path, mapOf("X-From" to id, "X-Session" to session), body).use { a ->
                when (a.status) {
                    200 -> {
                        val nonce = body.copyOf(Secrets.NonceSize).hex()
                        val said = Secrets.open(key, purpose("answer", peer.id, id, nonce, path), a.bytes()) ?: throw IOException("Not from ${peer.name}")
                        return JSONObject(String(said))
                    }
                    409 -> route.session = JSONObject(String(a.bytes(4096))).getString("session")
                    401 -> throw SyncProblem("${peer.name} isn't paired with this device any more", unpaired = true)
                    else -> throw IOException("${peer.name} said ${a.status}")
                }
            }
        }
        throw IOException("${peer.name} keeps changing its session")
    }

    private suspend fun ask(peer: Peer, what: String, say: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        val known = routes[peer.id]
        try {
            if (known != null) return@withContext askAt(known, peer, what, say)
        } catch (e: IOException) {
            // It may have moved.
            routes.remove(peer.id, known)
            // It may have heard this and only its answer got lost: asked again, it could skip two songs.
            if (what == "control" && e !is NotSent && e !is SyncProblem) throw SyncProblem("Lost ${peer.name} on the way")
        }
        try {
            askAt(find(peer), peer, what, say)
        } catch (e: SyncProblem) {
            throw e
        } catch (e: Exception) {
            throw SyncProblem("Lost ${peer.name} on the way")
        }
    }

    suspend fun playing(peer: Peer, queue: Boolean = false): Playing? = ask(peer, "playing", JSONObject().put("queue", queue)).optJSONObject("playing")?.let(::playingOf)

    suspend fun control(peer: Peer, action: String, ms: Long = 0, playing: Playing? = null): Boolean =
        ask(peer, "control", JSONObject().put("action", action).put("ms", ms).putOpt("playing", playing?.json())).optBoolean("ok")

    suspend fun lyrics(peer: Peer, song: Long): String? = ask(peer, "lyrics", JSONObject().put("id", song)).optString("lyrics").ifEmpty { null }

    /** The songs on [peer]; none if it's an older version, or keeps what's playing to itself. */
    suspend fun library(peer: Peer): List<ThereSong> =
        ask(peer, "library").optJSONArray("songs").objects().map { ThereSong(it.getLong("id"), keyOf(it), it.optString("by"), it.optInt("track")) }

    /** Part of a [peer]'s file, from byte [from] on. Close it when done. Blocks. */
    internal fun file(peer: Peer, kind: String, number: Long, from: Long = 0): HttpAnswer {
        val known = routes[peer.id]
        if (known != null) try {
            return file(known, peer, kind, number, from)
        } catch (_: IOException) {
            // It may have moved, or only the connection broke: look for it and ask once more.
            routes.remove(peer.id, known)
        }
        return file(runBlocking { find(peer) }, peer, kind, number, from)
    }

    private fun file(route: Route, peer: Peer, kind: String, number: Long, from: Long): HttpAnswer {
        val path = "/file/$kind/$number"
        val range = if (from > 0) "bytes=$from-" else ""
        repeat(2) {
            val session = route.session
            val nonce = Secrets.bytes(12).hex()
            val headers = buildMap {
                put("X-From", id)
                put("X-Session", session)
                put("X-Nonce", nonce)
                put("X-Sign", Secrets.sign(peer.key.unhex(), filePurpose(id, peer.id, session, path, range, nonce)).hex())
                if (range.isNotEmpty()) put("Range", range)
            }
            val a = try {
                httpAsk(route.to, "GET", path, headers)
            } catch (e: IOException) {
                routes.remove(peer.id, route)
                throw e
            }
            if (a.status != 409) return a
            a.use { route.session = JSONObject(String(it.bytes(4096))).getString("session") }
        }
        throw IOException("${peer.name} keeps changing its session")
    }

    // ---- Syncing ----

    /** One set of changes at a time. Never held while waiting for another device. */
    private val turn = Mutex()

    /** Makes everything the same here and on [peer]. */
    suspend fun sync(peer: Peer) {
        // Long histories go in pieces.
        for (round in 0 until 1_000) {
            val say = turn.withLock { payload(peer.id, peer(peer.id)?.had ?: throw SyncProblem("${peer.name} isn't paired with this device any more", unpaired = true)) }
            val said = ask(peer(peer.id) ?: peer, "sync", say)
            turn.withLock { take(peer.id, said) }
            if (!say.optBoolean("more") && !said.optBoolean("more")) break
        }
        change(peer.id) { it.copy(synced = System.currentTimeMillis()) }
    }

    /** What each paired device last said it has, as a fingerprint of each list: the same as here needn't be sent. */
    private val theyHave = ConcurrentHashMap<String, Map<String, String>>()

    /** What this device has: its statistics after number [from], and whichever of the rest the other one hasn't got. */
    internal suspend fun payload(peerId: String, from: Long): JSONObject = withContext(Dispatchers.IO) {
        val o = JSONObject().put("name", _name.value).put("addresses", JSONArray(port?.let { p -> addresses().map { "$it:$p" } } ?: emptyList<String>()))
        val wanted = data.wanted
        if (Shared.Statistics in wanted) {
            // Further than there is to go: this device's statistics are new, so all of them.
            val page = data.plays.since(if (from > data.plays.last) 0 else from)
            o.put("plays", JSONArray().also { a -> page.plays.forEach { a.put(it.json(id)) } })
            o.put("upTo", page.upTo).put("more", page.more).put("cleared", data.plays.cleared).put("after", peer(peerId)?.seen ?: 0L)
        }
        val have = JSONObject()
        fun <T> whole(name: String, list: List<T>, print: (T) -> String, json: (T) -> JSONObject) {
            val mine = fingerprint(list.map(print))
            have.put(name, mine)
            if (!extras || theyHave[peerId]?.get(name) != mine) o.put(name, JSONArray().also { a -> list.forEach { a.put(json(it)) } })
        }
        if (Shared.Playlists in wanted) {
            whole("playlists", data.playlists.all(), { it.toString() }, { it.json() })
            whole("favorites", data.favorites.all(), { it.toString() }, { it.json() })
            for ((name, store) in data.suggestions.all) whole(name, store.all(), { it.toString() }, { it.json() })
        }
        if (Shared.Settings in wanted) whole("settings", data.settings.synced().filter { it.changed > 0 }, { it.toString() }, { it.json() })
        if (extras) o.put("have", have)
        o
    }

    /** The same for the same things, in whatever order they come. */
    private fun fingerprint(all: List<String>) = Secrets.hash(*all.sorted().map { it.toByteArray() }.toTypedArray()).hex()

    internal suspend fun take(peerId: String, o: JSONObject) = withContext(Dispatchers.IO) {
        val wanted = data.wanted
        val have = o.optJSONObject("have")
        if (have == null) theyHave.remove(peerId) else theyHave[peerId] = have.keys().asSequence().associateWith { have.optString(it) }
        val news = HashSet<Shared>()
        if (Shared.Statistics in wanted && o.has("plays")) {
            if (data.plays.merge(o.getJSONArray("plays").objects().map { playOf(it, id) }, o.optLong("cleared"))) news += Shared.Statistics
            change(peerId) { it.copy(seen = o.getLong("upTo"), had = o.optLong("after")) }
        }
        if (Shared.Playlists in wanted && o.has("playlists") && data.playlists.merge(o.getJSONArray("playlists").objects().map(::playlistOf))) news += Shared.Playlists
        // (Devices on an older version don't send any.)
        if (Shared.Playlists in wanted && o.has("favorites") && data.favorites.merge(o.getJSONArray("favorites").objects().map(::favoriteOf))) news += Shared.Playlists
        if (Shared.Playlists in wanted) for ((name, store) in data.suggestions.all) {
            if (o.has(name) && store.merge(o.getJSONArray(name).objects().map(::favoriteOf))) news += Shared.Playlists
        }
        if (Shared.Settings in wanted && o.has("settings") && data.settings.merge(o.getJSONArray("settings").objects().map(::settingOf))) news += Shared.Settings
        change(peerId) { p ->
            // The one that last worked, then what it says it has now: old ones drop off the end.
            val said = o.optJSONArray("addresses").strings().take(8)
            p.copy(name = o.optString("name").trim().take(60).ifEmpty { p.name }, addresses = (p.addresses.take(1) + said + p.addresses).distinct().take(8))
        }
        if (news.isNotEmpty()) data.changed(news)
    }

    fun close() {
        stop()
        scope.cancel()
    }

    private companion object {
        const val Tries = 5
    }
}

// ---- As text ----

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

private fun SongKey.into(o: JSONObject) = o.put("title", title).put("artist", artist).put("album", album).put("ms", durationMs)
private fun keyOf(o: JSONObject) = SongKey(o.getString("title"), o.getString("artist"), o.getString("album"), o.getLong("ms"))

private fun Playlist.json() = JSONObject().put("id", id).put("name", name).put("changed", changed).put("deleted", deleted)
    .put("songs", JSONArray().also { a -> songs.forEach { a.put(it.into(JSONObject())) } })

private fun playlistOf(o: JSONObject) = Playlist(o.getString("id"), o.getString("name"), o.getJSONArray("songs").objects().map(::keyOf).distinct(), o.getLong("changed"), o.getBoolean("deleted"))

private fun Favorite.json() = song.into(JSONObject()).put("on", on).put("changed", changed)

private fun favoriteOf(o: JSONObject) = Favorite(keyOf(o), o.getBoolean("on"), o.getLong("changed"))

private fun Play.json(self: String) = JSONObject().put("id", uid).put("device", device.ifEmpty { self }).put("title", title).put("artist", artist)
    .put("at", atMs).put("listened", listenedMs).put("played", played).put("skipped", skipped).put("changed", changed)
    // Older versions neither say nor mind.
    .apply { if (picked) put("picked", true) }

private fun playOf(o: JSONObject, self: String) = Play(
    o.getString("id"), o.getString("device").let { if (it == self) "" else it }, o.getString("title"), o.getString("artist"),
    o.getLong("at"), o.getLong("listened"), o.getBoolean("played"), o.getBoolean("skipped"), o.getLong("changed"), o.optBoolean("picked"),
)

private fun SyncedSetting.json() = JSONObject().put("name", name).put("changed", changed)
    // By way of its text, or 0.1 comes out as 0.10000000149.
    .put("value", when (val v = value) { null -> JSONObject.NULL; is Float -> v.toString().toDouble(); else -> v })

private fun settingOf(o: JSONObject) = SyncedSetting(o.getString("name"), o.opt("value").takeIf { it != JSONObject.NULL }, o.getLong("changed"))

private fun QueuedSong.json() = key.into(JSONObject().put("id", id))
private fun queuedOf(o: JSONObject) = QueuedSong(keyOf(o), o.optLong("id", -1L))

private fun Playing.json() = JSONObject().put("song", song.json()).put("position", positionMs).put("playing", playing).put("shuffle", shuffle).put("repeat", repeat)
    .put("queue", JSONArray().also { a -> queue.forEach { a.put(it.json()) } }).put("at", at)
    .put("group", group).put("holding", holding).put("held", heldMs).putOpt("outputs", outputs?.let { ids -> JSONArray().also { a -> ids.forEach { a.put(it) } } })
    .apply {
        if (discord) put("discord", true)
        if (modes) put("modes", true)
    }

private fun playingOf(o: JSONObject) = Playing(
    queuedOf(o.getJSONObject("song")), o.getLong("position"), o.getBoolean("playing"), o.optBoolean("shuffle"), o.optInt("repeat"),
    o.optJSONArray("queue").objects().map(::queuedOf), o.optInt("at"),
    o.optBoolean("group"), o.optBoolean("holding"), o.optLong("held"), o.optJSONArray("outputs")?.strings(), o.optBoolean("discord"), o.optBoolean("modes"),
)
