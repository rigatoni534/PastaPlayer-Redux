@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.library

import com.rigatoni534.pastaplayer.ui.appears
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongMenu
import com.rigatoni534.pastaplayer.music.artistText
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.LibraryDensity
import com.rigatoni534.pastaplayer.ui.PlayingBars
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.glass.DropdownMenu
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glassPane
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.pressedCorner
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.smartTap

/** The library's sections. */
internal enum class Section(val label: String, @param:DrawableRes val icon: Int, val sorts: List<SortBy>) {
    Songs("Songs", R.drawable.ms_music_note, SortBy.entries),
    Albums("Albums", R.drawable.ms_album, SortBy.entries),
    Artists("Artists", R.drawable.ms_person, listOf(SortBy.Title, SortBy.Added, SortBy.Plays, SortBy.Length)),
    Playlists("Playlists", R.drawable.ms_queue_music, listOf(SortBy.Title, SortBy.Added, SortBy.Length)),
    Favorites("Favorites", R.drawable.ms_favorite, SortBy.entries);

    val defaultSort: Sort get() = Sort(if (this == Favorites) SortBy.Added else SortBy.Title)

    /** What a sort is called here. */
    fun called(by: SortBy): String = when {
        by == SortBy.Title && (this == Artists || this == Playlists) -> "Name"
        by == SortBy.Added && this == Favorites -> "When added"
        by == SortBy.Added && this == Playlists -> "Recently changed"
        by == SortBy.Length && this == Playlists -> "Most songs"
        else -> by.label
    }
}

/** The sections as big pills: the picked one squares off and fills with colour. */
@Composable
internal fun SectionPills(selected: Section, onSelect: (Section) -> Unit) {
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (s in Section.entries) {
            val picked = s == selected
            val press = remember { MutableInteractionSource() }
            val corner by animateDpAsState(if (picked) 16.dp else 24.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "pill")
            val shape = rounded(if (picked) corner else pressedCorner(press, 24.dp, 14.dp))
            val c = MaterialTheme.colorScheme
            val ink = if (picked) c.onPrimary else c.onSurfaceVariant
            Row(
                Modifier
                    .pressSquish(press, 0.93f)
                    .height(48.dp)
                    .then(if (!picked && glassActive()) Modifier.glassPane(shape) else Modifier)
                    .clip(shape)
                    .background(if (picked) c.primary else if (glassActive()) c.surface.copy(alpha = 0f) else c.surfaceContainerHigh)
                    .clickable(interactionSource = press, indication = LocalIndication.current) {
                        haptics.tap()
                        onSelect(s)
                    }
                    .padding(start = 16.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(if (picked && s == Section.Favorites) R.drawable.ms_favorite_fill else s.icon), null, Modifier.size(20.dp), tint = ink)
                Spacer(Modifier.width(8.dp))
                Text(s.label, style = MaterialTheme.typography.titleSmallEmphasized, color = ink, maxLines = 1)
            }
        }
    }
}

/** How many there are, then how they're sorted and shown. */
@Composable
internal fun SortBar(
    text: String,
    section: Section,
    sort: Sort,
    onSort: (Sort) -> Unit,
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    onOptions: (() -> Unit)?,
) {
    var open by remember { mutableStateOf(false) }
    val arrow = if (sort.ascending) R.drawable.ms_arrow_upward else R.drawable.ms_arrow_downward
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
        Box {
            FilledTonalButton(onClick = { open = true }) {
                Icon(painterResource(arrow), if (sort.ascending) "Ascending" else "Descending", Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(section.called(sort.by), maxLines = 1)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (by in section.sorts) DropdownMenuItem(
                    text = { Text(section.called(by)) },
                    trailingIcon = if (by == sort.by) {
                        { Icon(painterResource(arrow), "Picked; tap to turn around", Modifier.size(18.dp)) }
                    } else null,
                    onClick = {
                        onSort(sort.pick(by))
                        open = false
                    },
                )
            }
        }
        IconButton(onClick = { onGrid(!grid) }) {
            Icon(painterResource(if (grid) R.drawable.ms_view_list else R.drawable.ms_grid_view), if (grid) "Show as a list" else "Show as a grid")
        }
        if (onOptions != null) IconButton(onClick = onOptions) { Icon(painterResource(R.drawable.ms_tune), "View options") }
    }
}

/** A message where a list would be, under a big shape. */
@Composable
internal fun EmptyNote(title: String, body: String, @DrawableRes icon: Int = R.drawable.ms_search, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Column(modifier.appears().fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(MaterialShapes.Ghostish.toShape()).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = c.onSecondaryContainer, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** A heading inside a list. */
@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLargeEmphasized, modifier = modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
}

/** The room between tiles. */
internal fun tileGap(density: LibraryDensity): Dp = when (density) {
    LibraryDensity.Compact -> 2.dp
    LibraryDensity.Normal -> 8.dp
    LibraryDensity.Roomy -> 16.dp
}

/** [rows] of tiles, [columns] across; a row is one item, known by its first tile. */
internal fun <T> LazyListScope.tileRows(rows: List<List<T>>, columns: Int, gap: Dp, kind: String, key: (T) -> Any, tile: @Composable (T, Modifier) -> Unit) {
    items(rows, key = { "$kind:$columns:${key(it.first())}" }, contentType = { "$kind tiles" }) { row ->
        // A change of density eases over instead of jumping.
        val room by animateDpAsState(gap, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "gap")
        val space = room.coerceAtLeast(0.dp)
        Row(expressiveItem().fillMaxWidth().padding(vertical = space / 2), horizontalArrangement = Arrangement.spacedBy(space)) {
            for (one in row) tile(one, Modifier.weight(1f))
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A cover (or any picture) over two lines of text, pressable: songs, artists and playlists as tiles. */
@Composable
internal fun Tile(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    end: @Composable () -> Unit = {},
    art: @Composable (Modifier, Dp) -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val corner = pressedCorner(press, 20.dp, 32.dp)
    Column(
        modifier
            .pressSquish(press, 0.95f)
            .glassPane(rounded(corner))
            .clip(rounded(corner))
            .smartTap(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick)
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 10.dp),
    ) {
        art(Modifier.fillMaxWidth().aspectRatio(1f), corner - 4.dp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(horizontal = 2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            end()
        }
    }
}

@Composable
internal fun SongTile(song: Song, modifier: Modifier, onClick: () -> Unit) {
    Tile(song.title, song.artistText, modifier, onClick, end = { SongMenu(song) }) { art, corner ->
        Box(contentAlignment = Alignment.Center) {
            AlbumArt(song.artUri, art, rounded(corner.coerceAtLeast(0.dp)), iconSize = 40.dp)
            if (PlayerController.currentSongId == song.id) {
                Box(Modifier.size(48.dp).clip(rounded(16.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    PlayingBars(PlayerController.isPlaying, MaterialTheme.colorScheme.onPrimary, Modifier.size(22.dp))
                }
            }
        }
    }
}

/** Words to tap, wrapped onto as many lines as they need. */
@Composable
internal fun RecentChips(recent: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent searches", style = MaterialTheme.typography.titleSmallEmphasized, modifier = Modifier.weight(1f).padding(start = 8.dp))
            com.rigatoni534.pastaplayer.ui.glass.TextButton(onClick = onClear) { Text("Clear") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (words in recent) com.rigatoni534.pastaplayer.ui.glass.FilterChip(
                selected = false,
                onClick = { onPick(words) },
                label = { Text(words, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(painterResource(R.drawable.ms_history), null, Modifier.size(16.dp)) },
            )
        }
    }
}
