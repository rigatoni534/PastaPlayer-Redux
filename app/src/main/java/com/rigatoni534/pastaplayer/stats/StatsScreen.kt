@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.stats

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.home.SuggestionsBlock
import com.rigatoni534.pastaplayer.home.rememberSuggestions
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockHeading
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.BlockSpec
import com.rigatoni534.pastaplayer.layout.EditLayoutButton
import com.rigatoni534.pastaplayer.layout.ScreenEditor
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.Sketch
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.more.LibraryStats
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.NoIcon
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded

/** The Statistics page's blocks. */
internal object StatsLayout {
    private val short = listOf(BlockSize.Small, BlockSize.Normal)

    val specs = listOf(
        BlockSpec("time", "Listening time", R.drawable.ms_bar_chart, short),
        BlockSpec("suggestions", "Suggestions", R.drawable.ms_auto_awesome),
        BlockSpec("mostPlayed", "Most played", R.drawable.ms_play_arrow_fill, short),
        BlockSpec("mostListened", "Most listened to", R.drawable.ms_schedule, short),
        BlockSpec("mostSkipped", "Most skipped", R.drawable.ms_skip_next_fill, short),
        BlockSpec("heardLess", "Heard less", R.drawable.ms_volume_down),
        BlockSpec("library", "Your library", R.drawable.ms_library_music),
        BlockSpec("about", "About these", R.drawable.ms_lock, canHide = false),
    )

    val default = ScreenLayout(
        listOf(
            Block("time"), Block("suggestions", on = false), Block("mostPlayed"), Block("mostListened"), Block("mostSkipped"),
            Block("heardLess"), Block("about"), Block("library"),
        ),
    )

    fun sketch(block: Block): Sketch = when (block.kind) {
        "time" -> if (block.size == BlockSize.Small) Sketch.Card else Sketch.Hero
        "library" -> Sketch.Tiles
        "mostPlayed", "mostListened", "mostSkipped" -> Sketch.Rows
        else -> Sketch.Card
    }

    /** In a wide window the leaderboards go on the right, everything else on the left. */
    fun right(kind: String) = kind.startsWith("most")
}

/** The statistics: listening time, the leaderboards, and what else is turned on. */
@Composable
fun StatsScreen(settings: AppSettings, onChange: SettingsChange, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var editing by rememberSaveable { mutableStateOf(false) }
    val layout = settings.layout(ScreenId.Stats, StatsLayout.specs, StatsLayout.default)
    val library = rememberLibrary()
    val ready = library as? LibraryState.Ready
    val suggestions = rememberSuggestions(settings, library)
    var lessened by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(Unit) { HearLess.load(context) }

    @Composable
    fun Content(block: Block) {
        val few = if (block.size == BlockSize.Small) 3 else Few
        when (block.kind) {
            "time" -> Column {
                Box(Modifier.padding(top = 8.dp)) { ListeningTimeCard(chart = block.size != BlockSize.Small) }
            }
            "suggestions" -> SuggestionsBlock(settings, suggestions, lessened, { lessened = it })
            "mostPlayed" -> Column {
                BlockHeading("Most played")
                Leaderboard("songs you've played the most", R.drawable.ms_play_arrow_fill, few, { ListeningStats.mostPlayed(it) }) {
                    if (it.plays == 1) "1 play" else "${it.plays} plays"
                }
            }
            "mostListened" -> Column {
                BlockHeading("Most listened to")
                Leaderboard("songs you've spent the most time with", R.drawable.ms_schedule, few, { ListeningStats.mostListened(it) }) { listeningTime(it.listenedMs) }
            }
            "mostSkipped" -> Column {
                BlockHeading("Most skipped")
                Leaderboard("songs you skip before they're half over", R.drawable.ms_skip_next_fill, few, { ListeningStats.mostSkipped(it) }) {
                    if (it.skips == 1) "1 skip" else "${it.skips} skips"
                }
            }
            "heardLess" -> if (HearLess.less.isNotEmpty()) HeardLess(HearLess.less, ready)
            "library" -> if (ready != null) Column {
                BlockHeading("Your library")
                LibraryStats(ready)
            }
            "about" -> Column {
                BlockHeading("About these")
                ClearStats()
            }
        }
    }

    val wide = LocalWide.current
    Box(Modifier.fillMaxSize()) {
        TabPage(
            "Statistics",
            navigationIcon = if (onBack == null) NoIcon else {
                { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ms_arrow_back), "Back") } }
            },
            actions = { if (!Device.isTv) EditLayoutButton({ haptics.tap(); editing = true }) },
        ) {
            val shown = layout.blocks.filter { it.on }
            val (right, left) = shown.partition { StatsLayout.right(it.kind) }
            if (wide && left.isNotEmpty() && right.isNotEmpty()) item(key = "wide") {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.weight(1f)) { for (b in left) key(b.kind) { Content(b) } }
                    Column(Modifier.weight(1f)) { for (b in right) key(b.kind) { Content(b) } }
                }
            } else for (block in shown) item(key = block.kind) { Content(block) }
        }
        if (editing) ScreenEditor(ScreenId.Stats, layout, StatsLayout.specs, onChange, { editing = false }, "Your statistics", StatsLayout::sketch)
    }
}

/** The songs set to be heard less, each with a way back. */
@Composable
internal fun HeardLess(songs: List<SongKey>, ready: LibraryState.Ready?) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val c = MaterialTheme.colorScheme
    Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        BlockHeading("Heard less")
        Surface(shape = rounded(24.dp), color = c.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                for (song in songs) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AlbumArt(ready?.song(song)?.artUri, Modifier.size(44.dp), rounded(12.dp), iconSize = 20.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(ArtistNames.display(song.artist), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = { haptics.tap(); HearLess.set(context, song, false) }) { Text("Bring back") }
                }
            }
        }
    }
}
