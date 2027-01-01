package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.withLayout
import com.rigatoni534.pastaplayer.lyrics.LyricsMode
import com.rigatoni534.pastaplayer.player.LyricsStarts
import com.rigatoni534.pastaplayer.player.PlayerStarts
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ButtonShape
import com.rigatoni534.pastaplayer.settings.LyricsAlign
import com.rigatoni534.pastaplayer.settings.LyricsWordStyle
import com.rigatoni534.pastaplayer.settings.ThemeMode
import org.junit.Test

/**
 * The player and its lyrics in their layouts. `default` must look like the player did before blocks:
 * to compare, run [AppShots] on the commit before them and put its phone-player.png beside this one.
 */
class PlayerShots {
    private val base = AppSettings(setupDone = true, dynamicColor = false, themeMode = ThemeMode.Dark)

    /** Opens the player from the mini player, and takes its picture. */
    private fun shot(name: String, settings: AppSettings = base, width: Int = 411, height: Int = 891, lyrics: Boolean = false, edit: Boolean = false) {
        Shots.ui { LyricsMode.open = lyrics }
        // A PC window: a tall one looks like the phone, a wide one puts things side by side.
        Shots.app(settings, width, height, if (width > 1000) 1f else 2f).use {
            it.frame(1_500)
            val d = if (width > 1000) 1f else 2f
            // The mini player: above the tab bar, or along the bottom beside the rail.
            it.tap(width * d * 0.3f, (height - if (width >= 840 && width > height) 42 else 120) * d)
            it.frame(1_500)
            // The edit button, beside the one that closes the player.
            if (edit) {
                it.tap(82f * d, 32f * d)
                it.frame(800)
            }
            it.save("player-$name")
        }
        Shots.ui { LyricsMode.open = false }
    }

    @Test fun layouts() {
        Shots.only()
        Shots.song()
        shot("default")
        shot("default-light", base.copy(themeMode = ThemeMode.Light))
        shot("default-glass", base.copy(liquidGlass = true))
        for (start in PlayerStarts.drop(1)) shot(start.name.lowercase().replace(' ', '-'), base.withLayout(ScreenId.NowPlaying, start.layout))
    }

    @Test fun sizes() {
        Shots.only()
        Shots.song()
        shot("small", width = 360, height = 640)
        shot("tiny-everything", base.copy(playerButtonSize = 1.6f), width = 320, height = 560)
        shot("short-wide", width = 800, height = 420)
        shot("wide", width = 1400, height = 860)
        shot("wide-lyrics", width = 1400, height = 860, lyrics = true)
        for (shape in ButtonShape.entries.drop(1)) shot("buttons-${shape.name.lowercase()}", base.copy(playerButtonShape = shape))
    }

    @Test fun lyrics() {
        Shots.only()
        Shots.song("A Pinch")
        // Made-up lines for it, in a folder of their own.
        val folder = java.nio.file.Files.createTempDirectory("pasta-lyrics").toFile()
        java.io.File(folder, "A Pinch.lrc").writeText(
            """
            [00:20.00]Steam is rising off the stove
            [00:24.50]and every window starts to sing
            [00:28.50]salt the water, let it roll (let it roll)
            [00:33.00]twirl it slowly on the fork
            [00:37.50]stay a while, the night is warm
            [00:42.00]we can clean it up tomorrow
            """.trimIndent(),
        )
        val base = base.copy(lyricsFolder = folder.toURI().toString())
        for (style in LyricsWordStyle.entries) shot("lyrics-${style.name.lowercase()}", base.copy(lyricsWordStyle = style), lyrics = true)
        for (align in LyricsAlign.entries) shot("lyrics-${align.name.lowercase()}", base.copy(lyricsAlign = align), lyrics = true)
        shot("lyrics-colours", base.copy(lyricsSungColor = -0x2ab1, lyricsUpcomingColor = -0x7e3d1b, lyricsSpacing = 1.8f, lyricsWeight = 400), lyrics = true)
        for (start in LyricsStarts.drop(1)) shot("lyrics-" + start.name.lowercase().replace(' ', '-'), base.withLayout(ScreenId.Lyrics, start.layout), lyrics = true)
    }

    @Test fun editor() {
        Shots.only()
        Shots.song()
        shot("editor", edit = true)
        shot("editor-lyrics", lyrics = true, edit = true)
        shot("editor-wide", width = 1400, height = 860, edit = true)
    }
}
