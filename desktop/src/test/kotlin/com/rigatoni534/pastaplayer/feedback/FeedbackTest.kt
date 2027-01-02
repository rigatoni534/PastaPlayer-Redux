package com.rigatoni534.pastaplayer.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.rigatoni534.pastaplayer.PastaPlayerApp
import com.rigatoni534.pastaplayer.Shots
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTest {
    private val title = "Enjoying PastaPlayer?"
    private var now by mutableStateOf(AppSettings(dynamicColor = false))

    private fun popup(inUse: Boolean) = Shots.Scene(800, 800, 1f) {
        PastaPlayerTheme(now) { FeedbackPopup(now, { change -> now = change(now) }, inUse) }
    }

    /** Lets real time go by: that's what the popup waits in. */
    private fun Shots.Scene.pass(ms: Long) {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) frame()
    }

    @Test fun asksNowAndThen() {
        popup(inUse = true).use {
            it.pass(1_000)
            assertNull("It waits a moment", it.find(title))
            it.pass(FeedbackAfter)
            assertNotNull(it.find(title))
            assertTrue(System.currentTimeMillis() - now.feedbackAskedAt in 0..60_000)
            it.clickOn("Close")
            it.frame(1_000)
            assertNull(it.find(title))
        }
        popup(inUse = true).use {
            it.pass(FeedbackAfter + 1_000)
            assertNull("It doesn't ask again yet", it.find(title))
        }
        now = now.copy(feedbackAskedAt = now.feedbackAskedAt - FeedbackEvery)
        popup(inUse = true).use {
            it.pass(FeedbackAfter + 1_000)
            assertNotNull("It asks again in time", it.find(title))
            it.clickOn("Don't ask again")
            it.frame(1_000)
            assertNull(it.find(title))
            assertFalse(now.feedback)
        }
        now = now.copy(feedbackAskedAt = 0L)
        popup(inUse = true).use {
            it.pass(FeedbackAfter + 1_000)
            assertNull("It was told not to", it.find(title))
        }
    }

    @Test fun notTheFirstTime() = popup(inUse = false).use {
        it.pass(FeedbackAfter + 1_000)
        assertNull(it.find(title))
        assertEquals(0L, now.feedbackAskedAt)
    }

    @Test fun twiceAMonth() {
        val day = 24L * 60 * 60 * 1000
        val last = 1_000 * day
        assertEquals(0L, feedbackIn(0L, last))
        assertEquals(15 * day, feedbackIn(last, last))
        assertEquals(day, feedbackIn(last, last + 14 * day))
        assertEquals(0L, feedbackIn(last, last + 40 * day))
        assertEquals("The clock was set back", 0L, feedbackIn(last, last - 100 * day))
    }

    @Test fun everyFormIsThere() {
        val forms = generateSequence(File("").absoluteFile) { it.parentFile }.map { it.resolve(".github/ISSUE_TEMPLATE") }.first { it.isDirectory }
        for (f in Feedback.entries) assertTrue(f.form, forms.resolve(f.form).isFile)
    }

    @Test fun pictures() {
        Shots.only()
        Shots.library()
        val dark = AppSettings(setupDone = true, dynamicColor = false, themeMode = ThemeMode.Dark)
        val looks = mapOf(
            "dark" to dark, "light" to dark.copy(themeMode = ThemeMode.Light),
            "frosted" to dark.copy(frostedGlass = true), "liquid" to dark.copy(liquidGlass = true, themeMode = ThemeMode.Light),
        )
        for ((name, look) in looks) for (pc in listOf(false, true)) {
            now = look
            val app = if (pc) Shots.Scene(1400, 860, 1f) { PastaPlayerApp(now) { change -> now = change(now) } }
                else Shots.Scene(822, 1782, 2f) { PastaPlayerApp(now) { change -> now = change(now) } }
            app.use {
                it.pass(FeedbackAfter + 1_500)
                it.frame(800)
                it.save("feedback-${if (pc) "pc" else "phone"}-$name")
            }
        }
        // As on a TV: 960 x 540 dp.
        Shots.Scene(1920, 1080, 2f) {
            PastaPlayerTheme(dark) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { FeedbackDialog(tv = true, onNever = {}) {} } }
        }.use {
            it.frame(1_500)
            it.save("feedback-tv-bug")
            it.clickOn("Request a feature")
            it.frame(1_000)
            it.save("feedback-tv-feature")
        }
    }
}
