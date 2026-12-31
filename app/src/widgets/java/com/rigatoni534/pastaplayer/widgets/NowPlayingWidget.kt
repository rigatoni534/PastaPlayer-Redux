package com.rigatoni534.pastaplayer.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.rigatoni534.pastaplayer.R

class NowPlayingReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = NowPlayingWidget()
}

/** The song that's on, laid out for whatever size it's given. */
internal class NowPlayingWidget : PastaWidget(Kind.Now, DpSize(320.dp, 180.dp)) {
    @Composable
    override fun Content(model: Model) {
        val song = when (val now = model.now) {
            NowView.NoPermission -> return NoPermission()
            NowView.Empty -> return NothingPlaying()
            is NowView.Song -> now
        }
        val size = LocalSize.current
        when (nowLayout(size.width.value, size.height.value, LocalContext.current.resources.configuration.fontScale)) {
            NowLayout.Tiny -> Tiny(model, song)
            NowLayout.Strip -> Strip(model, song)
            NowLayout.Square -> Square(model, song)
            NowLayout.Card -> Card(model, song)
            NowLayout.Big -> Big(model, song)
        }
    }

    @Composable
    private fun TheCover(model: Model, song: NowView.Song, size: Dp, modifier: GlanceModifier = GlanceModifier) {
        val context = LocalContext.current
        Cover(model.cover, size, modifier.clickable(openApp(context, player = true)), context.getString(R.string.widget_open_player, song.saved.track.title))
    }

    @Composable
    private fun Names(song: NowView.Song, title: Int, artist: Int?, modifier: GlanceModifier = GlanceModifier, centre: Boolean = false) {
        val context = LocalContext.current
        Column(
            modifier.clickable(openApp(context, player = true)),
            horizontalAlignment = if (centre) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Line(song.saved.track.title, title, strong = true, centre = centre)
            if (artist != null) Line(song.saved.track.artist, artist, soft = true, centre = centre)
        }
    }

    @Composable
    private fun Controls(song: NowView.Song, shown: List<Control>, size: Dp) {
        val context = LocalContext.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (control in shown) {
                when (control) {
                    Control.Favorite -> RoundButton(
                        if (song.favorite) R.drawable.ms_favorite_fill else R.drawable.ms_favorite,
                        context.getString(if (song.favorite) R.string.widget_unfavorite else R.string.widget_favorite),
                        actionRunCallback<FavoriteAction>(), size,
                        tint = if (song.favorite) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant,
                    )
                    Control.Previous -> RoundButton(R.drawable.ms_skip_previous_fill, context.getString(R.string.widget_previous), actionRunCallback<PreviousAction>(), size)
                    Control.Play -> Play(song, size)
                    Control.Next -> RoundButton(R.drawable.ms_skip_next_fill, context.getString(R.string.widget_next), actionRunCallback<NextAction>(), size)
                }
            }
        }
    }

    @Composable
    private fun Play(song: NowView.Song, size: Dp) {
        val context = LocalContext.current
        RoundButton(
            if (song.playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill,
            context.getString(if (song.playing) R.string.widget_pause else R.string.widget_play),
            actionRunCallback<ToggleAction>(), size,
            back = GlanceTheme.colors.primary, tint = GlanceTheme.colors.onPrimary,
        )
    }

    @Composable
    private fun Tiny(model: Model, song: NowView.Song) {
        val height = LocalSize.current.height
        Frame {
            Row(GlanceModifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TheCover(model, song, (height - 16.dp).coerceIn(32.dp, 72.dp))
                Spacer(GlanceModifier.width(12.dp))
                Play(song, (height - 16.dp).coerceIn(36.dp, 56.dp))
            }
        }
    }

    @Composable
    private fun Strip(model: Model, song: NowView.Song) {
        val size = LocalSize.current
        val cover = (size.height - 16.dp).coerceIn(32.dp, 72.dp)
        val button = (size.height - 8.dp).coerceIn(32.dp, 44.dp)
        // What's left once the names have room to say something.
        val shown = controls((size.width - cover - 116.dp).value, button.value)
        Frame {
            Row(GlanceModifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TheCover(model, song, cover)
                Names(song, 14, if (size.height >= 56.dp) 12 else null, GlanceModifier.defaultWeight().padding(horizontal = 10.dp))
                Controls(song, shown, button)
            }
        }
    }

    @Composable
    private fun Square(model: Model, song: NowView.Song) {
        val size = LocalSize.current
        Frame {
            Box(GlanceModifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.BottomEnd) {
                Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    TheCover(model, song, min(size.width, size.height) - 16.dp)
                }
                Play(song, 48.dp)
            }
        }
    }

    @Composable
    private fun Card(model: Model, song: NowView.Song) {
        val size = LocalSize.current
        val cover = min(size.height - 24.dp, size.width * 0.4f)
        val width = size.width - cover - 36.dp
        Frame {
            Row(GlanceModifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TheCover(model, song, cover)
                Column(GlanceModifier.defaultWeight().fillMaxHeight().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Names(song, 16, 13, GlanceModifier.fillMaxWidth())
                    Spacer(GlanceModifier.defaultWeight())
                    Controls(song, controls(width.value, 44f), 44.dp)
                }
            }
        }
    }

    @Composable
    private fun Big(model: Model, song: NowView.Song) {
        val size = LocalSize.current
        val context = LocalContext.current
        // The names, what's next and the buttons take about this much between them.
        val cover = min(size.width - 32.dp, size.height - 176.dp)
        val next = song.saved.upNext.firstOrNull()
        Frame {
            Column(GlanceModifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(GlanceModifier.defaultWeight().fillMaxWidth(), contentAlignment = Alignment.Center) { TheCover(model, song, cover) }
                Names(song, 18, 14, GlanceModifier.fillMaxWidth().padding(top = 8.dp), centre = true)
                if (next != null) Line(context.getString(R.string.widget_next_is, next.title), 12, GlanceModifier.fillMaxWidth().padding(top = 2.dp), soft = true, centre = true)
                Controls(song, controls((size.width - 32.dp).value, 56f), 56.dp)
            }
        }
    }
}
