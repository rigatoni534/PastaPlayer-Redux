package com.rigatoni534.pastaplayer.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import androidx.glance.color.ColorProviders
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.music.MusicSource
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.music.albumArtUri
import com.rigatoni534.pastaplayer.playback.LivePlayer
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.stats.firstDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The kinds of widget, and which classes each is. */
internal enum class Kind(val receiver: Class<out GlanceAppWidgetReceiver>, val widget: () -> GlanceAppWidget) {
    Now(NowPlayingReceiver::class.java, ::NowPlayingWidget),
    Quick(QuickPlayReceiver::class.java, ::QuickPlayWidget),
    Stats(StatsReceiver::class.java, ::StatsWidget),
    Queue(UpNextReceiver::class.java, ::UpNextWidget),
    Shape(ShapeReceiver::class.java, ::ShapeWidget),
}

internal data class StatsView(val todayMs: Long, val weekMs: Long, val topTitle: String?, val topArtist: String?, val topArt: String?)

/** Everything the widgets show, pictures and all. */
internal data class Model(
    val now: NowView = NowView.Empty,
    val colors: ColorProviders? = null,
    val cover: Bitmap? = null,
    val cookie: Bitmap? = null,
    /** Whether [cookie] has a cover in it (otherwise it's plain, to be tinted). */
    val hasCover: Boolean = false,
    /** Little covers, by address. */
    val thumbs: Map<String, Bitmap> = emptyMap(),
    val tiles: List<Tile> = emptyList(),
    val stats: StatsView? = null,
)

/**
 * Gathers what the widgets show and hands it to them. They're updated when the song changes, when it
 * plays or pauses and when a favorite changes, never on a clock; with no widget placed none of this runs.
 */
internal object WidgetHub {
    /** What the widgets are showing. They follow it while they're awake. */
    val model = MutableStateFlow(Model())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var poked: Job? = null
    /** What was last handed out, to leave the widgets be when nothing they show has changed. */
    private var shown: Any? = null

    /** The kinds that are on a home screen. */
    fun placed(context: Context): Set<Kind> {
        val manager = AppWidgetManager.getInstance(context) ?: return emptySet()
        return Kind.entries.filterTo(HashSet()) { manager.getAppWidgetIds(ComponentName(context, it.receiver)).isNotEmpty() }
    }

    /** Something may have changed: update the placed widgets in a moment (changes come several at once). */
    @Synchronized
    fun poke(context: Context) {
        val app = context.applicationContext
        if (placed(app).isEmpty()) return
        poked?.cancel()
        poked = scope.launch {
            delay(400)
            // Seen through, even if something else changes meanwhile.
            scope.launch { refresh(app) }
        }
    }

    /** Updates the placed widgets now. */
    suspend fun refresh(context: Context) {
        val app = context.applicationContext
        val kinds = placed(app)
        if (kinds.isEmpty()) return
        try {
            val changed = lock.withLock {
                val key = gather(app, kinds)
                (key != shown).also { shown = key }
            }
            if (changed) kinds.forEach { it.widget().updateAll(app) }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("Widgets", "Couldn't update", e)
        }
    }

    /** Fills [model] for a widget of [kind] that's about to be drawn. */
    suspend fun load(context: Context, kind: Kind) {
        val app = context.applicationContext
        try {
            lock.withLock { gather(app, placed(app) + kind) }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("Widgets", "Couldn't load", e)
        }
    }

    /** Puts what [kinds] show into [model], and answers with what in it can be told apart. */
    private suspend fun gather(context: Context, kinds: Set<Kind>): Any = withContext(Dispatchers.IO) {
        val settings = SettingsRepository.current(context)
        val allowed = MusicSource.allowed(context)
        val (live, playing) = withContext(Dispatchers.Main) {
            val player = LivePlayer.now
            val going = player != null && player.playWhenReady && player.playbackState.let { it != Player.STATE_IDLE && it != Player.STATE_ENDED }
            player?.let(::snapshot) to going
        }
        if (live != null) WidgetStore.save(context, live)
        val saved = live ?: WidgetStore.load(context)
        val favorites = Favorites.store(context).all().filter { it.on }.sortedByDescending { it.changed }.map { it.song }
        val favorite = saved != null && favorites.any { it.matches(key(saved.track)) }
        val now = nowView(allowed, saved, playing, favorite)

        val art = saved?.track?.art?.takeIf { allowed }
        val picture = art?.let { WidgetArt.cover(context, it, WidgetArt.Big) }
        val cover = picture?.takeIf { Kind.Now in kinds }?.let(WidgetArt::rounded)
        val cookie = if (Kind.Shape in kinds) WidgetArt.cookie(picture) else null
        val colors = widgetColors(context, settings, picture)

        val tiles = if (Kind.Quick in kinds && allowed) tiles(context, favorites.isNotEmpty()) else emptyList()
        val stats = if (Kind.Stats in kinds) stats(context) else null

        val wanted = buildList {
            if (Kind.Queue in kinds && allowed) saved?.upNext?.forEach { add(it.art) }
            tiles.forEach { add(it.art) }
            stats?.let { add(it.topArt) }
        }
        val thumbs = wanted.filterNotNull().distinct().mapNotNull { a -> WidgetArt.cover(context, a, WidgetArt.Small)?.let { a to WidgetArt.rounded(it, 0.22f) } }.toMap()

        model.value = Model(now, colors, cover, cookie, picture != null, thumbs, tiles, stats)
        // Where the song's up to doesn't show on a widget, so it doesn't count as a change.
        val told = if (now is NowView.Song) now.copy(saved = now.saved.copy(positionMs = 0)) else now
        listOf(told, tiles, stats, thumbs.keys, art, picture != null, kinds, settings.songColors, settings.themeMode, settings.dynamicColor, settings.seedColor, settings.colorStyle, settings.amoled, settings.contrast)
    }

    fun key(t: Track) = SongKey(t.title, t.artistTag, t.album, t.durationMs)

    fun track(item: MediaItem): Track {
        val m = item.mediaMetadata
        return Track(
            item.mediaId, m.title?.toString() ?: "Untitled", m.artist?.toString().orEmpty(), PlayerController.artistTag(item),
            m.albumTitle?.toString().orEmpty(), m.durationMs ?: 0L, m.artworkUri?.toString(),
        )
    }

    /** What [player] has on, or null if it has nothing. Main thread. */
    fun snapshot(player: Player): Saved? {
        val item = player.currentMediaItem ?: return null
        val timeline = player.currentTimeline
        val shuffle = player.shuffleModeEnabled
        val order = ArrayList<Int>(timeline.windowCount)
        var i = if (timeline.isEmpty) -1 else timeline.getFirstWindowIndex(shuffle)
        while (i >= 0 && order.size < timeline.windowCount) {
            order += i
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, shuffle)
        }
        val at = order.indexOf(player.currentMediaItemIndex)
        val next = upNext(order, at, MostUpNext, player.repeatMode == Player.REPEAT_MODE_ALL).map { track(player.getMediaItemAt(it)) }
        val queue = queueWindow(order.size, at.coerceAtLeast(0)).mapNotNull { player.getMediaItemAt(order[it]).mediaId.toLongOrNull() }
        return Saved(track(item), next, queue, player.currentPosition.coerceAtLeast(0), shuffle, player.repeatMode)
    }

    private suspend fun tiles(context: Context, favorites: Boolean): List<Tile> {
        val playlists = Playlists.store(context).all().filter { !it.deleted && it.songs.isNotEmpty() }
            .sortedByDescending { it.changed }.take(6).map { Tile(Tile.Kind.Playlist, it.id, it.name) }
        return quickTiles(
            Tile(Tile.Kind.Shuffle, "", context.getString(com.rigatoni534.pastaplayer.R.string.widget_shuffle_all)),
            if (favorites) Tile(Tile.Kind.Favorites, "", context.getString(com.rigatoni534.pastaplayer.R.string.widget_favorites)) else null,
            playlists, albums(context), most = 20,
        )
    }

    /** The albums listened to last; on a phone that hasn't played anything yet, the newest ones. */
    private fun albums(context: Context, most: Int = 6): List<Tile> {
        val heard = ListeningStats.store(context).db
            .rawQuery("SELECT album_id FROM plays WHERE album_id >= 0 AND device = '' GROUP BY album_id ORDER BY MAX(at) DESC LIMIT ${most * 2}", null)
            .use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        fun read(column: String, selection: String?, order: String?): List<Pair<Long, String>> = runCatching {
            context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media.ALBUM_ID, column), selection, null, order)?.use { c ->
                val found = LinkedHashMap<Long, String>()
                while (found.size < most * 2 && c.moveToNext()) found.getOrPut(c.getLong(0)) { c.getString(1).orEmpty() }
                found.toList()
            }
        }.getOrNull().orEmpty()
        val album = MediaStore.Audio.Media.ALBUM
        val music = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val names = if (heard.isEmpty()) emptyMap() else read(album, "$music AND ${MediaStore.Audio.Media.ALBUM_ID} IN (${heard.joinToString()})", null).toMap()
        val recent = heard.mapNotNull { id -> names[id]?.let { id to it } }.ifEmpty { read(album, music, "${MediaStore.Audio.Media.DATE_ADDED} DESC") }
        return recent.take(most).map { (id, name) -> Tile(Tile.Kind.Album, id.toString(), name, albumArtUri(id).toString()) }
    }

    private suspend fun stats(context: Context): StatsView {
        StatsReceiver.atMidnight(context)
        val s = ListeningStats.summary(context, firstDay())
        val top = s.top
        return StatsView(s.todayMs, s.weekMs, top?.title, top?.artist, top?.albumId?.takeIf { it >= 0 }?.let { albumArtUri(it).toString() })
    }
}
