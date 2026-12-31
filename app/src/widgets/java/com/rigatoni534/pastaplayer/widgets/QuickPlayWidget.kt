package com.rigatoni534.pastaplayer.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import com.rigatoni534.pastaplayer.R

class QuickPlayReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = QuickPlayWidget()
}

/** Shuffle all, Favorites, and recent playlists and albums: a tap and they play. */
internal class QuickPlayWidget : PastaWidget(Kind.Quick, DpSize(320.dp, 180.dp)) {
    @Composable
    override fun Content(model: Model) {
        if (model.now == NowView.NoPermission) return NoPermission()
        val size = LocalSize.current
        val (across, down) = tileGrid(size.width.value, size.height.value, LocalContext.current.resources.configuration.fontScale)
        val tiles = model.tiles.take(across * down)
        val height = (size.height - 8.dp) / down
        Frame {
            Column(GlanceModifier.fillMaxSize().padding(4.dp)) {
                for (row in tiles.chunked(across)) {
                    Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                        for (tile in row) Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(4.dp)) { TheTile(tile, model, height) }
                        // A short last row keeps its tiles the size of the others.
                        repeat(across - row.size) { Spacer(GlanceModifier.defaultWeight()) }
                    }
                }
            }
        }
    }

    @Composable
    private fun TheTile(tile: Tile, model: Model, height: Dp) {
        val context = LocalContext.current
        val main = tile.kind == Tile.Kind.Shuffle
        val named = height >= 64.dp
        val picture = (height - if (named) 40.dp else 16.dp).coerceIn(24.dp, 56.dp)
        val say = context.getString(R.string.widget_play_these, tile.title)
        Column(
            GlanceModifier.fillMaxSize()
                .filled(if (main) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.secondaryContainer)
                .cornerRadius(16.dp)
                .clickable(tileAction(tile))
                .semantics { contentDescription = say }
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val art = tile.art?.let(model.thumbs::get)
            if (art != null) {
                Cover(art, picture)
            } else {
                val icon = when (tile.kind) {
                    Tile.Kind.Shuffle -> R.drawable.ms_shuffle
                    Tile.Kind.Favorites -> R.drawable.ms_favorite_fill
                    Tile.Kind.Playlist -> R.drawable.ms_queue_music
                    Tile.Kind.Album -> R.drawable.ms_album
                }
                Icon(icon, null, picture * 0.7f, if (main) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSecondaryContainer)
            }
            if (named) Line(tile.title, 12, GlanceModifier.padding(top = 4.dp), centre = true)
        }
    }
}
