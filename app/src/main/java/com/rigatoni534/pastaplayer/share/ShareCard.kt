@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.share

import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.lyrics.CarbonaraLyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.lyrics.LyricsStage
import com.rigatoni534.pastaplayer.lyrics.SyncedLyrics
import kotlin.math.sin

/** What a shared picture or video says about a song. */
class ShareSong(val title: String, val artist: String, val album: String?, val cover: ImageBitmap?)

/** How wide what's shared is laid out, whatever size it comes out at. It's 3 tall for 4 wide. */
private const val Wide = 480f

/** Lays [content] out the same at any size: a small preview, or the full picture. */
@Composable
fun ShareFrame(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = remember(constraints.maxWidth) { Density(constraints.maxWidth / Wide, 1f) }
        CompositionLocalProvider(LocalDensity provides density) { content() }
    }
}

/**
 * A song on its own, or with some [lines] of its lyrics, in the colours of its cover and Material 3
 * Expressive's shapes. [time] is in seconds, for the shapes to move by in a video.
 */
@Composable
fun ShareCard(song: ShareSong, lines: List<String>, time: () -> Float) {
    val c = MaterialTheme.colorScheme
    Backdrop(time) {
        if (lines.isEmpty()) {
            Row(Modifier.fillMaxSize().padding(32.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song.cover, 224.dp, RoundedCornerShape(40.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.headlineMediumEmphasized, fontWeight = FontWeight.Bold, color = c.onSurface, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    Text(song.artist, style = MaterialTheme.typography.titleLarge, color = c.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    song.album?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(it, style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(20.dp))
                    Signature()
                }
            }
        } else Row(Modifier.fillMaxSize().padding(28.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Side(song)
            Lines(lines, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** The picked lines, as big as all of them fit. */
@Composable
private fun Lines(lines: List<String>, modifier: Modifier) {
    val style = MaterialTheme.typography.headlineMediumEmphasized.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        fun at(size: Int) = style.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp)
        fun gap(size: Int) = (size * 0.45f).dp
        val size = remember(lines, constraints, style, density) {
            val wide = Constraints(maxWidth = constraints.maxWidth)
            (32 downTo 11).firstOrNull { size ->
                val high = lines.sumOf { measurer.measure(it, at(size), constraints = wide).size.height }
                high + with(density) { gap(size).toPx() } * (lines.size - 1) <= constraints.maxHeight
            } ?: 10
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap(size))) {
            lines.forEach { Text(it, style = at(size)) }
        }
    }
}

/** The lyrics moving as they do in the app, for a video: [position] is where in the song it is, in milliseconds. */
@Composable
fun ShareLyricsClip(song: ShareSong, lyrics: CarbonaraLyrics, glow: Boolean, position: State<Long>) {
    Backdrop({ position.value / 1000f }) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.padding(start = 28.dp, top = 28.dp, bottom = 28.dp)) { Side(song) }
            // Faded at the sides, or the glow would end in a straight edge there.
            val stage = remember { LyricsStage(side = 24.dp) }
            LaunchedEffect(stage, stage.motion.moving) { stage.motion.run() }
            Box(Modifier.weight(1f).fillMaxHeight().padding(start = 4.dp)) {
                SyncedLyrics(lyrics, LyricsPrefs(glow = glow), position, stage, 44.dp, 0.dp, 0.dp, false, Modifier.fillMaxSize(), sourced = false)
            }
        }
    }
}

/** The song beside its lyrics: its cover, what it's called and who it's by. */
@Composable
private fun Side(song: ShareSong) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.width(144.dp).fillMaxHeight()) {
        Cover(song.cover, 144.dp, RoundedCornerShape(28.dp))
        Spacer(Modifier.height(14.dp))
        Text(song.title, style = MaterialTheme.typography.titleMediumEmphasized, fontWeight = FontWeight.Bold, color = c.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(song.artist, style = MaterialTheme.typography.titleSmall, color = c.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        Signature()
    }
}

@Composable
private fun Backdrop(time: () -> Float, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val floor = c.surface.copy(alpha = 1f)
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(floor, c.primaryContainer, 0.6f), floor, lerp(floor, c.tertiaryContainer, 0.4f))))) {
        Blob(MaterialShapes.Cookie9Sided.toShape(), c.primary.copy(alpha = 0.26f), 240.dp, (-90).dp, (-100).dp, 7f, 0f, time)
        Blob(MaterialShapes.SoftBurst.toShape(), c.tertiary.copy(alpha = 0.24f), 190.dp, 372.dp, (-56).dp, -11f, 1.7f, time)
        Blob(MaterialShapes.Clover4Leaf.toShape(), c.secondary.copy(alpha = 0.24f), 210.dp, (-84).dp, 236.dp, 9f, 3.1f, time)
        Blob(MaterialShapes.Flower.toShape(), c.primary.copy(alpha = 0.2f), 220.dp, 330.dp, 226.dp, -6f, 4.4f, time)
        Blob(MaterialShapes.Sunny.toShape(), c.tertiary.copy(alpha = 0.3f), 56.dp, 252.dp, 16.dp, 22f, 2.3f, time)
        CompositionLocalProvider(LocalContentColor provides c.onSurface) { content() }
    }
}

/** A shape that turns, bobs and breathes. */
@Composable
private fun Blob(shape: Shape, color: Color, size: Dp, x: Dp, y: Dp, turn: Float, phase: Float, time: () -> Float) {
    Box(
        Modifier
            .offset(x, y)
            .size(size)
            .graphicsLayer {
                val t = time()
                rotationZ = t * turn + phase * 20f
                translationY = sin(t * 0.9f + phase) * 16.dp.toPx()
                val s = 1f + 0.07f * sin(t * 1.6f + phase * 2)
                scaleX = s
                scaleY = s
            }
            .background(color, shape),
    )
}

@Composable
private fun Cover(cover: ImageBitmap?, size: Dp, shape: Shape) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(size).shadow(size / 12, shape).clip(shape).background(c.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (cover != null) Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(size / 2.5f), tint = c.onSurfaceVariant)
    }
}

@Composable
private fun Signature() {
    val c = MaterialTheme.colorScheme
    Row(Modifier.background(c.primaryContainer, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(16.dp), tint = c.onPrimaryContainer)
        Text("PastaPlayer", style = MaterialTheme.typography.labelLarge, color = c.onPrimaryContainer, maxLines = 1, softWrap = false)
    }
}
