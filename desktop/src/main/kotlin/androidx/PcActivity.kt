@file:Suppress("UNUSED_PARAMETER", "unused")

package androidx.activity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** A moment of a back swipe. PCs don't have those; back is a key (Esc), or the mouse's back button. */
class BackEventCompat(val progress: Float, val swipeEdge: Int) {
    companion object {
        const val EDGE_LEFT = 0
        const val EDGE_RIGHT = 1
    }
}

/** Who wants to know about back: the last one that's switched on gets it. */
object PcBack {
    internal class Entry(val scope: CoroutineScope, var enabled: Boolean, var onBack: suspend (Flow<BackEventCompat>) -> Unit)

    internal val entries = ArrayList<Entry>()

    /** Goes back, if there's anywhere to go. */
    fun press(): Boolean {
        val top = entries.lastOrNull { it.enabled } ?: return false
        top.scope.launch { top.onBack(emptyFlow()) }
        return true
    }
}
