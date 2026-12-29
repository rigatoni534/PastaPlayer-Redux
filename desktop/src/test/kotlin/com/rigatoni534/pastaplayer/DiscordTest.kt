package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.integrations.Discord
import com.rigatoni534.pastaplayer.integrations.DiscordDoor
import com.rigatoni534.pastaplayer.integrations.DiscordLink
import com.rigatoni534.pastaplayer.integrations.DiscordSong
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import java.io.OutputStream
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Stands in for the Discord app: takes what's sent, and answers the way Discord does. */
private interface FakeDiscord : AutoCloseable {
    val heard: LinkedBlockingQueue<JSONObject>
}

/** On Windows, behind a real named pipe. Java can't make those, so PowerShell does. */
private class WindowsDiscord(name: String) : FakeDiscord {
    override val heard = LinkedBlockingQueue<JSONObject>()
    private val script = File.createTempFile("discord", ".ps1").apply {
        writeText(
            """
            ${'$'}p = New-Object System.IO.Pipes.NamedPipeServerStream("$name", [System.IO.Pipes.PipeDirection]::InOut)
            [Console]::Out.WriteLine("ready"); [Console]::Out.Flush()
            ${'$'}p.WaitForConnection()
            ${'$'}r = New-Object System.IO.BinaryReader(${'$'}p)
            while (${'$'}true) {
              try { ${'$'}kind = ${'$'}r.ReadInt32() } catch { exit }
              ${'$'}body = [Text.Encoding]::UTF8.GetString(${'$'}r.ReadBytes(${'$'}r.ReadInt32()))
              [Console]::Out.WriteLine([Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(${'$'}body))); [Console]::Out.Flush()
              if (${'$'}kind -eq 0) { ${'$'}a = '{"cmd":"DISPATCH","evt":"READY","data":{"v":1}}' }
              else { ${'$'}a = '{"cmd":"SET_ACTIVITY","evt":null,"data":{},"nonce":"' + (${'$'}body | ConvertFrom-Json).nonce + '"}' }
              ${'$'}b = [Text.Encoding]::UTF8.GetBytes(${'$'}a)
              ${'$'}f = [BitConverter]::GetBytes([int]1) + [BitConverter]::GetBytes([int]${'$'}b.Length) + ${'$'}b
              ${'$'}p.Write(${'$'}f, 0, ${'$'}f.Length); ${'$'}p.Flush()
            }
            """.trimIndent(),
        )
    }
    private val process = ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.path).redirectError(ProcessBuilder.Redirect.INHERIT).start()

    init {
        val out = process.inputStream.bufferedReader()
        check(out.readLine() == "ready")
        thread(isDaemon = true) { out.forEachLine { heard += JSONObject(String(java.util.Base64.getDecoder().decode(it))) } }
    }

    override fun close() { process.destroyForcibly().waitFor(); script.delete() }
}

private class SocketDiscord(private val path: File, private val pickyAbout: String? = null, private val refuse: Boolean = false) : FakeDiscord {
    override val heard = LinkedBlockingQueue<JSONObject>()
    private val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(path.path))
    private val lines = java.util.concurrent.CopyOnWriteArrayList<SocketChannel>()

    init { thread(isDaemon = true) { runCatching { while (true) server.accept().let { lines += it; thread(isDaemon = true) { runCatching { serve(it) } } } } } }

    private fun answer(out: OutputStream, kind: Int, json: JSONObject) {
        val b = json.toString().toByteArray()
        out.write(ByteBuffer.allocate(8 + b.size).order(ByteOrder.LITTLE_ENDIAN).putInt(kind).putInt(b.size).put(b).array())
    }

    private fun serve(line: SocketChannel) {
        val input = DataInputStream(Channels.newInputStream(line))
        val out = Channels.newOutputStream(line)
        while (true) {
            val kind = Integer.reverseBytes(input.readInt())
            val body = JSONObject(String(input.readNBytes(Integer.reverseBytes(input.readInt()))))
            heard += body
            if (refuse) answer(out, 2, JSONObject().put("code", 4000).put("message", "Invalid Client ID"))
            else if (kind == 0) answer(out, 1, JSONObject().put("cmd", "DISPATCH").put("evt", "READY"))
            else {
                // A ping in between must not get in the way.
                answer(out, 3, JSONObject().put("hi", 1))
                check(Integer.reverseBytes(input.readInt()) == 4)
                input.readNBytes(Integer.reverseBytes(input.readInt()))
                val bad = pickyAbout != null && body.toString().contains(pickyAbout)
                answer(out, 1, JSONObject().put("cmd", "SET_ACTIVITY").put("nonce", body.getString("nonce")).apply { if (bad) put("evt", "ERROR") })
            }
        }
    }

    override fun close() { server.close(); lines.forEach { it.close() }; path.delete() }
}

class DiscordTest {
    private val windows = System.getProperty("os.name").startsWith("Windows")
    private val name = "pasta-test-${System.nanoTime()}"
    private val socket = File(Files.createTempDirectory("pd").toFile(), "discord-ipc-0")
    private val states = LinkedBlockingQueue<Discord.State>()
    private var link: DiscordLink? = null
    private var discord: FakeDiscord? = null

    init { System.setProperty("pastaplayer.discord.pipe", if (windows) """\\.\pipe\$name""" else socket.path) }

    private fun start(fake: FakeDiscord? = if (windows) WindowsDiscord(name) else SocketDiscord(socket), cover: (DiscordSong) -> String? = { null }) {
        discord = fake
        link = DiscordLink(gap = 300, retry = 200, open = { DiscordDoor.open("123") }, cover = cover) { states += it }
    }

    @After fun hangUp() {
        link?.close()
        discord?.close()
        System.clearProperty("pastaplayer.discord.pipe")
    }

    private fun hear() = checkNotNull(discord!!.heard.poll(20, TimeUnit.SECONDS)) { "Discord heard nothing" }
    /** The next song it's told that isn't [than]. */
    private fun hearSong(than: String? = null): JSONObject? {
        while (true) {
            val a = hear().optJSONObject("args")?.let { it.optJSONObject("activity") ?: return null } ?: continue
            if (a.getString("details") != than) return a
        }
    }

    private val song = DiscordSong("Al Forno", "The Noodles", "The Long Boil", 1_700_000_000_000, 72_000)

    @Test fun saysWhatIsPlaying() {
        start()
        link!!.show(song)
        link!!.turn(true)
        val hello = hear()
        assertEquals("123", hello.getString("client_id"))
        assertEquals(1, hello.getInt("v"))
        val told = hear()
        assertEquals("SET_ACTIVITY", told.getString("cmd"))
        assertEquals(ProcessHandle.current().pid(), told.getJSONObject("args").getLong("pid"))
        val a = told.getJSONObject("args").getJSONObject("activity")
        assertEquals(2, a.getInt("type"))
        assertEquals("PastaPlayer", a.getString("name"))
        assertEquals("Al Forno", a.getString("details"))
        assertEquals("The Noodles", a.getString("state"))
        assertEquals(1_700_000_072_000, a.getJSONObject("timestamps").getLong("end"))
        assertEquals(Discord.State.Connected, states.poll(5, TimeUnit.SECONDS))
        link!!.show(song.copy(title = "Twirl é 🍝"))
        assertEquals("Twirl é 🍝", hearSong(than = "Al Forno")!!.getString("details"))
        // Paused: nothing to show.
        link!!.show(null)
        while (hearSong() != null) Unit
    }

    @Test fun onlyTheNewestOfManySkipsIsSent() {
        start()
        link!!.show(song)
        link!!.turn(true)
        hearSong()
        for (i in 1..20) link!!.show(song.copy(title = "Skip $i"))
        assertEquals("Skip 20", hearSong(than = "Al Forno")!!.getString("details"))
    }

    @Test fun findsDiscordWhenItOpensAndAgainAfterItRestarts() {
        if (windows) return // One line is all the stand-in there takes.
        start(null)
        link!!.show(song)
        link!!.turn(true)
        assertEquals(Discord.State.Looking, states.poll(5, TimeUnit.SECONDS))
        discord = SocketDiscord(socket)
        assertEquals("Al Forno", hearSong()!!.getString("details"))
        discord!!.close()
        discord = SocketDiscord(socket)
        assertEquals("Al Forno", hearSong()!!.getString("details"))
    }

    @Test fun turningItOffHangsUp() {
        start()
        link!!.show(song)
        link!!.turn(true)
        hearSong()
        link!!.turn(false)
        while (checkNotNull(states.poll(5, TimeUnit.SECONDS)) != Discord.State.Off) Unit
        discord!!.heard.clear()
        Thread.sleep(700)
        assertNull(discord!!.heard.poll())
    }

    @Test fun anOlderDiscordGetsThePlainVersion() {
        if (windows) return
        start(SocketDiscord(socket, pickyAbout = "status_display_type"))
        link!!.show(song)
        link!!.turn(true)
        assertTrue(hearSong()!!.has("status_display_type"))
        assertFalse(hearSong()!!.has("status_display_type"))
    }

    @Test fun aWrongIdIsSaidSo() {
        if (windows) return
        start(SocketDiscord(socket, refuse = true))
        link!!.turn(true)
        assertEquals(Discord.State.Refused, states.poll(5, TimeUnit.SECONDS))
    }

    @Test fun theCoverIsBigAndTheAppsIconSmall() {
        start(cover = { "https://covers.example/${it.album}.jpg" })
        link!!.show(song.copy(album = "Boil"))
        link!!.turn(true)
        val a = hearSong()!!.getJSONObject("assets")
        assertEquals("https://covers.example/Boil.jpg", a.getString("large_image"))
        assertTrue(a.getString("small_image").endsWith("PastaPlayer.png"))
        // Without one, the icon's the big one again.
        val none = song.activity().getJSONObject("assets")
        assertTrue(none.getString("large_image").endsWith("PastaPlayer.png"))
        assertFalse(none.has("small_image"))
        // With the badge turned off, the corner icon is left out.
        val noBadge = song.activity(cover = "https://covers.example/Boil.jpg", badge = false).getJSONObject("assets")
        assertEquals("https://covers.example/Boil.jpg", noBadge.getString("large_image"))
        assertFalse(noBadge.has("small_image"))
        assertFalse(noBadge.has("small_text"))
    }

    @Test fun aSongSkippedWhileLookingForItsCoverIsNotSent() {
        val looking = LinkedBlockingQueue<String>()
        start(cover = { looking += it.title; if (it.title == "Slow") Thread.sleep(600); null })
        link!!.show(song.copy(title = "Slow"))
        link!!.turn(true)
        assertEquals("Slow", looking.poll(20, TimeUnit.SECONDS))
        link!!.show(song.copy(title = "Next"))
        assertEquals("Next", hearSong()!!.getString("details"))
    }

    @Test fun textsFitWhatDiscordTakes() {
        val a = song.copy(title = "x".repeat(300), artist = "", album = "Y").activity()
        assertEquals(128, a.getString("details").length)
        assertFalse(a.has("state"))
        assertEquals(2, a.getJSONObject("assets").getString("large_text").length)
    }

    @Test fun aSecondHereOrThereIsTheSame() {
        assertTrue(song.copy(startedAt = song.startedAt + 900).looksLike(song))
        assertFalse(song.copy(startedAt = song.startedAt + 9_000).looksLike(song))
        assertFalse(song.looksLike(null))
    }
}
