@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.setup

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.lyrics.CarbonaraEar
import com.rigatoni534.pastaplayer.lyrics.CarbonaraLyrics
import com.rigatoni534.pastaplayer.lyrics.CarbonaraSync
import com.rigatoni534.pastaplayer.lyrics.LyricLine
import com.rigatoni534.pastaplayer.lyrics.Lyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.lyrics.LyricsRepository
import com.rigatoni534.pastaplayer.lyrics.LyricsSource
import com.rigatoni534.pastaplayer.lyrics.LyricsStage
import com.rigatoni534.pastaplayer.lyrics.LyricsState
import com.rigatoni534.pastaplayer.lyrics.Performance
import com.rigatoni534.pastaplayer.lyrics.SyncedLyrics
import com.rigatoni534.pastaplayer.lyrics.chorus
import com.rigatoni534.pastaplayer.lyrics.listenTo
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.artistText
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.keepMoving
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.springAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.math.sin

/** What a song's lyrics are good for on the setup page, the worst first. */
internal enum class LyricKind { None, Plain, Words, Timed }

/** Which song the setup sings along to. */
internal object SetupPick {
    const val MostSongs = 40
    const val MostMillis = 4_000L
    const val MostAsks = 6
    const val PauseMs = 700L

    class Found<S>(val song: S, val lyrics: Lyrics, val kind: LyricKind)

    /** What asking online about one song came to. */
    sealed interface Answer {
        class Has(val lyrics: Lyrics) : Answer
        data object Missing : Answer
        data object Unreachable : Answer
    }

    /**
     * Lines timed but not their words come first: there the listening has something to show. Then
     * lyrics that time every word, then ones with no times.
     */
    fun kind(lyrics: Lyrics?): LyricKind = when {
        lyrics == null || lyrics.lines.all { it.isBreak } -> LyricKind.None
        !lyrics.synced -> LyricKind.Plain
        lyrics.lines.any { it.words.isNotEmpty() } -> LyricKind.Words
        else -> LyricKind.Timed
    }

    /** The order to look in: the one shown last time, favorites, the most played, the rest as they come. */
    fun <S> order(songs: List<S>, last: (S) -> Boolean, favorite: (S) -> Boolean, plays: (S) -> Int): List<S> =
        songs.sortedWith(compareByDescending<S> { last(it) }.thenByDescending { favorite(it) }.thenByDescending { plays(it) })

    /** The best lyrics among the songs' own: stops at the first of the best kind, or when it's looked long enough. */
    suspend fun <S> own(songs: List<S>, read: suspend (S) -> Lyrics?, now: () -> Long = System::currentTimeMillis): Found<S>? {
        var best: Found<S>? = null
        val start = now()
        for (song in songs.take(MostSongs)) {
            if (now() - start >= MostMillis) break
            currentCoroutineContext().ensureActive()
            val lyrics = try {
                read(song)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val kind = kind(lyrics)
            if (lyrics == null || kind == LyricKind.None || (best != null && kind <= best.kind)) continue
            best = Found(song, lyrics, kind)
            if (kind == LyricKind.Timed) break
        }
        return best
    }

    /**
     * Asks about a few songs, one after another, and takes the first that has lyrics. Nothing is asked
     * unless [allowed] says so, right before each time; no connection ends it.
     */
    suspend fun <S> online(songs: List<S>, allowed: () -> Boolean, ask: suspend (S) -> Answer, pause: suspend () -> Unit = { delay(PauseMs) }): Found<S>? {
        for ((i, song) in songs.take(MostAsks).withIndex()) {
            if (i > 0) pause()
            if (!allowed()) return null
            when (val answer = ask(song)) {
                is Answer.Has -> {
                    val kind = kind(answer.lyrics)
                    if (kind != LyricKind.None) return Found(song, answer.lyrics, kind)
                }
                Answer.Missing -> {}
                Answer.Unreachable -> return null
            }
        }
        return null
    }

    /** The line to start at: where the chorus first comes, else the first that's sung. */
    fun spot(lines: List<LyricLine>): Int = chorus(lines).indexOfFirst { it }.takeIf { it >= 0 } ?: lines.indexOfFirst { !it.isBreak }.coerceAtLeast(0)

    /** The last line of the handful that starts at [spot]. */
    fun until(lines: List<LyricLine>, spot: Int, count: Int = 5): Int =
        (spot..lines.lastIndex).filter { !lines[it].isBreak }.take(count).lastOrNull() ?: spot
}

/** How the page finds lyrics: the app's own way, or a stand-in for pictures of it. */
internal class SingFinder(
    /** A song's own lyrics. Nothing is sent anywhere. */
    val read: suspend (Context, Song, String?) -> Lyrics? = { context, song, folder ->
        (LyricsRepository.load(context, PlayerController.itemOf(song), online = false, folder) as? LyricsState.Found)?.lyrics
    },
    /** Asks LRCLIB, which keeps what it finds. */
    val ask: suspend (Context, Song) -> SetupPick.Answer = { context, song ->
        when (val found = LyricsRepository.search(context, PlayerController.itemOf(song))) {
            is LyricsState.Found -> SetupPick.Answer.Has(found.lyrics)
            is LyricsState.Missing -> if (found.error) SetupPick.Answer.Unreachable else SetupPick.Answer.Missing
            LyricsState.Loading -> SetupPick.Answer.Missing
        }
    },
)

/** The song shown last, so that coming back to the page finds it at once. */
private var lastSung: Long? = null

/** What the top of the page is showing. */
private sealed interface Singing {
    data object Looking : Singing
    data object Asking : Singing
    data class Along(val pick: SetupPick.Found<Song>) : Singing
    data class Sample(val caption: String) : Singing
}

/** The queue, while the page has put a song on: given back when the page is left. */
private class Borrowed {
    var id by mutableStateOf<String?>(null)
        private set
    private var before: String? = null
    private var wasEmpty = false

    fun play(song: Song, from: Long) {
        val item = PlayerController.itemOf(song)
        if (id == null) {
            before = PlayerController.current?.mediaId
            wasEmpty = before == null
        }
        id = item.mediaId
        PlayerController.playItems(listOf(item), 0, from, PlayerController.repeat, play = true)
    }

    fun giveBack() {
        val mine = id ?: return
        val now = PlayerController.current?.mediaId
        // Something else has been put on since: that's not ours to stop.
        if (now != null && now != mine && now != before) return
        if (wasEmpty) PlayerController.remove(0) else PlayerController.pause()
    }
}

@Composable
internal fun LyricsStep(wide: Boolean, settings: AppSettings, change: SettingsChange, finder: SingFinder = remember { SingFinder() }) {
    val context = LocalContext.current
    val library = rememberLibrary()
    val songs = (library as? LibraryState.Ready)?.songs.orEmpty()
    val online by rememberUpdatedState(settings.lyricsOnline)
    var order by remember { mutableStateOf<List<Song>?>(null) }
    var pick by remember { mutableStateOf<SetupPick.Found<Song>?>(null) }
    var looked by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }

    // Their own lyrics first.
    LaunchedEffect(songs.isNotEmpty(), settings.lyricsFolder) {
        if (songs.isEmpty() || pick != null) return@LaunchedEffect
        looked = false
        val plays = try {
            ListeningStats.mostPlayed(context, SetupPick.MostSongs).associate { it.songId to it.plays }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        val sorted = SetupPick.order(songs, { it.id == lastSung }, { it.key in Favorites }, { plays[it.id] ?: 0 })
        order = sorted
        SetupPick.own(sorted, { finder.read(context, it, settings.lyricsFolder) })?.let { pick = it }
        looked = true
    }
    // None of their own: LRCLIB, but only once the switch is on.
    LaunchedEffect(looked, settings.lyricsOnline) {
        val sorted = order ?: return@LaunchedEffect
        if (!looked || pick != null || !settings.lyricsOnline) return@LaunchedEffect
        asking = true
        try {
            // LRCLIB goes by title and artist: without both there's nothing to ask.
            val known = sorted.filter { it.title.isNotBlank() && it.artist != MusicLibrary.UnknownArtist }
            SetupPick.online(known, { online }, { finder.ask(context, it) })?.let { pick = it }
        } finally {
            asking = false
        }
    }
    pick?.let { lastSung = it.song.id }

    val sung = pick
    val timed = sung?.takeIf { it.kind == LyricKind.Timed || it.kind == LyricKind.Words }

    // Then Carbonara-Sync listens, the same as in the player, which keeps what it hears.
    var heard by remember(sung, settings.lyricsListen) { mutableStateOf<Performance?>(null) }
    var listening by remember(sung, settings.lyricsListen) { mutableStateOf(false) }
    LaunchedEffect(sung, settings.lyricsListen) {
        if (sung == null || sung.kind != LyricKind.Timed || !settings.lyricsListen) return@LaunchedEffect
        val length = sung.song.durationMs
        if (length <= 0 || sung.lyrics.lines.none(CarbonaraSync::byEar)) return@LaunchedEffect
        val item = PlayerController.itemOf(sung.song)
        listening = true
        try {
            val before = CarbonaraEar.recall(context, item.mediaId, sung.lyrics)
            CarbonaraEar.remember(context)
            // A moment with the guessed times first, and for the page to settle.
            delay(if (before == null) 1_500 else 1_000)
            heard = listenTo(context, item, sung.lyrics, length)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The lines' own times do.
        } finally {
            listening = false
        }
    }

    val borrowed = remember { Borrowed() }
    DisposableEffect(borrowed) { onDispose { borrowed.giveBack() } }
    val live = sung != null && borrowed.id == sung.song.id.toString() && PlayerController.current?.mediaId == borrowed.id

    // The words go by a clock of their own, silently, until the song is really playing.
    val calm = LocalMotion.current == 0f
    val guessed = remember(timed) { timed?.let { CarbonaraLyrics(it.lyrics, it.song.durationMs) } }
    val synced = remember(timed, heard) { timed?.let { t -> if (heard == null) guessed else CarbonaraLyrics(t.lyrics, t.song.durationMs, heard) } }
    val spot = remember(timed) { timed?.let { SetupPick.spot(it.lyrics.lines) } ?: 0 }
    val from = synced?.let { (it.full.lines[spot].startMs - 600).coerceAtLeast(0) } ?: 0L
    val clock = remember(timed) { mutableLongStateOf(from) }
    LaunchedEffect(synced, live, calm) {
        if (synced == null || timed == null || live) return@LaunchedEffect
        if (calm) {
            clock.longValue = synced.full.lines[spot].startMs + 900
            return@LaunchedEffect
        }
        val last = SetupPick.until(synced.full.lines, spot)
        val span = (synced.full.endOf(last, timed.song.durationMs) + 900 - from).coerceAtLeast(2_000)
        var first = 0L
        keepMoving(smooth = true) { t ->
            if (first == 0L) first = t
            clock.longValue = from + (t - first) / 1_000_000 % span
        }
    }
    val real = PlayerController.rememberFramePosition()
    val isLive = rememberUpdatedState(live)
    val position = remember(clock) { derivedStateOf { if (isLive.value) real.value else clock.longValue } }
    val lyricStage = remember(timed) { LyricsStage(side = 20.dp) }
    LaunchedEffect(lyricStage, lyricStage.motion.moving, calm) { if (calm) lyricStage.motion.still() else lyricStage.motion.run() }

    val showing: Singing = when {
        sung != null -> Singing.Along(sung)
        library == LibraryState.Loading || (songs.isNotEmpty() && !looked) -> Singing.Looking
        asking -> Singing.Asking
        songs.isNotEmpty() && !settings.lyricsOnline -> Singing.Sample("None of your songs have lyrics yet")
        else -> Singing.Sample("Lyrics show up here once a song has them")
    }
    val line = when {
        sung == null -> "Lyrics light up word by word. Yours come from your song files and .lrc files."
        sung.lyrics.source == LyricsSource.Online -> "Lyrics light up word by word. LRCLIB had these for one of your songs."
        else -> "Lyrics light up word by word. Here's one of yours."
    }
    val motion = MaterialTheme.motionScheme
    val haptics = rememberHaptics()

    StepPage(
        wide, "Sing along", line, share = if (sung != null) 0.54f else 0.46f,
        stage = {
            AnimatedContent(
                showing,
                Modifier.widthIn(max = 520.dp).heightIn(max = 640.dp).fillMaxSize(),
                contentKey = { if (it is Singing.Along) it.pick.song.id else it },
                transitionSpec = {
                    if (calm) fadeIn() togetherWith fadeOut()
                    else (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f)) togetherWith fadeOut(motion.fastEffectsSpec())
                },
                contentAlignment = Alignment.Center,
                label = "singing",
            ) { s ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when (s) {
                        Singing.Looking -> Waiting("Looking through your songs…")
                        Singing.Asking -> Waiting("Asking LRCLIB…")
                        is Singing.Sample -> LyricsSample(s.caption)
                        is Singing.Along -> SongCard(
                            s.pick.song,
                            playing = live && PlayerController.isPlaying,
                            onPlay = {
                                haptics.tap()
                                when {
                                    live && PlayerController.isPlaying -> PlayerController.pause()
                                    live -> PlayerController.toggle()
                                    else -> borrowed.play(s.pick.song, from)
                                }
                            },
                        ) {
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                val roomy = maxHeight >= 220.dp
                                Column(Modifier.fillMaxSize()) {
                                    Box(Modifier.weight(1f).fillMaxWidth()) {
                                        if (s.pick.kind == LyricKind.Plain) Plain(s.pick, settings.lyricsOnline, Modifier.fillMaxSize()) { pick = it }
                                        else if (synced != null) {
                                            SyncedLyrics(
                                                synced, prefsOf(settings), position, lyricStage, 20.dp, 0.dp, 0.dp, false,
                                                Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = "The song's lyrics, lighting up word by word" },
                                                sourced = false,
                                                onLine = {},
                                            )
                                            // Only to look at: touches go past it, to the page.
                                            Box(Modifier.matchParentSize().pointerInput(Unit) {})
                                        }
                                    }
                                    if (guessed != null && (listening || heard != null)) {
                                        Listening(guessed, synced.takeIf { heard != null }, heard, spot, position, words = roomy)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    ) {
        BigSwitch(
            "Look up lyrics online",
            "For songs with none of their own, sends the title, artist, album and length to LRCLIB, a free lyrics library.",
            settings.lyricsOnline,
        ) { v -> change { it.copy(lyricsOnline = v) } }
    }
}

/** The lyrics as this person has them set, at a size that fits the card. */
private fun prefsOf(s: AppSettings) = LyricsPrefs(
    blur = s.lyricsBlur, glow = s.lyricsGlow, size = s.lyricsSize.coerceAtMost(1f), align = s.lyricsAlign, spacing = s.lyricsSpacing.coerceAtMost(1.2f),
    font = s.lyricsFont, weight = s.lyricsWeight, wordStyle = s.lyricsWordStyle, sungColor = s.lyricsSungColor,
    upcomingColor = s.lyricsUpcomingColor, backingColor = s.lyricsBackingColor,
)

/** The song's cover and name, a button to hear it, and its [lyrics] under them. */
@Composable
private fun SongCard(song: Song, playing: Boolean, onPlay: () -> Unit, lyrics: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), shape = rounded(40.dp), color = c.surfaceContainer) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(song.artUri, Modifier.size(52.dp), shape = rounded(20.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(song.title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artistText, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(onClick = onPlay) {
                    Icon(painterResource(if (playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (playing) "Pause" else "Hear it", maxLines = 1)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { lyrics() }
        }
    }
}

@Composable
private fun Waiting(what: String) {
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
        LoadingIndicator(Modifier.size(96.dp))
        Text(what, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/** Lyrics without times, shown as that, with a way to look for timed ones when lookups are on. */
@Composable
private fun Plain(pick: SetupPick.Found<Song>, online: Boolean, modifier: Modifier, onBetter: (SetupPick.Found<Song>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val item = remember(pick.song) { PlayerController.itemOf(pick.song) }
    var looking by remember(pick) { mutableStateOf(false) }
    var said by remember(pick) { mutableStateOf(if (LyricsRepository.knownUnsynced(item)) "LRCLIB doesn't have these synced yet." else null) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 12.dp)) {
        Text("Not synced", style = MaterialTheme.typography.labelLarge, color = c.primary)
        if (online) {
            if (said != null) Text(said.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            else if (looking) Row(verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(36.dp))
                Text("Searching LRCLIB…", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            } else FilledTonalButton(
                onClick = {
                    looking = true
                    scope.launch {
                        when (LyricsRepository.findSynced(context, item)) {
                            LyricsRepository.Sought.Found -> LyricsRepository.cached(item)?.let { onBetter(SetupPick.Found(pick.song, it, SetupPick.kind(it))) }
                            LyricsRepository.Sought.None -> said = "LRCLIB doesn't have these synced yet."
                            LyricsRepository.Sought.Error -> said = "Couldn't reach LRCLIB."
                        }
                        looking = false
                    }
                },
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Icon(painterResource(R.drawable.ms_search), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Find synced lyrics")
            }
        }
        Spacer(Modifier.height(8.dp))
        for (l in pick.lyrics.lines.take(12)) {
            if (l.isBreak) Spacer(Modifier.height(12.dp))
            else Text(l.text, Modifier.fillMaxWidth().padding(vertical = 3.dp), style = MaterialTheme.typography.titleLarge)
        }
    }
}

/**
 * Carbonara-Sync at work on one line. While it listens, the words float over a wave at their guessed
 * times; when it's heard the song they spring to where they're really sung, and the bars settle into
 * how loud the singer is there.
 */
@Composable
private fun Listening(
    guessed: CarbonaraLyrics,
    found: CarbonaraLyrics?,
    heard: Performance?,
    line: Int,
    position: State<Long>,
    words: Boolean,
) {
    val c = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val before = remember(guessed, line) { guessed.timing.words(line) }
    val after = remember(found, line) { found?.timing?.words(line)?.takeIf { it.size == before.size } }
    val text = guessed.timing.vocals[line].lead
    val snap = remember(guessed) { Animatable(0f) }
    LaunchedEffect(found != null) {
        if (found == null) snap.snapTo(0f)
        else if (motion == 0f) snap.snapTo(1f)
        else snap.animateTo(1f, springAt(motion, 0.55f, 160f))
    }
    var wave by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(found == null, motion > 0f) {
        if (found == null && motion > 0f) keepMoving(smooth = true) { wave = (it / 1_000_000 % 100_000) / 180f }
    }
    // The stretch of the song the line takes, as guessed and as heard.
    val all = before + after.orEmpty()
    val start = (all.minOfOrNull { it.startMs } ?: 0L) - 150
    val length = ((all.maxOfOrNull { it.endMs } ?: 0L) + 150 - start).coerceAtLeast(1)

    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Text(
            if (found == null) "Listening for each word…" else "Every word, timed to the voice",
            Modifier.padding(bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.labelLarge,
            color = c.primary,
        )
        if (words && before.isNotEmpty()) Layout(
            content = {
                before.forEachIndexed { i, w ->
                    val sung by remember(w, after, found) { derivedStateOf { found != null && position.value >= (after?.get(i) ?: w).startMs } }
                    Text(
                        text.substring(w.from, w.to),
                        Modifier
                            .graphicsLayer { translationY = (1f - snap.value) * sin(wave + i * 0.9f) * 3.dp.toPx() }
                            .background(if (sung) c.primary else c.surfaceContainerHighest, rounded(8.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sung) c.onPrimary else c.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
        ) { measurables, constraints ->
            val placed = measurables.map { it.measure(Constraints()) }
            val width = constraints.maxWidth
            val gap = 2.dp.roundToPx()
            // Where each word goes for given start times: along the line by time, on the first row with room.
            fun spots(starts: List<Long>): List<Pair<Int, Int>> {
                val ends = IntArray(3)
                return placed.mapIndexed { i, p ->
                    val x = ((starts[i] - start).toFloat() / length * width).toInt().coerceIn(0, (width - p.width).coerceAtLeast(0))
                    val row = ends.indices.firstOrNull { ends[it] <= x } ?: ends.indices.minBy { ends[it] }
                    val at = maxOf(x, ends[row]).coerceAtMost((width - p.width).coerceAtLeast(0))
                    ends[row] = at + p.width + gap
                    at to row
                }
            }
            val a = spots(before.map { it.startMs })
            val b = after?.let { heardAt -> spots(heardAt.map { it.startMs }) } ?: a
            val rowHeight = (placed.maxOfOrNull { it.height } ?: 0) + gap
            val rows = (maxOf(a.maxOf { it.second }, b.maxOf { it.second }) + 1)
            layout(width, rows * rowHeight) {
                val s = snap.value
                placed.forEachIndexed { i, p ->
                    p.place(
                        (a[i].first + (b[i].first - a[i].first) * s).toInt(),
                        ((a[i].second + (b[i].second - a[i].second) * s) * rowHeight).toInt(),
                    )
                }
            }
        }
        val idle = c.outlineVariant
        val played = c.primary
        Canvas(Modifier.fillMaxWidth().height(36.dp).padding(top = 4.dp)) {
            val bars = (size.width / 7.dp.toPx()).toInt().coerceAtLeast(1)
            val step = size.width / bars
            val s = snap.value.coerceIn(0f, 1f)
            for (i in 0 until bars) {
                val at = start + (length * (i + 0.5f) / bars).toLong()
                val waiting = 0.2f + 0.25f * (sin(wave + i * 0.45f) + 1f)
                val loud = heard?.loudness(at)?.coerceIn(0.08f, 1f) ?: waiting
                val h = (waiting + (loud - waiting) * s) * size.height
                val x = (i + 0.5f) * step
                drawLine(
                    lerp(idle, if (position.value >= at) played else idle, s),
                    androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2),
                    androidx.compose.ui.geometry.Offset(x, (size.height + h) / 2),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
