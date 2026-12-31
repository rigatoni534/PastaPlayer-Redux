@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.springAt
import com.rigatoni534.pastaplayer.ui.theme.SystemFontFamily
import com.rigatoni534.pastaplayer.ui.theme.SystemFontName
import com.rigatoni534.pastaplayer.ui.theme.rememberGoogleFont
import kotlinx.coroutines.delay

/* Little pictures of what a setting does. */

/** A card, a button and a cover, as round as [roundness] makes them. */
@Composable
internal fun CornersPreview(roundness: Float) {
    val c = MaterialTheme.colorScheme
    // Not through rounded(): this shows what's under the finger, before it's stored.
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).background(c.primaryContainer, RoundedCornerShape((12 * roundness).dp)))
        Column(
            Modifier.width(120.dp).height(56.dp).background(c.surfaceContainerHighest, RoundedCornerShape((20 * roundness).dp)).padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.width(80.dp).height(8.dp).background(c.onSurfaceVariant.copy(alpha = 0.6f), CircleShape))
            Box(Modifier.width(52.dp).height(8.dp).background(c.onSurfaceVariant.copy(alpha = 0.35f), CircleShape))
        }
        Box(Modifier.width(64.dp).height(36.dp).background(c.primary, RoundedCornerShape((14 * roundness).dp)))
    }
}

/** A shape that goes to and fro, moving the way [motion] says. */
@Composable
internal fun MotionPreview(motion: Float) {
    var over by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_300)
            over = !over
        }
    }
    val at by animateFloatAsState(if (over) 1f else 0f, springAt(motion, 0.6f, 260f), label = "motionPreview")
    val c = MaterialTheme.colorScheme
    val shape = MaterialShapes.Cookie9Sided.toShape()
    BoxWithConstraints(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.CenterStart) {
        // Room at both ends to overshoot into.
        val run = (maxWidth - 72.dp).coerceAtLeast(0.dp)
        Box(Modifier.fillMaxWidth().height(6.dp).background(c.surfaceContainerHighest, CircleShape))
        Box(Modifier.offset(x = 18.dp + run * at).size(36.dp).background(c.primary, shape))
    }
}

@Composable
private fun buttonShape(shape: ButtonShape, play: Boolean): Shape = when (shape) {
    ButtonShape.Standard -> if (play) rounded(20.dp) else CircleShape
    ButtonShape.Circle -> CircleShape
    ButtonShape.Square -> rounded(10.dp)
    ButtonShape.Cookie -> MaterialShapes.Cookie9Sided.toShape()
    ButtonShape.Pill -> CircleShape
}

private fun PlayerButton.picture(): Int = when (this) {
    PlayerButton.Shuffle -> R.drawable.ms_shuffle
    PlayerButton.Previous -> R.drawable.ms_skip_previous_fill
    PlayerButton.Play -> R.drawable.ms_play_arrow_fill
    PlayerButton.Next -> R.drawable.ms_skip_next_fill
    PlayerButton.Repeat -> R.drawable.ms_repeat
    PlayerButton.Favorite -> R.drawable.ms_favorite
    PlayerButton.Lyrics -> R.drawable.ms_lyrics
    PlayerButton.Queue -> R.drawable.ms_queue_music
    PlayerButton.Output -> R.drawable.ms_speaker
    PlayerButton.SleepTimer -> R.drawable.ms_bedtime
    PlayerButton.Share -> R.drawable.ms_share
    PlayerButton.Equalizer -> R.drawable.ms_equalizer
}

/** The first few of the player's buttons, in their order, size and shape. */
@Composable
internal fun ButtonsPreview(settings: AppSettings) {
    val c = MaterialTheme.colorScheme
    Group(GroupPosition.Single) {
        // Fewer fit the bigger they are.
        val all = settings.playerButtons.filter { it.on }.map { it.button }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val size = 44.dp * settings.playerButtonSize
            val wide = if (settings.playerButtonShape == ButtonShape.Pill) size * 1.4f else size
            val fit = ((maxWidth + 8.dp) / (wide + 8.dp)).toInt().coerceAtLeast(1)
            Row(
                Modifier.fillMaxWidth().height(76.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (button in all.take(fit)) {
                    val play = button == PlayerButton.Play
                    Box(
                        Modifier.width(wide).height(size).background(if (play) c.primary else c.secondaryContainer, buttonShape(settings.playerButtonShape, play)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(button.picture()), null, Modifier.size(size * 0.5f), tint = if (play) c.onPrimary else c.onSecondaryContainer)
                    }
                }
            }
        }
    }
}

/** Three made-up lines, set the way the lyrics will be: one sung, one being sung, one to come. */
@Composable
internal fun LyricsPreview(settings: AppSettings) {
    val c = MaterialTheme.colorScheme
    val name = settings.lyricsFont ?: settings.fontName
    val family = if (name == null) null else if (name == SystemFontName) SystemFontFamily ?: FontFamily.Default else rememberGoogleFont(name)
    val style = MaterialTheme.typography.headlineSmall.let {
        it.copy(
            fontFamily = family ?: it.fontFamily,
            fontWeight = FontWeight(settings.lyricsWeight ?: 700),
            fontSize = it.fontSize * settings.lyricsSize,
            lineHeight = it.lineHeight * settings.lyricsSize,
        )
    }
    val align = when (settings.lyricsAlign) {
        LyricsAlign.Start -> TextAlign.Start
        LyricsAlign.Center -> TextAlign.Center
        LyricsAlign.End -> TextAlign.End
    }
    val sung = settings.lyricsSungColor?.let { Color(it) } ?: c.onSurface
    val upcoming = settings.lyricsUpcomingColor?.let { Color(it) } ?: c.onSurface.copy(alpha = 0.38f)
    Group(GroupPosition.Single) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp * settings.lyricsSpacing)) {
            Text("Steam on the window", Modifier.fillMaxWidth(), color = sung.copy(alpha = 0.55f), style = style, textAlign = align)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = when (settings.lyricsAlign) {
                    LyricsAlign.Start -> Arrangement.Start
                    LyricsAlign.Center -> Arrangement.Center
                    LyricsAlign.End -> Arrangement.End
                },
            ) {
                Text("salt in the ", color = sung, style = style)
                Text("water", color = upcoming, style = style)
            }
            Text("(slowly, slowly)", Modifier.fillMaxWidth(), color = settings.lyricsBackingColor?.let { Color(it) } ?: c.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = family ?: MaterialTheme.typography.titleMedium.fontFamily), textAlign = align)
            Text("Supper's nearly ready", Modifier.fillMaxWidth(), color = upcoming, style = style, textAlign = align)
        }
    }
}

/** A made-up song's row, with what rows show and how tightly they're packed. */
@Composable
internal fun RowPreview(settings: AppSettings) {
    val c = MaterialTheme.colorScheme
    val (pad, art) = when (settings.libraryDensity) {
        LibraryDensity.Compact -> 0.dp to 40.dp
        LibraryDensity.Normal -> 2.dp to 50.dp
        LibraryDensity.Roomy -> 8.dp to 60.dp
    }
    val shows = settings.rowShows
    Group(GroupPosition.Single) {
        for ((title, album) in listOf("Paper Boats" to "Low Tide", "A Very Long Song Title That Has To Be Cut Short Somewhere" to "Kitchen Radio")) {
            Row(Modifier.fillMaxWidth().padding(vertical = pad + 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (RowPart.Cover in shows) {
                    Box(Modifier.size(art).clip(rounded(12.dp)).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ms_music_note), null, Modifier.size(art / 2), tint = c.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = listOfNotNull("The Ladles".takeIf { RowPart.Artist in shows }, album.takeIf { RowPart.Album in shows }).joinToString(" • ")
                    if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (RowPart.Plays in shows) Text("12 plays", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                if (RowPart.Favorite in shows) Icon(painterResource(R.drawable.ms_favorite_fill), null, Modifier.padding(start = 10.dp).size(18.dp), tint = c.primary)
                if (RowPart.Length in shows) Text("3:12", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
        }
    }
}
