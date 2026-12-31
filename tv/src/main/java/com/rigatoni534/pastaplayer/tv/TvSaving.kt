package com.rigatoni534.pastaplayer.tv

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import com.rigatoni534.pastaplayer.sync.SaveResult
import com.rigatoni534.pastaplayer.sync.SaveRoom
import com.rigatoni534.pastaplayer.sync.SaveWish
import com.rigatoni534.pastaplayer.sync.SavedSong
import com.rigatoni534.pastaplayer.sync.SavedStore
import com.rigatoni534.pastaplayer.sync.Saver
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.sync.coverWait
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Save to TV: fetches the queued songs in the background, one at a time, for as long as the app is
 * running, and goes on where it left off the next time. The screens read what it says here.
 */
internal object TvSaving {
    /** Saved and waiting. Compose state, as is the rest. */
    var songs by mutableStateOf<List<SavedSong>>(emptyList())
        private set
    /** The one being fetched, and how far it is. */
    var fetching by mutableStateOf<Long?>(null)
        private set
    var share by mutableFloatStateOf(0f)
        private set
    /** Why nothing's coming, if something's waiting and nothing is. */
    var note by mutableStateOf<String?>(null)
        private set
    var used by mutableLongStateOf(0L)
        private set
    /** What can still be saved. */
    var left by mutableLongStateOf(0L)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    /** Ones their devices haven't got, left until next time. */
    private val gone = ConcurrentHashMap<Long, Int>()
    private var store: SavedStore? = null

    fun start(context: Context) {
        if (store != null) return
        val app = context.applicationContext
        RemoteSongs.keep(app)
        val s = RemoteSongs.saved ?: return
        store = s
        val dir = app.noBackupFilesDir
        fun look() {
            songs = s.all()
            used = s.used()
            left = (dir.usableSpace - SaveRoom.reserve(dir.totalSpace)).coerceAtLeast(0L)
        }
        s.changed = ::look
        val saver = Saver(s, RemoteSongs.saving, { dir.usableSpace }, { dir.totalSpace })
        fun here(device: String) = Sync.around[device]?.here == true
        scope.launch {
            look()
            var failures = 0
            var toldFull = false
            while (true) {
                val next = s.next(gone.filterValues { it >= 3 }.keys, ::here)
                if (next == null) {
                    fetching = null
                    note = null
                    withContext(Dispatchers.Main) { Sync.release("saving") }
                    wake.receive()
                    continue
                }
                withContext(Dispatchers.Main) { Sync.hold(app, "saving") }
                fetching = next.n
                share = 0f
                val result = runCatching { saver.save(next.n, ::here) { share = it } }.getOrElse { SaveResult.Unreachable(it.message.orEmpty()) }
                look()
                val wait = when (result) {
                    SaveResult.Done, SaveResult.Stopped -> {
                        failures = 0
                        toldFull = false
                        note = null
                        null
                    }
                    SaveResult.Missing -> {
                        gone[next.n] = (gone[next.n] ?: 0) + 1
                        // It may only be that the other app is still finding its music.
                        5_000L
                    }
                    SaveResult.Full -> {
                        fetching = null
                        note = "This TV is nearly full. Remove something saved to make room."
                        if (!toldFull) withContext(Dispatchers.Main) { Toast.makeText(app, note, Toast.LENGTH_LONG).show() }
                        toldFull = true
                        60_000L
                    }
                    is SaveResult.Unreachable -> {
                        fetching = null
                        failures++
                        note = "Waiting for the device these songs are on."
                        coverWait(failures, false, next.from.any { here(it.substringBefore('/')) })
                    }
                }
                // Something new in the queue, or something removed, cuts the wait short.
                if (wait != null) withTimeoutOrNull(wait) { wake.receive() }
            }
        }
    }

    fun save(wishes: List<SaveWish>) {
        val s = store ?: return
        scope.launch {
            gone.clear()
            s.add(wishes)
            wake.trySend(Unit)
        }
    }

    fun remove(numbers: Set<Long>) {
        val s = store ?: return
        scope.launch {
            s.remove(numbers)
            wake.trySend(Unit)
        }
    }

    fun removeAll() = remove(songs.mapTo(HashSet()) { it.n })
}
