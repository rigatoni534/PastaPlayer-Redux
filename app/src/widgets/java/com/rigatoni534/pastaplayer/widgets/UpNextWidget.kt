package com.rigatoni534.pastaplayer.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import com.rigatoni534.pastaplayer.R

class UpNextReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = UpNextWidget()
}

/** The next few songs; tapping one jumps to it. */
internal class UpNextWidget : PastaWidget(Kind.Queue, DpSize(250.dp, 180.dp)) {
    @Composable
    override fun Content(model: Model) {
        val now = when (val view = model.now) {
            NowView.NoPermission -> return NoPermission()
            NowView.Empty -> return NothingPlaying()
            is NowView.Song -> view
        }
        val context = LocalContext.current
        val scale = context.resources.configuration.fontScale
        val rows = queueRows(LocalSize.current.height.value, scale)
        Frame(alignment = Alignment.TopStart) {
            Column(GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Box(GlanceModifier.fillMaxWidth().height(36.dp).clickable(openApp(context, player = true)), contentAlignment = Alignment.CenterStart) {
                    Line(context.getString(R.string.widget_up_next), 15, strong = true)
                }
                val next = now.saved.upNext.take(rows)
                if (next.isEmpty()) Line(context.getString(R.string.widget_end), 13, soft = true)
                next.forEachIndexed { ahead, track ->
                    Row(
                        GlanceModifier.fillMaxWidth().defaultWeight()
                            .clickable(actionRunCallback<JumpAction>(actionParametersOf(TrackKey to track.id, AheadKey to ahead))),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(track.art?.let(model.thumbs::get), 36.dp)
                        Column(GlanceModifier.defaultWeight().padding(start = 10.dp)) {
                            Line(track.title, 14)
                            Line(track.artist, 12, soft = true)
                        }
                    }
                }
            }
        }
    }
}
