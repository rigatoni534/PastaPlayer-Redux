package com.rigatoni534.pastaplayer.sync

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playlists.FavoriteStore
import com.rigatoni534.pastaplayer.playlists.PlaylistStore
import com.rigatoni534.pastaplayer.settings.SettingsStore
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.stats.PlayStore
import com.rigatoni534.pastaplayer.stats.SuggestionStores
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Two devices, on one computer, talking over real sockets. */
class SyncTest {
    @get:Rule val folder = TemporaryFolder()
    private val open = ArrayList<SyncNode>()

    private inner class Data : SyncData {
        override val playlists = PlaylistStore(Context.app, "${UUID.randomUUID()}.db")
        override val favorites = FavoriteStore(Context.app, "${UUID.randomUUID()}.db")
        override val suggestions = SuggestionStores(Context.app, "${UUID.randomUUID()}-")
        override val plays = PlayStore(Context.app, "${UUID.randomUUID()}.db")
        override val settings = SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "${UUID.randomUUID()}.preferences_pb") })
        override var wanted = Shared.entries.toSet()
        val controls = CopyOnWriteArrayList<String>()
        val news = CopyOnWriteArrayList<Set<Shared>>()
        val song = ByteArray(200_000) { (it * 7).toByte() }

        var now: Playing? = null
        override suspend fun playing(queue: Boolean) = now ?: Playing(QueuedSong(song(1), 11), 5_000, playing = true, shuffle = false, repeat = 2, queue = if (queue) listOf(QueuedSong(song(1), 11), QueuedSong(song(2), 12)) else emptyList())
        /** How long this device takes to do as it's asked. */
        var slowMs = 0L
        override suspend fun control(from: Peer, action: String, ms: Long, playing: Playing?): Boolean { controls += "${from.name}:$action:$ms"; Thread.sleep(slowMs); return true }
        override fun file(kind: String, id: Long) = if (kind == "song" && id == 11L) SharedFile(song.size.toLong()) { song.inputStream() } else null
        override suspend fun lyrics(id: Long) = "[00:01.00]La".takeIf { id == 11L }
        override suspend fun changed(what: Set<Shared>) { news += what }
        override suspend fun library() = listOf(ThereSong(11, song(1), "Someone else", 3), ThereSong(12, song(2)))

        fun entry(title: String, at: Long, listened: Long = 40_000) = ListeningStats.Entry(7, title, "Someone", 3, at, listened, played = true, skipped = false)
        fun titles() = plays.since(0).plays.map { it.title }.sorted()
    }

    private fun song(n: Int) = SongKey("Song $n", "Someone", "An album", n * 60_000L)

    /** [old]: says nothing that versions up to 1.5.4 didn't. */
    private inner class Device(name: String, var saved: String? = null, val data: Data = Data(), old: Boolean = false, own: List<String> = emptyList()) {
        val node = SyncNode("pc", name, data, saved, { saved = it }, ownPort = 0, addresses = { own }, extras = !old).also { it.start(); open += it }
        val address get() = "127.0.0.1:${node.port}"
    }

    @After fun close() = open.forEach { it.close() }

    private fun paired(a: Device, b: Device): Peer = runBlocking { a.node.pair(b.address, b.node.openPairing()) }

    @Test fun pairs() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val code = b.node.openPairing()
        assertTrue(Regex("\\d{6}").matches(code))
        val peer = a.node.pair(b.address, "${code.take(3)} ${code.drop(3)}")
        assertEquals("PC", peer.name)
        assertEquals(b.node.id, peer.id)
        val back = b.node.peers.value.single()
        assertEquals("Phone" to a.node.id, back.name to back.id)
        assertEquals(peer.key, back.key)
        // The code only works once.
        assertNull(b.node.code.value)
        assertFailsWith<SyncProblem> { Device("Third").node.pair(b.address, code) }
        // Closed and opened again, it's the same device, still paired.
        val again = SyncNode("pc", "Other name", a.data, a.saved, {})
        assertEquals(a.node.id, again.id)
        assertEquals(a.node.peers.value, again.peers.value)
    }

    @Test fun refusesAWrongCode() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val code = b.node.openPairing()
        val wrong = "%06d".format((code.toInt() + 1) % 1_000_000)
        repeat(5) { assertFailsWith<SyncProblem> { a.node.pair(b.address, wrong) } }
        // That was all the tries there are: now even the right one doesn't work.
        assertNull(b.node.code.value)
        assertFailsWith<SyncProblem> { a.node.pair(b.address, code) }
        assertTrue(a.node.peers.value.isEmpty())
        assertTrue(b.node.peers.value.isEmpty())
    }

    @Test fun codesRunOut() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val code = b.node.openPairing(forMs = -1)
        assertFailsWith<SyncProblem> { a.node.pair(b.address, code) }
        assertTrue(b.node.peers.value.isEmpty())
    }

    @Test fun refusesStrangers() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val peer = paired(a, b)
        a.data.plays.write(a.data.entry("Secret", 100), null)
        val to = InetSocketAddress("127.0.0.1", b.node.port!!)
        fun ask(path: String, headers: Map<String, String> = emptyMap(), body: ByteArray = "{}".toByteArray(), method: String = "POST") = httpAsk(to, method, path, headers, body).use { it.status }
        assertEquals(401, ask("/do/sync"))
        assertEquals(401, ask("/do/sync", mapOf("X-From" to UUID.randomUUID().toString())))
        val session = httpAsk(to, "GET", "/hello").use { org.json.JSONObject(String(it.bytes())).getString("session") }
        // Knowing a paired device's id isn't enough.
        assertEquals(401, ask("/do/sync", mapOf("X-From" to a.node.id, "X-Session" to session), ByteArray(100)))
        assertEquals(401, ask("/file/song/11", mapOf("X-From" to a.node.id, "X-Session" to session, "X-Nonce" to "00", "X-Sign" to "00"), ByteArray(0), "GET"))
        assertEquals(413, ask("/do/sync", body = ByteArray(5_000)))
        assertEquals(404, ask("/etc/passwd", method = "GET"))
        // Someone with a key of their own making.
        val c = Device("Stranger")
        val fake = SyncNode("pc", "Phone", Data(), org.json.JSONObject(c.saved!!).put("id", a.node.id).put("peers", org.json.JSONArray().put(org.json.JSONObject().put("id", b.node.id).put("name", "PC").put("key", "00".repeat(32)).put("addresses", org.json.JSONArray().put(b.address)))).toString(), {})
        open += fake
        assertFailsWith<SyncProblem> { fake.sync(fake.peers.value.single()) }
        // The same request heard and sent again.
        val path = "/do/control"
        val body = Secrets.seal(peer.key.unhex(), "ask\n${a.node.id}\n${b.node.id}\n$session\n$path", """{"action":"next"}""".toByteArray())
        val headers = mapOf("X-From" to a.node.id, "X-Session" to session)
        assertEquals(200, ask(path, headers, body))
        assertEquals(401, ask(path, headers, body))
        assertEquals(listOf("Phone:next:0"), b.data.controls.toList())
    }

    @Test fun syncsEverythingBothWays() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val dinner = a.data.playlists.create("Dinner", listOf(song(1), song(2)))
        b.data.playlists.create("Lunch", listOf(song(3)))
        a.data.settings.update { it.copy(themeMode = ThemeMode.Dark, contrast = 0.1f) }
        b.data.settings.update { it.copy(fontName = "Lexend") }
        a.data.plays.write(a.data.entry("One", 100), null)
        b.data.plays.write(b.data.entry("Two", 200), null)
        val peer = paired(a, b)
        a.node.sync(peer)
        assertEquals(a.data.playlists.all().toSet(), b.data.playlists.all().toSet())
        assertEquals(setOf("Dinner", "Lunch"), a.data.playlists.all().map { it.name }.toSet())
        for (d in listOf(a, b)) {
            val s = d.data.settings.flow.first()
            assertEquals(Triple(ThemeMode.Dark, 0.1f, "Lexend"), Triple(s.themeMode, s.contrast, s.fontName))
            assertEquals(listOf("One", "Two"), d.data.titles())
        }
        assertEquals(a.node.id, b.data.plays.since(0).plays.single { it.title == "One" }.device)
        assertTrue(a.node.peers.value.single().synced > 0)
        // Again, from both sides: nothing changes.
        a.node.sync(peer)
        b.node.sync(b.node.peers.value.single())
        a.data.news.clear()
        b.data.news.clear()
        val last = a.data.plays.last to b.data.plays.last
        a.node.sync(peer)
        b.node.sync(b.node.peers.value.single())
        assertTrue(a.data.news.isEmpty() && b.data.news.isEmpty())
        assertEquals(last, a.data.plays.last to b.data.plays.last)
        // Deletions, and starting the statistics over.
        b.data.playlists.change(dinner.id) { it.copy(songs = emptyList(), deleted = true) }
        a.data.plays.clear()
        a.node.sync(peer)
        assertTrue(a.data.playlists.all().first { it.id == dinner.id }.deleted)
        assertTrue(a.data.titles().isEmpty() && b.data.titles().isEmpty())
    }

    @Test fun favoritesAddUpAndComeOffEverywhere() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        a.data.favorites.set(song(1), true, now = 100)
        b.data.favorites.set(song(2), true, now = 200)
        val peer = paired(a, b)
        a.node.sync(peer)
        assertEquals(a.data.favorites.all().toSet(), b.data.favorites.all().toSet())
        assertEquals(2, a.data.favorites.all().count { it.on })
        // Taken off on one, even with a clock that's behind.
        b.data.favorites.set(song(1), false, now = 50)
        a.node.sync(peer)
        assertEquals(listOf(song(2)), a.data.favorites.all().filter { it.on }.map { it.song })
        assertEquals(a.data.favorites.all().toSet(), b.data.favorites.all().toSet())
        // Nothing new the next time.
        a.data.news.clear()
        a.node.sync(peer)
        assertTrue(a.data.news.isEmpty())
        // The same song with a length measured a little differently is the same favorite.
        a.data.favorites.set(song(2).copy(durationMs = song(2).durationMs + 1_000), false)
        assertEquals(2, a.data.favorites.all().size)
        assertTrue(a.data.favorites.all().none { it.on })
    }

    @Test fun hearingLessTravelsAndComesBack() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        a.data.suggestions.less.set(song(1), true, now = 100)
        b.data.suggestions.notFavorites.set(song(2), true, now = 100)
        a.data.plays.write(a.data.entry("One", 100).copy(picked = true), null)
        val peer = paired(a, b)
        a.node.sync(peer)
        assertEquals(listOf(song(1)), b.data.suggestions.less.all().map { it.song })
        assertEquals(listOf(song(2)), a.data.suggestions.notFavorites.all().map { it.song })
        assertTrue(b.data.favorites.all().isEmpty())
        assertTrue(b.data.plays.heard(0).single().picked)
        // Undone on the other side.
        b.data.suggestions.less.set(song(1), false, now = 200)
        a.node.sync(peer)
        assertTrue(a.data.suggestions.less.all().none { it.on })
    }

    @Test fun aLongHistoryArrivesWhole() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val many = (1..4_500).map { com.rigatoni534.pastaplayer.stats.Play(UUID.randomUUID().toString(), "", "Song $it", "Someone", it * 1000L, 40_000, true, false, 1) }
        a.data.plays.merge(many, 0)
        b.data.plays.merge(many.take(10).map { it.copy(uid = UUID.randomUUID().toString(), title = "Other") }, 0)
        // Asked from the side that has little.
        val peer = paired(b, a)
        b.node.sync(peer)
        assertEquals(4_510, b.data.plays.since(0, 10_000).plays.size)
        assertEquals(4_510, a.data.plays.since(0, 10_000).plays.size)
    }

    @Test fun onlyWhatsWanted() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        a.data.playlists.create("Dinner", listOf(song(1)))
        a.data.plays.write(a.data.entry("One", 100), null)
        a.data.wanted = setOf(Shared.Playlists, Shared.Song)
        b.data.wanted = setOf(Shared.Playlists, Shared.Statistics)
        val peer = paired(a, b)
        a.node.sync(peer)
        assertEquals("Dinner", b.data.playlists.all().single().name)
        assertTrue(b.data.titles().isEmpty())
        assertNull(a.node.playing(peer))
        assertFalse(a.node.control(peer, "pause"))
        // Turned on later, nothing's been missed.
        a.data.wanted = Shared.entries.toSet()
        a.node.sync(peer)
        assertEquals(listOf("One"), b.data.titles())
    }

    @Test fun findsTheSameDeviceSomewhereElse() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val peer = paired(a, b)
        a.node.sync(peer)
        val before = b.address
        b.node.stop()
        assertFailsWith<SyncProblem> { a.node.sync(peer) }
        // Something else lives at its old address now; it's at a new one.
        val moved = Device("ignored", b.saved, b.data)
        assertNotEquals(before, moved.address)
        val other = Device("Someone else")
        a.node.hint(peer.id, other.address)
        a.node.hint(peer.id, moved.address)
        a.data.playlists.create("Dinner", listOf(song(1)))
        a.node.sync(peer)
        assertEquals("Dinner", b.data.playlists.all().single().name)
        assertEquals(1, a.node.peers.value.size)
        assertEquals(moved.address, a.node.peers.value.single().addresses.first())
        assertTrue(other.data.playlists.all().isEmpty())
        // It also learns where a device is from being asked by it.
        assertTrue(a.address in moved.node.peers.value.single().addresses)
    }

    @Test fun songsControlsAndFiles() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val peer = paired(a, b)
        assertEquals(b.data.playing(false), a.node.playing(peer))
        assertEquals(2, a.node.playing(peer, queue = true)!!.queue.size)
        assertTrue(a.node.control(peer, "seek", 42))
        assertEquals("Phone:seek:42", b.data.controls.single())
        assertEquals("[00:01.00]La", a.node.lyrics(peer, 11))
        assertNull(a.node.lyrics(peer, 12))
        a.node.file(peer, "song", 11).use { assertContentEquals(b.data.song, it.bytes()) }
        a.node.file(peer, "song", 11, from = 150_000).use {
            assertEquals(206, it.status)
            assertContentEquals(b.data.song.copyOfRange(150_000, 200_000), it.bytes())
        }
        a.node.file(peer, "song", 12).use { assertEquals(404, it.status) }
        a.node.file(peer, "song", 11, from = 999_999).use { assertEquals(416, it.status) }
    }

    @Test fun aLibraryAndASyncGroupComeOver() = runBlocking {
        val a = Device("TV")
        val b = Device("Phone")
        val peer = paired(a, b)
        assertEquals(b.data.library(), a.node.library(peer))
        b.data.wanted = b.data.wanted - Shared.Song
        assertTrue(a.node.library(peer).isEmpty())
        b.data.wanted = b.data.wanted + Shared.Song
        val said = b.data.playing(false).copy(group = true, holding = true, heldMs = 1_234, outputs = listOf("one", "two"))
        b.data.now = said
        assertEquals(said, a.node.playing(peer))
    }

    @Test fun unpairs() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val peer = paired(a, b)
        a.node.unpair(peer)
        assertTrue(a.node.peers.value.isEmpty() && b.node.peers.value.isEmpty())
        // Away when it happened: it finds out when it asks.
        val again = paired(a, b)
        val port = b.node.port
        b.node.stop()
        a.node.unpair(again)
        assertEquals(1, b.node.peers.value.size)
        assertNotEquals(null, port)
        assertTrue(assertFailsWith<SyncProblem> { b.node.sync(b.node.peers.value.single()) }.unpaired)
    }

    @Test fun onlyWhatsChangedIsSent() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        a.data.playlists.create("Dinner", listOf(song(1)))
        a.data.favorites.set(song(2), true, now = 100)
        a.data.settings.update { it.copy(themeMode = ThemeMode.Dark) }
        val peer = paired(a, b)
        val lists = listOf("playlists", "favorites", "settings")
        fun sent() = runBlocking { a.node.payload(peer.id, 0).let { o -> lists.filter(o::has) } }
        assertEquals(lists, sent())
        a.node.sync(peer)
        // They have it all now, and said so.
        assertTrue(sent().isEmpty())
        assertTrue(runBlocking { b.node.payload(a.node.id, 0).let { o -> lists.none(o::has) } })
        // A change here goes over, by itself.
        a.data.favorites.set(song(3), true, now = 200)
        assertEquals(listOf("favorites"), sent())
        a.node.sync(peer)
        assertEquals(a.data.favorites.all().toSet(), b.data.favorites.all().toSet())
        // And one made there comes back, though this side sent nothing.
        b.data.playlists.create("Lunch", listOf(song(4)))
        a.node.sync(peer)
        assertEquals(setOf("Dinner", "Lunch"), a.data.playlists.all().map { it.name }.toSet())
        assertTrue(sent().isEmpty())
    }

    @Test fun oldAndNewVersionsSyncBothWays() = runBlocking {
        for (oldAsks in listOf(true, false)) {
            val new = Device("Phone")
            val old = Device("PC", old = true)
            val peer = paired(new, old)
            val back = old.node.peers.value.single()
            suspend fun sync() = if (oldAsks) old.node.sync(back) else new.node.sync(peer)
            new.data.playlists.create("Dinner", listOf(song(1)))
            old.data.playlists.create("Lunch", listOf(song(2)))
            new.data.favorites.set(song(1), true, now = 100)
            old.data.settings.update { it.copy(fontName = "Lexend") }
            new.data.plays.write(new.data.entry("One", 100), null)
            old.data.plays.write(old.data.entry("Two", 200), null)
            // Again after each has heard of the other, which is when things get left out.
            repeat(2) { sync() }
            old.data.playlists.create("Supper", listOf(song(3)))
            new.data.favorites.set(song(2), true, now = 300)
            sync()
            for (d in listOf(new, old)) {
                assertEquals(setOf("Dinner", "Lunch", "Supper"), d.data.playlists.all().map { it.name }.toSet())
                assertEquals(2, d.data.favorites.all().count { it.on })
                assertEquals("Lexend", d.data.settings.flow.first().fontName)
                assertEquals(listOf("One", "Two"), d.data.titles())
            }
            // An old version is still sent everything, every time.
            assertTrue(new.node.payload(peer.id, 0).let { it.has("playlists") && it.has("favorites") && it.has("settings") })
            // And says nothing of the new fields, about playing either.
            assertFalse(old.node.payload(back.id, 0).has("have"))
            assertFalse(new.node.playing(peer)!!.discord)
        }
    }

    @Test fun whoPutsItOnDiscordComesOver() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val peer = paired(a, b)
        b.data.now = b.data.playing(false).copy(group = true, holding = true, discord = true)
        assertTrue(a.node.playing(peer)!!.discord)
    }

    @Test fun newAddressesAreKeptWhenTheListIsFull() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC", own = listOf("192.168.50.7"))
        val peer = paired(a, b)
        for (i in 1..12) a.node.hint(peer.id, "10.0.0.$i:1")
        // The one that worked stays in front.
        assertEquals(b.address, a.node.peers.value.single().addresses.first())
        a.node.sync(peer)
        val kept = a.node.peers.value.single().addresses
        assertEquals(b.address, kept.first())
        assertEquals("192.168.50.7:${b.node.port}", kept[1])
        assertEquals(8, kept.size)
    }

    @Test fun aLostAnswerDoesntSkipTwice() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val peer = paired(a, b)
        a.node.sync(peer)
        // It does it, but takes longer than anyone waits.
        b.data.slowMs = 11_000
        assertFailsWith<SyncProblem> { a.node.control(peer, "next") }
        assertEquals(listOf("Phone:next:0"), b.data.controls.toList())
    }

    @Test fun filesComeFromWhereverItMovedTo() = runBlocking {
        val a = Device("Phone")
        val b = Device("PC")
        val peer = paired(a, b)
        a.node.sync(peer)
        b.node.stop()
        val moved = Device("ignored", b.saved, b.data)
        a.node.hint(peer.id, moved.address)
        a.node.file(peer, "song", 11, from = 100_000).use { assertContentEquals(b.data.song.copyOfRange(100_000, 200_000), it.bytes()) }
    }

    @Test fun triesAgainSoonThenLessOften() {
        assertEquals(listOf(60_000L, 2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), (0..6).map(::retryMs) + retryMs(1_000))
    }

    @Test fun whenTheGroupNotificationGoes() {
        val c = NoticeClock(lostMs = 30_000, pausedMs = 600_000)
        fun look(now: Long, playing: Boolean?, inGroup: Boolean = true, here: Boolean = false) = c.look(now, inGroup, here, playing)
        assertEquals(NoticeClock.Say.Show, look(0, true))
        // A short gap keeps it, a long one doesn't.
        assertEquals(NoticeClock.Say.Wait, look(1_000, null))
        assertEquals(NoticeClock.Say.Show, look(20_000, true))
        assertEquals(NoticeClock.Say.Wait, look(30_000, null))
        assertEquals(NoticeClock.Say.Wait, look(59_000, null))
        assertEquals(NoticeClock.Say.Gone, look(60_000, null))
        // Paused for a while.
        assertEquals(NoticeClock.Say.Show, look(100_000, false))
        assertEquals(NoticeClock.Say.Show, look(699_000, false))
        assertEquals(NoticeClock.Say.Gone, look(700_000, false))
        // The group ending, or the music coming here, takes it right away.
        assertEquals(NoticeClock.Say.Gone, look(800_000, true, inGroup = false))
        assertEquals(NoticeClock.Say.Gone, look(800_000, true, here = true))
    }

    @Test fun addresses() {
        assertEquals("192.168.1.5" to SyncPort, addressOf(" 192.168.1.5 ")!!.let { it.hostString to it.port })
        assertEquals("192.168.1.5" to 80, addressOf("http://192.168.1.5:80/")!!.let { it.hostString to it.port })
        assertEquals(1234, addressOf("[fe80::1]:1234")!!.port)
        for (bad in listOf("", "a b", "1.2.3.4:x", "1.2.3.4:99999")) assertNull(addressOf(bad), bad)
        fun near(s: String) = java.net.InetAddress.getByName(s).isNearby()
        assertTrue(listOf("192.168.1.5", "10.0.0.1", "172.20.1.1", "100.100.1.1", "127.0.0.1", "fd00::1", "fe80::1").all(::near))
        assertFalse(listOf("8.8.8.8", "100.10.1.1", "172.40.1.1", "2606:4700::1").any(::near))
    }
}
