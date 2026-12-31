package com.rigatoni534.pastaplayer.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rigatoni534.pastaplayer.MainActivity
import com.rigatoni534.pastaplayer.R

/** What every widget does: gather its things, then draw them in the app's colours, again whenever they change. */
internal abstract class PastaWidget(private val kind: Kind, previewSize: DpSize) : GlanceAppWidget() {
    // Its real size, so the layout can be picked for it.
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = SizeMode.Responsive(setOf(previewSize))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetHub.load(context, kind)
        provideContent {
            val model by WidgetHub.model.collectAsState()
            GlanceTheme(model.colors ?: GlanceTheme.colors) { Content(model) }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent { GlanceTheme { Content(sample(context)) } }
    }

    @Composable
    abstract fun Content(model: Model)
}

/** Made-up things for the widget picker to show. */
private fun sample(context: Context): Model {
    fun track(n: Int) = Track("$n", context.getString(R.string.widget_sample_song), context.getString(R.string.widget_sample_artist), "", "", 0, null)
    return Model(
        cookie = WidgetArt.cookie(null),
        now = NowView.Song(Saved(track(1), listOf(track(2), track(3), track(4))), playing = true, favorite = true),
        tiles = listOf(
            Tile(Tile.Kind.Shuffle, "", context.getString(R.string.widget_shuffle_all)),
            Tile(Tile.Kind.Favorites, "", context.getString(R.string.widget_favorites)),
            Tile(Tile.Kind.Playlist, "", context.getString(R.string.widget_sample_playlist)),
            Tile(Tile.Kind.Album, "", context.getString(R.string.widget_sample_album)),
        ),
        stats = StatsView(42 * 60_000L, 5 * 3_600_000L, context.getString(R.string.widget_sample_song), context.getString(R.string.widget_sample_artist), null),
    )
}

internal fun openApp(context: Context, player: Boolean): Action = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .setAction(if (player) MainActivity.ActionOpenPlayer else Intent.ACTION_MAIN)
        .putExtra(WidgetStartup.FromWidget, player)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
)

internal fun tileAction(tile: Tile): Action = actionRunCallback<TileAction>(actionParametersOf(TileKindKey to tile.kind.name, TileIdKey to tile.id))

internal val shuffleAll: Action get() = tileAction(Tile(Tile.Kind.Shuffle, "", ""))

/** A colour behind something, with its corners rounded on every version of Android. */
internal fun GlanceModifier.filled(color: ColorProvider, shape: Int = R.drawable.widget_tile): GlanceModifier =
    background(ImageProvider(shape), ContentScale.FillBounds, ColorFilter.tint(color))

/** The widget's own background, with the system's rounding. */
@Composable
internal fun Frame(modifier: GlanceModifier = GlanceModifier, alignment: Alignment = Alignment.Center, content: @Composable () -> Unit) {
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().filled(GlanceTheme.colors.widgetBackground, R.drawable.widget_bg)
            .cornerRadius(R.dimen.widget_radius).then(modifier),
        contentAlignment = alignment,
    ) { content() }
}

/** A text size that grows with the system's font only so far (see [textScale]). */
@Composable
internal fun sized(size: Int): TextUnit = (size * textScale(LocalContext.current.resources.configuration.fontScale)).sp

@Composable
internal fun Line(text: String, size: Int, modifier: GlanceModifier = GlanceModifier, strong: Boolean = false, soft: Boolean = false, centre: Boolean = false, lines: Int = 1) {
    Text(
        text,
        modifier,
        TextStyle(
            color = if (soft) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
            fontSize = sized(size),
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            textAlign = if (centre) TextAlign.Center else TextAlign.Start,
        ),
        maxLines = lines,
    )
}

@Composable
internal fun Icon(icon: Int, description: String?, size: Dp, tint: ColorProvider, modifier: GlanceModifier = GlanceModifier) {
    Image(ImageProvider(icon), description, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** A round button: [back] filled, or just its icon. */
@Composable
internal fun RoundButton(icon: Int, description: String, action: Action, size: Dp, back: ColorProvider? = null, tint: ColorProvider = GlanceTheme.colors.onSurface) {
    Box(
        GlanceModifier.size(size)
            .then(if (back != null) GlanceModifier.filled(back, R.drawable.widget_circle) else GlanceModifier)
            .cornerRadius(size / 2)
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, size * 0.55f, tint) }
}

/** The cover, or a note where there isn't one. */
@Composable
internal fun Cover(picture: Bitmap?, size: Dp, modifier: GlanceModifier = GlanceModifier, description: String? = null, icon: Int = R.drawable.ms_music_note_fill) {
    if (picture != null) {
        Image(ImageProvider(picture), description, modifier.size(size), ContentScale.Fit)
    } else {
        Box(modifier.size(size).filled(GlanceTheme.colors.primaryContainer).cornerRadius(size * 0.2f), contentAlignment = Alignment.Center) {
            Icon(icon, description, size * 0.55f, GlanceTheme.colors.onPrimaryContainer)
        }
    }
}

/** When there's no song to show: what to do about it, tapping anywhere. */
@Composable
internal fun Message(title: String, hint: String, icon: Int, action: Action) {
    Frame(GlanceModifier.clickable(action)) {
        Column(GlanceModifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val size = androidx.glance.LocalSize.current
            if (size.height >= 100.dp) Icon(icon, null, 32.dp, GlanceTheme.colors.primary, GlanceModifier.padding(bottom = 4.dp))
            Line(title, 14, strong = true, centre = true)
            if (size.height >= 60.dp) Line(hint, 12, soft = true, centre = true, lines = 2)
        }
    }
}

@Composable
internal fun NoPermission() {
    val context = LocalContext.current
    Message(context.getString(R.string.app_name), context.getString(R.string.widget_allow), R.drawable.ms_lock, openApp(context, player = false))
}

@Composable
internal fun NothingPlaying() {
    val context = LocalContext.current
    Message(context.getString(R.string.widget_nothing), context.getString(R.string.widget_tap_shuffle), R.drawable.ms_shuffle, shuffleAll)
}
