@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.share

import android.content.ContentUris
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.lyrics.CarbonaraLyrics
import com.rigatoni534.pastaplayer.lyrics.LeadMs
import com.rigatoni534.pastaplayer.lyrics.LyricsLoader
import com.rigatoni534.pastaplayer.lyrics.LyricsState
import com.rigatoni534.pastaplayer.music.FullCover
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.player.title
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How many lines of lyrics fit on a picture. */
private const val MostLines = 8

/** The longest a video of lyrics runs, in milliseconds. */
private const val LongestMs = 60_000L

/** Share the song that's on, or lines of its lyrics, as a picture or a video. */
@Composable
fun ShareSheet(playing: MediaItem, loader: LyricsLoader, glow: Boolean, onDismiss: () -> Unit) {
    // The song it was opened for, even if the next one comes on while choosing.
    val item = remember { playing }
    val lyricsOf = remember { loader }
    val context = LocalContext.current
    val cover by produceState<ImageBitmap?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching { item.mediaId.toLongOrNull()?.let { FullCover(it, item.cover).bytes(context) }?.let(ShareExport::decode) }.getOrNull()
        }
    }
    val song = ShareSong(item.title, item.artist, item.mediaMetadata.albumTitle?.toString(), cover)
    // A video takes the song's file, which has to be here.
    val file = remember {
        item.mediaId.toLongOrNull()?.let { ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it) }?.takeIf { ShareExport.hasSound(context, it) }
    }
    val length = remember { PlayerController.duration }
    val now = PlayerController.rememberPosition()
    val from = remember { now.value }

    val lyrics = (lyricsOf.state as? LyricsState.Found)?.lyrics
    val synced = remember(lyrics, lyricsOf.heard) { lyrics?.takeIf { it.synced }?.let { CarbonaraLyrics(it, length, lyricsOf.heard) } }
    // Every line there is to pick: its place among them all, and its words.
    val lines = remember(lyrics, synced) {
        (synced?.full?.lines ?: lyrics?.lines).orEmpty().mapIndexedNotNull { i, l -> if (l.isBreak) null else i to l.text }
    }
    val picked = remember(lines) {
        // To begin with, what's being sung and the three lines after.
        val now = synced?.full?.indexAt(from + LeadMs) ?: 0
        mutableStateListOf<Int>().apply { addAll(lines.map { it.first }.filter { it >= now }.take(4).ifEmpty { lines.map { it.first }.take(4) }) }
    }
    var withLyrics by remember { mutableStateOf(false) }
    var seconds by remember { mutableStateOf(15) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var said by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val chosen = if (withLyrics) lines.filter { it.first in picked }.map { it.second } else emptyList()

    // Everything's made with the colours and fonts the player has now.
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shapes = MaterialTheme.shapes
    val motion = MaterialTheme.motionScheme
    val themed: @Composable (@Composable () -> Unit) -> Unit = { inside ->
        MaterialExpressiveTheme(scheme, motion, shapes, typography) {
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface) { ShareFrame(inside) }
        }
    }

    fun make(video: Boolean) {
        val name = "PastaPlayer - ${item.artist} - ${item.title}".replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").take(80).trim()
        val words = chosen
        val all = synced
        progress = 0f
        said = null
        scope.launch {
            said = try {
                if (!video) ShareExport.picture(context, name) { themed { ShareCard(song, words) { 0f } } }
                else if (withLyrics && all != null) {
                    val start = (all.full.lines[picked.min()].startMs - 400).coerceAtLeast(0)
                    val end = all.full.endOf(picked.max(), length).coerceIn(start + 1_000, start + LongestMs)
                    ShareExport.video(context, name, file!!, start, end, { progress = it }) { at -> themed { ShareLyricsClip(song, all, glow, at) } }
                } else {
                    val start = from.coerceAtMost((length - seconds * 1000L).coerceAtLeast(0))
                    val end = (start + seconds * 1000L).coerceAtMost(length)
                    ShareExport.video(context, name, file!!, start, end, { progress = it }) { at -> themed { ShareCard(song, emptyList()) { (at.value - start) / 1000f } } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Share", "Couldn't make it", e)
                "That didn't work: ${e.message ?: e.javaClass.simpleName}"
            }
            progress = -1f
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Share", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmallEmphasized)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!withLyrics, { withLyrics = false }, { Text("Song") })
                FilterChip(withLyrics, { withLyrics = true }, { Text("Lyrics") }, enabled = lines.isNotEmpty())
            }
            Box(Modifier.widthIn(max = 440.dp).fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(20.dp))) { themed { ShareCard(song, chosen) { 0f } } }
            val busy = progress >= 0f
            val canVideo = file != null && (!withLyrics || synced != null && picked.isNotEmpty())
            if (busy) {
                LinearWavyProgressIndicator({ progress }, Modifier.fillMaxWidth())
                Text("Making it… keep this open", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val ready = !withLyrics || picked.isNotEmpty()
                Button({ make(video = false) }, enabled = ready) {
                    Icon(painterResource(R.drawable.ms_share), null, Modifier.padding(end = 8.dp).size(18.dp))
                    Text("Picture")
                }
                FilledTonalButton({ make(video = true) }, enabled = ready && canVideo) { Text("Video") }
            }
            said?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!withLyrics) {
                if (file != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Video from where you are:", style = MaterialTheme.typography.bodyMedium)
                    listOf(15, 30).forEach { FilterChip(seconds == it, { seconds = it }, { Text("$it s") }) }
                }
            } else {
                Text(
                    if (synced != null) "Pick up to $MostLines lines. A video plays from the first to the last." else "Pick up to $MostLines lines. A video needs synced lyrics.",
                    Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lines.forEach { (i, text) ->
                        val on = i in picked
                        Text(
                            text,
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { if (on) picked.remove(i) else if (picked.size < MostLines) picked.add(i) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
