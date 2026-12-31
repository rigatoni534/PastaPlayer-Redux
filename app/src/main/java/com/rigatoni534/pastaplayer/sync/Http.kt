package com.rigatoni534.pastaplayer.sync

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

// Just enough HTTP for PastaPlayer's own devices to talk to each other, on a plain socket: Android
// doesn't have Java's web server, and won't let its usual client talk to an address without https.

internal class HttpRequest(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray, val from: InetAddress)

internal class HttpReply(val status: Int, val length: Long, val headers: Map<String, String> = emptyMap(), val write: (OutputStream) -> Unit) {
    constructor(status: Int, body: ByteArray = ByteArray(0)) : this(status, body.size.toLong(), write = { it.write(body) })
}

private const val HeadLimit = 16 * 1024
private const val Timeout = 10_000

private fun InputStream.line(room: IntArray): String {
    val out = ByteArrayOutputStream()
    while (true) {
        val b = read()
        if (b < 0) throw IOException("Cut off")
        if (--room[0] < 0) throw IOException("Too much of a header")
        if (b == '\n'.code) break
        if (b != '\r'.code) out.write(b)
    }
    return out.toString("UTF-8")
}

private fun InputStream.headers(room: IntArray): Map<String, String> = buildMap {
    while (true) {
        val l = this@headers.line(room)
        if (l.isEmpty()) break
        val at = l.indexOf(':')
        if (at > 0) put(l.substring(0, at).trim().lowercase(), l.substring(at + 1).trim())
    }
}

/** Nothing was sent: whatever was asked for can safely be asked again. */
internal class NotSent(cause: Throwable) : IOException(cause.message, cause)

internal fun InputStream.exactly(n: Int): ByteArray {
    val out = ByteArray(n)
    var at = 0
    while (at < n) {
        val got = read(out, at, n - at)
        if (got < 0) throw IOException("Cut off")
        at += got
    }
    return out
}

/** Only for the network it's on: nobody from the internet gets an answer. */
internal fun InetAddress.isNearby(): Boolean {
    if (isLoopbackAddress || isSiteLocalAddress || isLinkLocalAddress) return true
    val a = address
    // fc00::/7 (private IPv6), and 100.64.0.0/10 (private networks like Tailscale's).
    return if (a.size == 16) a[0].toInt() and 0xFE == 0xFC else a[0].toInt() == 100 && a[1].toInt() and 0xC0 == 64
}

/** The addresses other devices could find this one at, the network it mainly uses first. */
internal fun ownAddresses(): List<String> = runCatching {
    // Which one the system would send from. Nothing is sent.
    val main = runCatching { DatagramSocket().use { it.connect(InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8)), 53); it.localAddress.hostAddress } }.getOrNull()
    NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.asSequence() }.filter { it is Inet4Address && it.isNearby() }.mapNotNull { it.hostAddress }.distinct().sortedBy { it != main }.toList()
}.getOrDefault(emptyList())

/** The one to tell people, with the port only if it isn't the usual one. */
fun ownAddress(port: Int?): String? = port?.let { p -> ownAddresses().firstOrNull()?.let { if (p == SyncPort) it else "$it:$p" } }

/** "192.168.1.20" or "192.168.1.20:46580", taken apart. */
internal fun addressOf(text: String): InetSocketAddress? {
    val t = text.trim().removePrefix("http://").trimEnd('/')
    val v6 = t.count { it == ':' } > 1
    val host = (if (t.startsWith("[")) t.substringAfter('[').substringBefore(']') else if (v6) t else t.substringBefore(':')).trim()
    val port = if (v6 && !t.startsWith("[")) "" else t.substringAfterLast("]").substringAfter(':', "")
    val n = if (port.isEmpty()) SyncPort else port.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    // Nothing that isn't an address or a plain name: this isn't a way to look things up.
    if (host.isEmpty() || !host.all { it.isLetterOrDigit() || it in ".-:%" }) return null
    return InetSocketAddress(host, n)
}

internal fun written(address: InetAddress, port: Int): String = (address.hostAddress ?: "").let { if (address is Inet4Address) "$it:$port" else "[$it]:$port" }

/** Where sync listens, unless something else already does. */
const val SyncPort = 46580

internal class HttpServer(
    /** How big a request may be, going by its headers: next to nothing, for a stranger. */
    private val limit: (Map<String, String>) -> Int,
    private val handle: (HttpRequest) -> HttpReply,
) : Closeable {
    private val socket = ServerSocket()
    private val workers = ThreadPoolExecutor(0, 24, 20, TimeUnit.SECONDS, SynchronousQueue()) { Thread(it, "pasta-sync").apply { isDaemon = true } }
    val port: Int get() = socket.localPort

    /** Listens on [wanted], or wherever there's room if that's taken (0: anywhere). */
    fun start(wanted: Int) {
        try {
            socket.reuseAddress = false
            socket.bind(InetSocketAddress(wanted))
        } catch (e: IOException) {
            if (wanted == 0) throw e
            socket.bind(InetSocketAddress(0))
        }
        Thread({
            while (!socket.isClosed) {
                val s = try { socket.accept() } catch (_: IOException) { continue }
                try {
                    workers.execute { runCatching { s.use(::serve) } }
                } catch (_: RejectedExecutionException) {
                    runCatching { s.close() }
                }
            }
        }, "pasta-sync-door").apply { isDaemon = true; start() }
    }

    private fun serve(s: Socket) {
        if (!s.inetAddress.isNearby()) return
        s.soTimeout = Timeout
        s.tcpNoDelay = true
        val input = BufferedInputStream(s.getInputStream())
        val room = intArrayOf(HeadLimit)
        val first = input.line(room).split(' ')
        if (first.size < 3) return
        val headers = input.headers(room)
        val size = headers["content-length"]?.let { it.toIntOrNull() ?: return } ?: 0
        val reply = if (size !in 0..limit(headers)) HttpReply(413) else {
            val request = HttpRequest(first[0], first[1], headers, input.exactly(size), s.inetAddress)
            try { handle(request) } catch (e: Exception) { HttpReply(400) }
        }
        val out = s.getOutputStream().buffered(32 * 1024)
        out.write(buildString {
            append("HTTP/1.1 ${reply.status} -\r\nContent-Length: ${reply.length}\r\nConnection: close\r\n")
            reply.headers.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }.toByteArray())
        reply.write(out)
        out.flush()
    }

    override fun close() {
        runCatching { socket.close() }
        workers.shutdownNow()
    }
}

/** An answer, as it comes in. Close it when done. */
internal class HttpAnswer(val status: Int, val headers: Map<String, String>, val body: InputStream, private val socket: Socket) : Closeable {
    val length: Long get() = headers["content-length"]?.toLongOrNull() ?: 0L

    fun bytes(limit: Int = 32 * 1024 * 1024): ByteArray {
        if (length !in 0..limit) throw IOException("Too big an answer")
        return body.exactly(length.toInt())
    }

    override fun close() = runCatching { socket.close() }.let { }
}

internal fun httpAsk(to: InetSocketAddress, method: String, path: String, headers: Map<String, String> = emptyMap(), body: ByteArray = ByteArray(0), connectMs: Int = 2_000): HttpAnswer {
    val socket = Socket()
    var reached = false
    try {
        // A name is looked up now, not when it was written down.
        val at = if (to.isUnresolved) InetSocketAddress(to.hostString, to.port) else to
        if (at.address?.isNearby() != true) throw IOException("${to.hostString} isn't on this network")
        socket.connect(at, connectMs)
        reached = true
        socket.soTimeout = Timeout
        socket.tcpNoDelay = true
        val out = socket.getOutputStream().buffered()
        out.write(buildString {
            append("$method $path HTTP/1.1\r\nHost: pastaplayer\r\nContent-Length: ${body.size}\r\nConnection: close\r\n")
            headers.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }.toByteArray())
        out.write(body)
        out.flush()
        val input = BufferedInputStream(socket.getInputStream(), 32 * 1024)
        val room = intArrayOf(HeadLimit)
        val status = input.line(room).split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("Not an answer")
        return HttpAnswer(status, input.headers(room), input, socket)
    } catch (e: Throwable) {
        runCatching { socket.close() }
        throw if (!reached) NotSent(e) else if (e is IOException) e else IOException(e)
    }
}
