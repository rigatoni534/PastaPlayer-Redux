package com.rigatoni534.pastaplayer

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import org.junit.Assert.assertEquals
import org.junit.Test

class BackStateTest {
    @Test
    fun `a page keeps what's on it under another, and one that's been left starts over`() {
        var page by mutableStateOf("list")
        // What each page remembers: the number it got when it was first shown.
        val seen = HashMap<String, Int>()
        var next = 0
        val scene = ImageComposeScene(200, 200) {
            PredictiveBackHost(page, "list", page != "list", { page = "list" }, transitionSpec = { EnterTransition.None togetherWith ExitTransition.None }) { p ->
                seen[p] = rememberSaveable { ++next }
            }
        }
        var time = 0L
        fun go(to: String) {
            page = to
            repeat(5) { time += 16_000_000; scene.render(time) }
        }
        try {
            go("list")
            go("album")
            assertEquals(2, seen["album"])
            go("list")
            assertEquals(1, seen["list"])
            go("album")
            assertEquals(3, seen["album"])
            go("list")
            assertEquals(1, seen["list"])
        } finally {
            scene.close()
        }
    }
}
