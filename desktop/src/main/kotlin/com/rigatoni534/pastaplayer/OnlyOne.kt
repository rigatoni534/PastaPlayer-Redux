package com.rigatoni534.pastaplayer

import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import kotlin.concurrent.thread

/**
 * Opening PastaPlayer while it's already open (in the tray, maybe) shows the one that is, instead of
 * starting another that plays over it. They find each other by a socket kept with the app's files.
 */
internal object OnlyOne {
    /** What to do when it's opened again. */
    @Volatile
    var onAgain: () -> Unit = {}

    /** True if there's one open already, which has now been told to show itself. */
    fun isOpen(file: File = File(PcFiles.cache, "open")): Boolean {
        val at = runCatching { UnixDomainSocketAddress.of(file.path) }.getOrNull() ?: return false
        if (file.exists() && runCatching { SocketChannel.open(at).close() }.isSuccess) return true
        runCatching {
            // Left behind by one that didn't get to close.
            file.delete()
            val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(at)
            file.deleteOnExit()
            thread(isDaemon = true, name = "pasta-again") {
                while (true) {
                    runCatching { server.accept().close() }.onFailure { return@thread }
                    onAgain()
                }
            }
        }.onFailure { System.err.println("Can't tell if PastaPlayer is opened twice: $it") }
        return false
    }
}
