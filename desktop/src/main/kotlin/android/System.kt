@file:Suppress("UNUSED_PARAMETER", "unused")

package android.os

import java.io.File
import java.io.FileInputStream
import java.util.concurrent.ConcurrentHashMap
import javax.swing.SwingUtilities
import javax.swing.Timer

object Build {
    object VERSION {
        /** The PC can do everything the newest Android can. */
        const val SDK_INT = 37
        val RELEASE: String get() = System.getProperty("os.name")
    }

    object VERSION_CODES {
        const val S = 31
    }
}

object SystemClock {
    fun uptimeMillis() = System.nanoTime() / 1_000_000
    fun elapsedRealtime() = System.nanoTime() / 1_000_000
}

object Process {
    const val THREAD_PRIORITY_BACKGROUND = 10
    fun setThreadPriority(priority: Int) { Thread.currentThread().priority = Thread.MIN_PRIORITY }
}

class ParcelFileDescriptor(val file: File) {
    class AutoCloseInputStream(pfd: ParcelFileDescriptor) : FileInputStream(pfd.file)
}

/** The one thread that draws: Swing's. */
class Looper private constructor() {
    companion object {
        private val main = Looper()
        fun getMainLooper() = main
        fun myLooper() = if (SwingUtilities.isEventDispatchThread()) main else null
    }
}

class Handler(looper: Looper) {
    private val waiting = ConcurrentHashMap<Runnable, Timer>()

    fun post(what: Runnable) = SwingUtilities.invokeLater(what)

    fun postDelayed(what: Runnable, delay: Long) {
        removeCallbacks(what)
        val timer = Timer(delay.toInt()) { waiting.remove(what); what.run() }
        timer.isRepeats = false
        waiting[what] = timer
        timer.start()
    }

    fun removeCallbacks(what: Runnable) { waiting.remove(what)?.stop() }
}

class Bundle {
    private val values = HashMap<String, Any?>()
    fun putLong(key: String, value: Long) { values[key] = value }
    fun putString(key: String, value: String?) { values[key] = value }
    fun getLong(key: String, default: Long = 0L) = values[key] as? Long ?: default
    fun getString(key: String) = values[key] as? String
}
