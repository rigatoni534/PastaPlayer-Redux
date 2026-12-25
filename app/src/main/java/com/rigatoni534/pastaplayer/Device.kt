package com.rigatoni534.pastaplayer

import android.os.Build
import androidx.compose.foundation.lazy.LazyListScope

/** What the app is running on, for the few places that differ. The PC version has its own. */
object Device {
    const val isPc = false

    /** What to call it: "on your phone". */
    const val name = "phone"

    val system: String get() = "Android ${Build.VERSION.RELEASE}"
}

/** Settings about where music is found. Android looks everywhere by itself. */
@Suppress("UnusedReceiverParameter")
internal fun LazyListScope.musicPlaces() = Unit
