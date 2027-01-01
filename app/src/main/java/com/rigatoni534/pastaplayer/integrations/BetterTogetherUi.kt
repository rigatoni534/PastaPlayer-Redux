@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.integrations

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import com.rigatoni534.pastaplayer.ui.PlayPauseGlyph
import com.rigatoni534.pastaplayer.ui.rounded
import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.lyrics.LeadMs
import com.rigatoni534.pastaplayer.lyrics.Lyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsLoader
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.lyrics.LyricsState
import com.rigatoni534.pastaplayer.lyrics.rememberCarbonara
import com.rigatoni534.pastaplayer.lyrics.rememberLyrics
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.player.rememberCoverScheme
import com.rigatoni534.pastaplayer.settings.Group
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.keepMoving

/** How many songs PastaPlayer and an allowed Pastaboard have played together. */
object Together {
    var songs by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("together", Context.MODE_PRIVATE)

    fun load(context: Context) {
        songs = prefs(context).getInt("songs", 0)
    }

    fun add(context: Context) {
        val n = prefs(context).getInt("songs", 0) + 1
        prefs(context).edit().putInt("songs", n).apply()
        songs = n
    }
}

/**
 * The Better Widget as it sits on a home screen (Hearth's), playing what's on here: it works, and the
 * line lights up word by word. With Play together off it has no lyrics, as on the home screen.
 */
@Composable
internal fun WidgetPreview(enabled: Boolean, prefs: LyricsPrefs) {
    val item = PlayerController.current
    val cover = item?.cover
    MaterialTheme(colorScheme = rememberCoverScheme(cover), typography = MaterialTheme.typography, motionScheme = MaterialTheme.motionScheme, shapes = MaterialTheme.shapes) {
        val c = MaterialTheme.colorScheme
        Surface(shape = rounded(32.dp), color = c.surfaceContainerHigh, contentColor = c.onSurface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Record(cover)
                    Column(Modifier.weight(1f)) {
                        Text(
                            item?.mediaMetadata?.title?.toString() ?: "Ready when you are",
                            style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, modifier = Modifier.basicMarquee(),
                        )
                        Text(
                            if (item == null) "Play something to try it" else item.mediaMetadata.artist?.toString().orEmpty(),
                            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, modifier = Modifier.basicMarquee(),
                        )
                    }
                }
                if (item != null) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.CenterStart) {
                        if (enabled) key(item.mediaId) { SungLine(item, prefs) } else Note("Play together is off")
                    }
                    Seek()
                    Buttons()
                }
            }
        }
    }
}

/** The cover turns slowly in a cookie while the song plays, like a record. */
@Composable
private fun Record(cover: Uri?) {
    val playing = PlayerController.isPlaying
    var turn by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = 0L
        if (playing) keepMoving { t ->
            if (last != 0L) turn += ((t - last) / 1e9f).coerceAtMost(0.05f) * 18f
            last = t
        }
    }
    AlbumArt(cover, Modifier.size(72.dp).graphicsLayer { rotationZ = turn }, MaterialShapes.Cookie9Sided.toShape(), 30.dp)
}

/** The line being sung, each word lighting as it's reached, with the next one waiting under it. */
@Composable
private fun SungLine(item: MediaItem, prefs: LyricsPrefs) {
    val loader = rememberLyrics(item, prefs)
    when (val now = loader.state) {
        is LyricsState.Loading -> {}
        is LyricsState.Missing -> Note("No lyrics")
        is LyricsState.Found -> if (now.lyrics.synced) Words(loader, now.lyrics) else Note("Lyrics aren't timed")
    }
}

@Composable
private fun Words(loader: LyricsLoader, lyrics: Lyrics) {
    val c = MaterialTheme.colorScheme
    val position = PlayerController.rememberFramePosition()
    val synced = rememberCarbonara(loader, lyrics, position)
    val at by remember(synced) { derivedStateOf { synced.full.indexAt(position.value + LeadMs) } }
    val words = remember(synced, at) { if (at in synced.full.lines.indices) synced.timing.inLine(at) else emptyList() }
    val lit by remember(synced, words) { derivedStateOf { words.count { position.value + synced.wordLead >= it.startMs } } }
    val line = synced.full.lines.getOrNull(at)?.text.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            if (line.isBlank()) AnnotatedString("♪") else buildAnnotatedString {
                append(line)
                for (w in words.take(lit)) addStyle(SpanStyle(color = c.primary), w.from, w.to)
            },
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = if (line.isBlank()) c.primary else c.onSurface.copy(alpha = 0.4f),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        synced.full.lines.drop(at + 1).firstOrNull { !it.isBreak }?.let {
            Text(it.text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Seek() {
    val position by PlayerController.rememberPosition()
    var dragged by remember(PlayerController.current?.mediaId) { mutableStateOf<Float?>(null) }
    val duration = PlayerController.duration.coerceAtLeast(1L)
    val fraction = dragged ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    Column {
        WavySeekBar(
            fraction, PlayerController.isPlaying,
            onDrag = { dragged = it },
            onSeek = {
                dragged = null
                PlayerController.seekTo((it * duration).toLong())
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(songTime((fraction * duration).toLong()), style = style, color = muted)
            Text(songTime(duration), style = style, color = muted)
        }
    }
}

private fun songTime(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** Previous, play and next. The one that's held stretches and pushes the others aside. */
@Composable
private fun Buttons() {
    val c = MaterialTheme.colorScheme
    val playing = PlayerController.isPlaying
    Row(Modifier.fillMaxWidth().height(60.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PushButton(R.drawable.ms_skip_previous_fill, "Previous song", 1f, c.secondaryContainer, c.onSecondaryContainer, 30.dp) { PlayerController.previous() }
        // Round while it's paused, squarer while it plays.
        PushButton(
            null, null, 1.6f, c.primary, c.onPrimary, if (playing) 18.dp else 30.dp,
        ) { PlayerController.toggle() }
        PushButton(R.drawable.ms_skip_next_fill, "Next song", 1f, c.secondaryContainer, c.onSecondaryContainer, 30.dp) { PlayerController.next() }
    }
}

@Composable
private fun RowScope.PushButton(@DrawableRes icon: Int?, label: String?, share: Float, color: Color, on: Color, corner: Dp, onClick: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val width by animateFloatAsState(if (held) share * 1.25f else share, motion.fastSpatialSpec(), label = "push")
    val round by animateFloatAsState(if (held) 14f else corner.value, motion.fastSpatialSpec(), label = "corner")
    Box(
        Modifier
            .weight(width.coerceAtLeast(0.1f))
            .fillMaxHeight()
            .clip(rounded(round.coerceAtLeast(0f).dp))
            .background(color)
            .clickable(press, ripple(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // Without an icon of its own it's play and pause, which turn into each other.
        if (icon != null) Icon(painterResource(icon), label, Modifier.size(28.dp), tint = on)
        else CompositionLocalProvider(LocalContentColor provides on) { PlayPauseGlyph(PlayerController.isPlaying, 28.dp) }
    }
}

/** What they do together, the keyboard's ones each with whether Pastaboard has it on for PastaPlayer. */
@Composable
internal fun TogetherPerks(enabled: Boolean) {
    val host = CoolIntegrations.hosts.firstOrNull { it.allowed }?.takeIf { enabled }
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Perk(GroupPosition.Middle, R.drawable.ms_music_note_fill, MaterialShapes.Cookie9Sided, "Better Widget", "Hearth, PastaPlayer's sister home screen, plays, skips, seeks and sings along.", null)
        Perk(GroupPosition.Middle, R.drawable.ms_palette, MaterialShapes.Sunny, "Song colors", "The keys take on the colors of the song that's playing.", host?.songColors)
        Perk(GroupPosition.Middle, R.drawable.ms_chat_bubble, MaterialShapes.Pentagon, "Share Song", "One button types the song into a message, and can send the file too.", host?.shareSong)
        Perk(GroupPosition.Last, R.drawable.ms_lock, MaterialShapes.Cookie6Sided, "Just between them", "It all stays on your phone. Pause for good and the keyboard forgets the song.", null)
    }
}

@Composable
private fun Perk(position: GroupPosition, @DrawableRes icon: Int, shape: RoundedPolygon, title: String, body: String, on: Boolean?) {
    val c = MaterialTheme.colorScheme
    Group(position) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(shape.toShape()).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(22.dp), tint = c.onPrimaryContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            if (on != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    if (on) "On" else "Off",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) c.onPrimary else c.onSurfaceVariant,
                    modifier = Modifier.clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
