package com.rigatoni534.pastaplayer.integrations

import org.json.JSONObject
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel

/**
 * The line to the Discord app on this computer: a named pipe on Windows, a socket elsewhere. Frames
 * are a kind and a length (32 bits each, little-endian), then JSON. Every frame sent gets an answer,
 * so it's always one, then the other.
 */
internal class DiscordPipe private constructor(private val wire: Wire) : Closeable {
    /** Discord doesn't want to talk to this app at all (a wrong ID, say): trying again won't help. */
    class Refused(message: String) : IOException(message)

    private interface Wire : Closeable {
        fun write(bytes: ByteArray)
        fun read(into: ByteArray)
    }

    private class WindowsWire(path: String) : Wire {
        private val file = RandomAccessFile(path, "rw")
        override fun write(bytes: ByteArray) = file.write(bytes)
        override fun read(into: ByteArray) = file.readFully(into)
        override fun close() = file.close()
    }

    private class SocketWire(path: File) : Wire {
        private val socket = SocketChannel.open(StandardProtocolFamily.UNIX).also {
            try { it.connect(UnixDomainSocketAddress.of(path.path)) } catch (e: Throwable) { it.close(); throw e }
        }
        override fun write(bytes: ByteArray) { val b = ByteBuffer.wrap(bytes); while (b.hasRemaining()) socket.write(b) }
        override fun read(into: ByteArray) { val b = ByteBuffer.wrap(into); while (b.hasRemaining()) if (socket.read(b) < 0) throw EOFException() }
        override fun close() = socket.close()
    }

    private fun send(kind: Int, json: String) {
        val body = json.toByteArray()
        // In one go: Discord takes each write as a whole frame.
        wire.write(ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN).putInt(kind).putInt(body.size).put(body).array())
    }

    /** The next answer. */
    private fun receive(greeting: Boolean = false): JSONObject {
        while (true) {
            val head = ByteArray(8).also(wire::read).let { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN) }
            val kind = head.int
            val size = head.int
            if (size !in 0..1_000_000) throw IOException("That isn't Discord")
            val body = String(ByteArray(size).also(wire::read))
            when (kind) {
                Frame -> return JSONObject(body)
                Ping -> send(Pong, body)
                Close -> {
                    val why = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty().ifEmpty { "Discord hung up" }
                    // Later on it only means Discord is closing.
                    throw if (greeting) Refused(why) else IOException(why)
                }
            }
        }
    }

    /** Sends a command and waits for the answer to it. */
    fun ask(command: String, args: JSONObject): JSONObject {
        val nonce = java.util.UUID.randomUUID().toString()
        send(Frame, JSONObject().put("cmd", command).put("args", args).put("nonce", nonce).toString())
        while (true) receive().let { if (it.optString("nonce") == nonce) return it }
    }

    override fun close() { runCatching { wire.close() } }

    companion object {
        private const val Hello = 0
        private const val Frame = 1
        private const val Close = 2
        private const val Ping = 3
        private const val Pong = 4

        private val windows = System.getProperty("os.name").startsWith("Windows")

        /** Where Discord might be listening. */
        private fun places(): List<String> {
            // Only tests say where.
            System.getProperty("pastaplayer.discord.pipe")?.let { return listOf(it) }
            if (windows) return (0..9).map { """\\.\pipe\discord-ipc-$it""" }
            val dirs = listOf("XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP").mapNotNull(System::getenv) + "/tmp"
            // Installed from Flathub or the Snap store, it's in a folder of its own.
            val inside = listOf("", "app/com.discordapp.Discord/", "snap.discord/")
            return dirs.distinct().flatMap { d -> inside.flatMap { i -> (0..9).map { "$d/${i}discord-ipc-$it" } } }.filter { File(it).exists() }
        }

        /** Says hello to Discord as app [id]. Null if Discord isn't running. */
        fun open(id: String): DiscordPipe? {
            for (place in places()) {
                val wire = try { if (windows) WindowsWire(place) else SocketWire(File(place)) } catch (_: IOException) { continue }
                val pipe = DiscordPipe(wire)
                try {
                    pipe.send(Hello, JSONObject().put("v", 1).put("client_id", id).toString())
                    pipe.receive(greeting = true)
                    return pipe
                } catch (e: Refused) {
                    pipe.close()
                    throw e
                } catch (_: Exception) {
                    pipe.close()
                }
            }
            return null
        }
    }
}
