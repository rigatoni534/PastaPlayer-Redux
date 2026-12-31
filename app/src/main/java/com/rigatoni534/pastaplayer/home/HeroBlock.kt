@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.home

import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.PlayerRequests
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.artistText
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.LocalTabsCovered
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.bouncy
import com.rigatoni534.pastaplayer.ui.glass.Button
import com.rigatoni534.pastaplayer.ui.glass.FilledIconButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rememberSpin
import com.rigatoni534.pastaplayer.ui.rounded

/** What's on, big, with its controls; with nothing on, the way back into what was on last. */
@Composable
internal fun HeroBlock(block: Block, recent: List<Song>, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    val item = PlayerController.current
    if (item == null) {
        IdleHero(block, recent, onShuffle, modifier)
        return
    }
    val c = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val art = item.mediaMetadata.artworkUri
    val title = item.mediaMetadata.title?.toString() ?: "Untitled"
    val artist = item.mediaMetadata.artist?.toString().orEmpty()
    val open: () -> Unit = {
        haptics.tap()
        PlayerRequests.open++
    }
    Surface(onClick = open, modifier = modifier.fillMaxWidth(), shape = rounded(36.dp), color = c.surfaceContainerHigh) {
        when {
            block.size == BlockSize.Small -> Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(art, Modifier.size(72.dp), rounded(24.dp), iconSize = 28.dp)
                Names(title, artist, Modifier.weight(1f).padding(horizontal = 14.dp))
                PlayButton(small = true)
                IconButton(onClick = { haptics.tap(); PlayerController.next() }) { Icon(painterResource(R.drawable.ms_skip_next_fill), "Next song") }
            }
            block.option(HomeLayout.HeroLook) == "shape" -> Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SpinningCover(art, if (block.size == BlockSize.Large) 148 else 108)
                    Spacer(Modifier.width(18.dp))
                    Names(title, artist, Modifier.weight(1f), big = true)
                }
                Spacer(Modifier.height(8.dp))
                Seek()
                Controls()
            }
            else -> Column {
                Box(Modifier.fillMaxWidth().height(if (block.size == BlockSize.Large) 300.dp else 200.dp)) {
                    AlbumArt(art, Modifier.fillMaxSize(), rounded(36.dp), iconSize = 72.dp)
                    // Dark at the foot, so the names read over any cover.
                    Box(Modifier.fillMaxSize().clip(rounded(36.dp)).background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
                    Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineMediumEmphasized, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(artist, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                    Seek()
                    Controls()
                }
            }
        }
    }
}

@Composable
private fun Names(title: String, artist: String, modifier: Modifier, big: Boolean = false) = Column(modifier) {
    Text(
        title, maxLines = if (big) 3 else 1, overflow = TextOverflow.Ellipsis,
        style = if (big) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.titleMediumEmphasized,
    )
    Text(artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The cover in a cookie, turning while the music goes. */
@Composable
private fun SpinningCover(art: Uri?, size: Int) {
    val spin = rememberSpin(PlayerController.isPlaying && !Device.isTv && !LocalTabsCovered.current, periodMillis = 24_000)
    val cookie = MaterialShapes.Cookie12Sided.toShape()
    AlbumArt(art, Modifier.size(size.dp).graphicsLayer { rotationZ = spin.floatValue }, cookie, iconSize = 40.dp)
}

/** The squiggle. On its own, so only it redraws as the song goes on. */
@Composable
private fun Seek() {
    val position by PlayerController.rememberPosition()
    var drag by remember { mutableStateOf<Float?>(null) }
    val duration = PlayerController.duration.coerceAtLeast(1L)
    val covered = LocalTabsCovered.current
    WavySeekBar(
        fraction = drag ?: (position.toFloat() / duration).coerceIn(0f, 1f),
        playing = PlayerController.isPlaying && !covered,
        onDrag = { drag = it },
        onSeek = {
            PlayerController.seekTo((it * duration).toLong())
            drag = null
        },
    )
}

@Composable
private fun Controls() {
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { haptics.tap(); PlayerController.previous() }, modifier = Modifier.size(52.dp)) {
            Icon(painterResource(R.drawable.ms_skip_previous_fill), "Previous song", Modifier.size(30.dp))
        }
        PlayButton(small = false)
        IconButton(onClick = { haptics.tap(); PlayerController.next() }, modifier = Modifier.size(52.dp)) {
            Icon(painterResource(R.drawable.ms_skip_next_fill), "Next song", Modifier.size(30.dp))
        }
    }
}

/** Round while paused, squarer while playing. */
@Composable
private fun PlayButton(small: Boolean) {
    val haptics = rememberHaptics()
    val playing = PlayerController.isPlaying
    val corner by animateDpAsState(if (playing) 18.dp else 32.dp, bouncy(0.55f, 500f), label = "playCorner")
    FilledIconButton(
        onClick = { haptics.tap(); PlayerController.toggle() },
        modifier = if (small) Modifier.size(52.dp) else Modifier.size(width = 96.dp, height = 64.dp),
        shape = rounded(corner.coerceAtLeast(0.dp)),
    ) {
        Icon(painterResource(if (playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill), if (playing) "Pause" else "Play", Modifier.size(if (small) 26.dp else 34.dp))
    }
}

@Composable
private fun IdleHero(block: Block, recent: List<Song>, onShuffle: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val last = recent.firstOrNull()
    val play = {
        haptics.tap()
        if (last == null) onShuffle() else PlayerController.play(recent, 0)
    }
    Surface(onClick = play, modifier = modifier.fillMaxWidth(), shape = rounded(36.dp), color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
        Column(Modifier.padding(if (block.size == BlockSize.Small) 18.dp else 24.dp)) {
            if (block.size == BlockSize.Large && last != null) {
                // The last few covers, fanned out like records on a table.
                Box(Modifier.fillMaxWidth().height(172.dp), contentAlignment = Alignment.Center) {
                    val three = recent.distinctBy { it.albumId }.take(3)
                    three.indices.reversed().forEach { i ->
                        val side = listOf(0f, -1f, 1f)[i]
                        AlbumArt(
                            three[i].artUri,
                            Modifier.size(if (i == 0) 156.dp else 128.dp).graphicsLayer {
                                translationX = side * 92.dp.toPx()
                                rotationZ = side * 9f
                            },
                            rounded(28.dp), iconSize = 40.dp,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            Text(
                if (last == null) "Ready when you are" else "Pick up where you left off",
                style = if (block.size == BlockSize.Small) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.headlineMediumEmphasized,
            )
            if (last != null) Text("${last.title} · ${last.artistText}", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (block.size != BlockSize.Small) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = play, modifier = Modifier.height(56.dp)) {
                    Icon(painterResource(if (last == null) R.drawable.ms_shuffle else R.drawable.ms_play_arrow_fill), null)
                    Spacer(Modifier.width(10.dp))
                    Text(if (last == null) "Shuffle my music" else "Play", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
