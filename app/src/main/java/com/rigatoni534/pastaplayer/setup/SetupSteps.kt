@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.musicPlaces
import com.rigatoni534.pastaplayer.settings.Presets
import com.rigatoni534.pastaplayer.settings.Preset
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.OutlinedTextField
import com.rigatoni534.pastaplayer.ui.springAt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One step: a title, a line under it, something to look at ([stage]) and something to do
 * ([controls]). Stacked on a phone; side by side in a wide window.
 */
@Composable
internal fun StepPage(
    wide: Boolean,
    title: String,
    line: String,
    /** How much of a narrow screen's height the stage takes. */
    share: Float = 0.4f,
    stage: (@Composable BoxScope.() -> Unit)?,
    controls: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = maxHeight
        if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(if (stage == null) 1f else 0.44f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Column(Modifier.verticalScroll(rememberScrollState()).widthIn(max = 520.dp).fillMaxWidth().padding(vertical = 8.dp)) {
                    Headline(title, line, wide)
                    Spacer(Modifier.height(24.dp))
                    controls()
                }
            }
            if (stage != null) Box(Modifier.weight(0.56f).fillMaxHeight().padding(vertical = 8.dp), contentAlignment = Alignment.Center, content = stage)
        } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                Headline(title, line, wide)
                if (stage != null) Box(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp).height((full * share).coerceAtLeast(160.dp)),
                    contentAlignment = Alignment.Center, content = stage,
                )
                else Spacer(Modifier.height(20.dp))
                controls()
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** The title springs up, the line follows. */
@Composable
private fun Headline(title: String, line: String, wide: Boolean) {
    val motion = LocalMotion.current
    val rise = remember { Animatable(if (motion > 0f) 0f else 1f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, springAt(motion, 0.55f, 220f)) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            style = if (wide) MaterialTheme.typography.displayMediumEmphasized else MaterialTheme.typography.displaySmallEmphasized,
            modifier = Modifier.semantics { heading() }.graphicsLayer {
                translationY = (1f - rise.value) * 48.dp.toPx()
                alpha = rise.value.coerceIn(0f, 1f)
            },
        )
        Text(
            line,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp).graphicsLayer { alpha = rise.value.coerceIn(0f, 1f) },
        )
    }
}

@Composable
internal fun WelcomeStep(wide: Boolean, onRestore: () -> Unit, onCode: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tall = maxHeight
        val links: @Composable () -> Unit = {
            TextButton(onClick = onRestore) { Text("I've used PastaPlayer before", textAlign = TextAlign.Center) }
            TextButton(onClick = onCode) { Text("I have a preset code", textAlign = TextAlign.Center) }
        }
        // It only scrolls when it has to: otherwise drags over it go to the shapes behind.
        val scroll = tall < 420.dp
        Column(
            Modifier.fillMaxSize().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BigName(Modifier.fillMaxWidth().height((tall * if (wide) 0.66f else 0.55f).coerceAtLeast(160.dp)), largest = if (wide) 220.dp else 130.dp)
            Text(
                "Your music, your way.",
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { links() }
            else links()
        }
    }
}

/** The number counting up to [to], big, over what it counts. */
@Composable
private fun Count(to: Int, one: String, many: String, delayMs: Long, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val n = remember { Animatable(if (motion > 0f) 0f else to.toFloat()) }
    LaunchedEffect(to) {
        if (motion > 0f) delay(delayMs)
        n.animateTo(to.toFloat(), if (motion > 0f) tween(1600, easing = FastOutSlowInEasing) else snap())
    }
    val what = if (to == 1) one else many
    Column(modifier.clearAndSetSemantics { contentDescription = "$to $what" }) {
        Text("%,d".format(n.value.toInt()), style = MaterialTheme.typography.displaySmallEmphasized, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
        Text(what, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The folders the PC looks in, and adding one (nothing on a phone, which looks everywhere). */
@Composable
private fun Folders() {
    if (Device.isPc) LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { musicPlaces() }
}

@Composable
internal fun MusicStep(wide: Boolean, library: LibraryState, music: MusicAsk) {
    val ready = library as? LibraryState.Ready
    val empty = ready != null && ready.songs.isEmpty()
    val line = when {
        library == LibraryState.NeedsPermission && music.forGood -> "Android won't ask again. Open settings, allow \"Music and audio\", then come back."
        library == LibraryState.NeedsPermission && music.refused -> "No problem, but without it there's nothing to play. Your music never leaves your phone."
        library == LibraryState.NeedsPermission -> "Allow PastaPlayer to see the music on your phone."
        library == LibraryState.Loading -> "Having a look around…"
        empty && Device.isPc -> "Nothing yet. Put music in your Music folder, or add the folder it's in."
        empty -> "Nothing yet. Copy some music onto your phone and it shows up by itself."
        else -> "Found it all."
    }
    StepPage(
        wide, "Your music", line, share = 0.46f,
        stage = {
            when {
                library == LibraryState.NeedsPermission -> ShapeBadge(MaterialShapes.Sunny, R.drawable.ms_lock)
                ready == null -> LoadingIndicator(Modifier.fillMaxSize(0.4f))
                empty -> ShapeBadge(MaterialShapes.Flower, R.drawable.ms_music_note)
                else -> CoverWall(ready.recentAlbums, Modifier.fillMaxSize())
            }
        },
    ) {
        if (ready != null && !empty) Row(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Count(ready.songs.size, "song", "songs", 0)
            Count(ready.albums.size, "album", "albums", 150)
            Count(ready.artists.size, "artist", "artists", 300)
        }
        Folders()
    }
}

/** Where a preset code goes: it changes the look at once, and is kept among the presets. */
@Composable
internal fun PresetCodeDialog(change: SettingsChange, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun use() {
        val preset = Preset.decode(text)
        if (preset == null) {
            wrong = true
            return
        }
        scope.launch {
            Presets.add(context, preset)
            change { Presets.apply(preset, it) }
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preset code") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    wrong = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Paste it here") },
                singleLine = true,
                isError = wrong,
                supportingText = if (wrong) ({ Text("That isn't a preset code") }) else null,
            )
        },
        confirmButton = { com.rigatoni534.pastaplayer.ui.glass.TextButton(onClick = ::use, enabled = text.isNotBlank()) { Text("Use it") } },
        dismissButton = { com.rigatoni534.pastaplayer.ui.glass.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
