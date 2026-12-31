@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.ui.popWhen
import com.rigatoni534.pastaplayer.ui.leans
import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.playback.Outputs
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playback.Tempo
import com.rigatoni534.pastaplayer.playlists.FavoriteButton
import com.rigatoni534.pastaplayer.playlists.toggleFavorite
import com.rigatoni534.pastaplayer.settings.ButtonShape
import com.rigatoni534.pastaplayer.settings.PlayerButton
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.sync.OutputChip
import com.rigatoni534.pastaplayer.ui.MarqueeText
import com.rigatoni534.pastaplayer.ui.SlideSqueeze
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.glass.DropdownMenu
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the player's buttons look like and open. */
internal class ButtonsLook(
    val scale: Float,
    val shape: ButtonShape,
    val onTimer: () -> Unit,
    val onOutput: () -> Unit,
    val onShare: () -> Unit,
    /** Null where there's no equalizer to open. */
    val onEqualizer: (() -> Unit)?,
) {
    /** As designed: every button its own way. */
    val plain: Boolean get() = shape == ButtonShape.Standard && scale == 1f
}

/** The title and the artist, lined up [align]: "left", "center" or "right". */
@Composable
internal fun SongTitle(item: MediaItem, align: String, size: BlockSize, modifier: Modifier) {
    val way = PlayerController.direction
    val side = when (align) {
        "left" -> Alignment.Start
        "right" -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val text = when (align) {
        "left" -> TextAlign.Start
        "right" -> TextAlign.End
        else -> TextAlign.Center
    }
    val type = MaterialTheme.typography
    val title = when (size) {
        BlockSize.Small -> type.titleMediumEmphasized
        BlockSize.Normal -> type.titleLargeEmphasized
        BlockSize.Large -> type.headlineSmallEmphasized
    }
    val artist = when (size) {
        BlockSize.Small -> type.bodySmall
        BlockSize.Normal -> type.titleSmall
        BlockSize.Large -> type.titleMedium
    }
    Column(modifier, horizontalAlignment = side) {
        // The same song starting over (Loop 1) is the same item, so its title stays put.
        SlideSqueeze(item, { it.mediaId }, way, Modifier.fillMaxWidth()) {
            MarqueeText(it.title, style = title, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), align = text)
        }
        SlideSqueeze(item.artist, { it }, way, Modifier.fillMaxWidth()) {
            MarqueeText(it, style = artist, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth(), align = text)
        }
    }
}

/** The seek bar with the times under it, and [buttons] between the two times. */
@Composable
internal fun SeekBlock(item: MediaItem, beat: Boolean, wavy: Boolean, buttons: List<PlayerButton>, look: ButtonsLook) {
    val position by PlayerController.rememberPosition()
    val duration = PlayerController.duration.coerceAtLeast(1L)
    val haptics = rememberHaptics()
    // While dragging, the bar follows the finger; the song only jumps when you let go.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    val context = LocalContext.current
    if (beat) LaunchedEffect(item.mediaId) {
        item.mediaId.toLongOrNull()?.let { Tempo.find(context, item.mediaId, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it)) }
    }
    Column(Modifier.fillMaxWidth()) {
        WavySeekBar(
            fraction = fraction,
            playing = PlayerController.isPlaying && dragging == null,
            onDrag = {
                // A tick at every fortieth of the song.
                if ((it * 40).toInt() != (fraction * 40).toInt()) haptics.tick()
                dragging = it
            },
            onSeek = {
                PlayerController.seekTo((it * duration).toLong())
                dragging = null
            },
            bpm = if (beat) Tempo.of(item.mediaId) else null,
            wavy = wavy,
        )
        val style = MaterialTheme.typography.labelMedium
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Room for a time at each end.
            val shown = visibleButtons(buttons.size, (maxWidth - 88.dp).value, 47f * look.scale)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(formatDuration((fraction * duration).toLong()), style = style, color = muted, modifier = Modifier.weight(1f))
                for (b in buttons.take(shown)) key(b) { RowButton(b, item, look) }
                if (shown < buttons.size) MoreButtons(buttons.drop(shown), item, look)
                Text(formatDuration(PlayerController.duration), style = style, color = muted, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** The small buttons in a row of their own, wrapping onto more if they need to. */
@Composable
internal fun ButtonsRow(buttons: List<PlayerButton>, item: MediaItem, look: ButtonsLook) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (look.plain) 0.dp else 8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (b in buttons) key(b) { RowButton(b, item, look) }
    }
}

private fun iconOf(b: PlayerButton): Int = when (b) {
    PlayerButton.Shuffle -> R.drawable.ms_shuffle
    PlayerButton.Repeat -> R.drawable.ms_repeat
    PlayerButton.SleepTimer -> R.drawable.ms_bedtime
    PlayerButton.Output -> R.drawable.ms_speaker
    PlayerButton.Share -> R.drawable.ms_share
    PlayerButton.Equalizer -> R.drawable.ms_equalizer
    PlayerButton.Favorite -> R.drawable.ms_favorite
    PlayerButton.Lyrics -> R.drawable.ms_lyrics
    PlayerButton.Queue -> R.drawable.ms_queue_music
    PlayerButton.Previous -> R.drawable.ms_skip_previous_fill
    PlayerButton.Play -> R.drawable.ms_play_arrow_fill
    PlayerButton.Next -> R.drawable.ms_skip_next_fill
}

private fun actionOf(b: PlayerButton, look: ButtonsLook): () -> Unit = when (b) {
    PlayerButton.Shuffle -> PlayerController::toggleShuffle
    PlayerButton.Repeat -> PlayerController::cycleRepeat
    PlayerButton.SleepTimer -> look.onTimer
    PlayerButton.Output -> look.onOutput
    PlayerButton.Share -> look.onShare
    PlayerButton.Equalizer -> look.onEqualizer ?: {}
    else -> ({})
}

/** One of the small buttons. */
@Composable
private fun RowButton(b: PlayerButton, item: MediaItem, look: ButtonsLook) {
    val c = MaterialTheme.colorScheme
    val muted = c.onSurfaceVariant
    val haptics = rememberHaptics()
    val click = actionOf(b, look).let { act -> { haptics.tap(); act() } }
    if (b == PlayerButton.Favorite) {
        if (look.plain) FavoriteButton(item, muted, iconSize = 22.dp)
        else FavoriteButton(
            item, muted,
            iconSize = 20.dp * look.scale,
            width = (if (look.shape == ButtonShape.Pill) 56.dp else 44.dp) * look.scale,
            height = 44.dp * look.scale,
            shape = if (look.shape == ButtonShape.Standard) androidx.compose.foundation.shape.CircleShape else pickedShape(look.shape, false, 44.dp * look.scale),
            background = if (look.shape == ButtonShape.Standard) androidx.compose.ui.graphics.Color.Transparent else c.surfaceContainerHighest.copy(alpha = 0.7f),
        )
        return
    }
    // As designed, the sleep timer counts down and the output shows where it plays.
    if (look.plain && b == PlayerButton.SleepTimer) return SleepTimerChip(click)
    if (look.plain && b == PlayerButton.Output) return OutputChip(click)
    val on = when (b) {
        PlayerButton.Shuffle -> PlayerController.shuffle
        PlayerButton.Repeat -> PlayerController.repeat != Player.REPEAT_MODE_OFF
        else -> false
    }
    val label = when (b) {
        PlayerButton.Output -> "Where it plays"
        PlayerButton.Repeat -> repeatLabel(PlayerController.repeat)
        else -> b.label
    }
    val icon = if (b == PlayerButton.Repeat && PlayerController.repeat == Player.REPEAT_MODE_ONE) R.drawable.ms_repeat_one else iconOf(b)
    val content = @Composable { Icon(painterResource(icon), label, Modifier.size(18.dp * look.scale).popWhen(if (on) icon else 0, pops = on), tint = if (on) c.primary else muted) }
    val kick = when (b) {
        PlayerButton.Previous -> Modifier.leans(-1)
        PlayerButton.Next -> Modifier.leans(1)
        else -> Modifier
    }
    Box(kick) { if (look.plain) {
        Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(onClickLabel = label, onClick = click).size(48.dp, 40.dp), contentAlignment = Alignment.Center) { content() }
    } else {
        ShapedButton(look.shape, 44.dp * look.scale, click, label = label, icon = content)
    } }
}

/** The ones there's no room for. */
@Composable
private fun MoreButtons(buttons: List<PlayerButton>, item: MediaItem, look: ButtonsLook) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val context = LocalContext.current
    Box {
        Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(onClickLabel = "More") { haptics.tap(); open = true }.size(44.dp * look.scale, 40.dp * look.scale), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ms_more_horiz), "More", Modifier.size(18.dp * look.scale), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }) {
            for (b in buttons) DropdownMenuItem(
                text = { Text(b.label) },
                leadingIcon = { Icon(painterResource(iconOf(b)), null) },
                onClick = {
                    haptics.tap()
                    open = false
                    if (b == PlayerButton.Favorite) toggleFavorite(context, item) else actionOf(b, look)()
                },
            )
        }
    }
}

/** What comes after this song. A tap opens the whole queue. */
@Composable
internal fun UpNextBlock(onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val queue = PlayerController.queue
    val next = queue.getOrNull(queue.indexOfFirst { it.index == PlayerController.currentIndex } + 1)?.item
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().clip(rounded(20.dp)).background(c.surfaceContainerHighest.copy(alpha = 0.6f))
            .clickable(onClickLabel = "Up next") { haptics.tap(); onOpen() }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(next?.cover, Modifier.size(40.dp), rounded(12.dp), iconSize = 18.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Up next", style = MaterialTheme.typography.labelMedium, color = c.primary)
            Text(
                if (next == null) "This is the last song" else if (next.artist.isEmpty()) next.title else "${next.title} · ${next.artist}",
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(painterResource(R.drawable.ms_queue_music), null, Modifier.padding(end = 8.dp).size(20.dp), tint = c.onSurfaceVariant)
    }
}

/** Where it's playing, with a tap to move it. Shaped like the cover. */
@Composable
internal fun PlayingOnBlock(onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    LaunchedEffect(Unit) { Outputs.watch(context) }
    val chosen = Outputs.all.firstOrNull { it.id == Outputs.chosen }
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().clip(playingOnShape()).background(c.surfaceContainerHighest.copy(alpha = 0.6f))
            .clickable(onClickLabel = "Where it plays") { haptics.tap(); onOpen() }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(playingOnArtShape()).background(c.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(chosen?.kind?.icon ?: R.drawable.ms_speaker), null, Modifier.size(22.dp), tint = c.onPrimaryContainer)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Playing on", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            Text(chosen?.name ?: "This ${Device.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What's known about the song: its album, year, format, length and how often it's been played. */
@Composable
internal fun DetailsBlock(item: MediaItem) {
    val context = LocalContext.current
    val id = item.mediaId.toLongOrNull()
    val format by produceState<String?>(null, item.mediaId) { value = withContext(Dispatchers.IO) { formatOf(context, id) } }
    val plays by produceState(0, item.mediaId, ListeningStats.version) {
        value = if (id == null) 0 else runCatching { ListeningStats.mostPlayed(context, 100_000).firstOrNull { it.songId == id }?.plays }.getOrNull() ?: 0
    }
    val parts = listOfNotNull(
        item.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotEmpty() },
        item.mediaMetadata.releaseYear?.toString(),
        format,
        item.mediaMetadata.durationMs?.takeIf { it > 0 }?.let(::formatDuration),
        if (plays == 1) "Played once" else if (plays > 1) "Played $plays times" else null,
    )
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
}

/** "FLAC", "MP3": from the file's name. */
private fun formatOf(context: Context, id: Long?): String? {
    if (id == null) return null
    return runCatching {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0).substringAfterLast('.', "").takeIf { it.length in 1..5 }?.uppercase() else null
        }
    }.getOrNull()
}
