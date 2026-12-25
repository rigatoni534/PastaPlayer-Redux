package com.rigatoni534.pastaplayer.playback

import androidx.media3.exoplayer.source.ShuffleOrder

// Media3's own is Java, so the phone's tests can write these as properties.
internal val ShuffleOrder.firstIndex get() = getFirstIndex()
internal val ShuffleOrder.lastIndex get() = getLastIndex()
