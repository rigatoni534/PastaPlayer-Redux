package com.rigatoni534.pastaplayer.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import com.rigatoni534.pastaplayer.R

class ShapeReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = ShapeWidget()
}

/** A play button in an Expressive shape, filled with the cover. No card behind it: just the shape. */
internal class ShapeWidget : PastaWidget(Kind.Shape, DpSize(110.dp, 110.dp)) {
    @Composable
    override fun Content(model: Model) {
        val context = LocalContext.current
        val song = model.now as? NowView.Song
        val playing = song?.playing == true
        val side = min(LocalSize.current.width, LocalSize.current.height)
        val (say, action) = when {
            model.now == NowView.NoPermission -> context.getString(R.string.widget_allow) to openApp(context, player = false)
            song == null -> context.getString(R.string.widget_shuffle_all) to shuffleAll
            else -> context.getString(if (playing) R.string.widget_pause_song else R.string.widget_play_song, song.saved.track.title) to actionRunCallback<ToggleAction>()
        }
        val picture = model.cookie
        Box(GlanceModifier.fillMaxSize().clickable(action).semantics { contentDescription = say }, contentAlignment = Alignment.Center) {
            val covered = picture != null && model.hasCover
            Image(
                picture?.let(::ImageProvider) ?: ImageProvider(R.drawable.widget_circle),
                null,
                GlanceModifier.size(side),
                // Without a cover the shape is plain, in the theme's colour.
                colorFilter = if (covered) null else ColorFilter.tint(GlanceTheme.colors.primaryContainer),
            )
            val badge = (side * 0.42f).coerceIn(28.dp, 64.dp)
            Box(GlanceModifier.size(badge).filled(GlanceTheme.colors.primary, R.drawable.widget_circle), contentAlignment = Alignment.Center) {
                Icon(if (playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill, null, badge * 0.6f, GlanceTheme.colors.onPrimary)
            }
        }
    }
}
