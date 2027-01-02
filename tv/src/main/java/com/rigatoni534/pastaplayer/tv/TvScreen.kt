@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import com.rigatoni534.pastaplayer.ui.LyricsMotion
import com.rigatoni534.pastaplayer.ui.focusPop
import com.rigatoni534.pastaplayer.ui.grows
import com.rigatoni534.pastaplayer.ui.travelAt
import com.rigatoni534.pastaplayer.ui.appears
import com.rigatoni534.pastaplayer.ui.bouncy
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.springIn
import com.rigatoni534.pastaplayer.ui.rememberEntrance
import com.rigatoni534.pastaplayer.ui.rounded
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.rigatoni534.pastaplayer.ui.Corners
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.extras.SnowfallOverlay
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.home.BouncingShapes
import com.rigatoni534.pastaplayer.home.ExpressiveConfig
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.LeftSide
import com.rigatoni534.pastaplayer.layout.RightSide
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.TvNowPlaying
import com.rigatoni534.pastaplayer.layout.TvReady
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.layout.ordered
import com.rigatoni534.pastaplayer.layout.shows
import com.rigatoni534.pastaplayer.layout.side
import com.rigatoni534.pastaplayer.layout.size
import com.rigatoni534.pastaplayer.feedback.FeedbackPopup
import com.rigatoni534.pastaplayer.lyrics.FullLyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsMode
import com.rigatoni534.pastaplayer.lyrics.LyricsPane
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.lyrics.LyricsRepository
import com.rigatoni534.pastaplayer.lyrics.LyricsStage
import com.rigatoni534.pastaplayer.lyrics.LyricsState
import com.rigatoni534.pastaplayer.lyrics.rememberLyrics
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.PlayPauseIcon
import com.rigatoni534.pastaplayer.player.PlayerBackground
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.player.prepareCoverColors
import com.rigatoni534.pastaplayer.player.rememberCoverSeed
import com.rigatoni534.pastaplayer.player.title
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.stats.BarChart
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.stats.ListeningSummary
import com.rigatoni534.pastaplayer.stats.RangeStats
import com.rigatoni534.pastaplayer.stats.SongStat
import com.rigatoni534.pastaplayer.stats.StatsRange
import com.rigatoni534.pastaplayer.stats.firstDay
import com.rigatoni534.pastaplayer.stats.listeningTime
import com.rigatoni534.pastaplayer.sync.Nearby
import com.rigatoni534.pastaplayer.sync.Followed
import com.rigatoni534.pastaplayer.sync.Group
import com.rigatoni534.pastaplayer.sync.SongElsewhere
import com.rigatoni534.pastaplayer.sync.pickElsewhere
import com.rigatoni534.pastaplayer.sync.Peer
import com.rigatoni534.pastaplayer.sync.QueuedSong
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.sync.kindIcon
import com.rigatoni534.pastaplayer.sync.ownAddress
import com.rigatoni534.pastaplayer.sync.spaced
import com.rigatoni534.pastaplayer.ui.FrostTint
import com.rigatoni534.pastaplayer.ui.MarqueeText
import com.rigatoni534.pastaplayer.ui.SlideSqueeze
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.expressiveSwap
import com.rigatoni534.pastaplayer.ui.frostFinish
import com.rigatoni534.pastaplayer.ui.frosted
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import com.rigatoni534.pastaplayer.update.UpdatePopup
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * All there is on the TV: a code to pair it with, and after that only what's playing, on the TV
 * itself or, while it isn't playing anything, on the device that is.
 */
@Composable
fun TvScreen(settings: AppSettings, change: SettingsChange = {}, onAllow: () -> Unit = {}, itemOf: (Peer, QueuedSong) -> MediaItem? = RemoteSongs::item) {
    val item = PlayerController.current
    val seed = rememberCoverSeed(item?.cover)
    PastaPlayerTheme(settings.copy(themeMode = ThemeMode.Dark), seed) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(Modifier.fillMaxSize().background(Floor)) {
                val peers by Sync.node.peers.collectAsState()
                Sync.Look()
                val context = LocalContext.current
                LaunchedEffect(Unit) {
                    Playlists.load(context)
                    Favorites.load(context)
                }
                // Covers that couldn't be had needn't wait once their device is back.
                val answering = peers.filter { Sync.around[it.id]?.here == true }.map { it.id }
                LaunchedEffect(answering) { answering.forEach(RemoteSongs::answering) }
                val shown = showElsewhere(peers, itemOf)
                var pairing by remember { mutableStateOf(false) }
                // The statistics page, and whether it was just left.
                var reading by remember { mutableStateOf(false) }
                var wasReading by remember { mutableStateOf(false) }
                // The settings, likewise.
                var setting by remember { mutableStateOf(false) }
                // The libraries of the other devices.
                var browsing by remember { mutableStateOf(false) }
                var wasSetting by remember { mutableStateOf(false) }
                val known = remember { peers.mapTo(HashSet()) { it.id } }
                // Paired: straight on to what's playing.
                LaunchedEffect(peers) { if (peers.any { known.add(it.id) }) pairing = false }
                // Left paused for a while, it's as good as nothing. The song's still a press away.
                val playing = PlayerController.isPlaying
                val resting by produceState(false, item?.mediaId, playing, pairing) {
                    value = false
                    if (item != null && !playing && !pairing) {
                        delay(90_000)
                        value = true
                    }
                }
                // Done with the player: Home, with the music left as it is. Something starting to play again brings it back.
                var away by remember { mutableStateOf(false) }
                var quiet by remember { mutableStateOf(false) }
                LaunchedEffect(playing) {
                    if (playing) {
                        if (quiet) away = false
                        quiet = false
                    } else {
                        // A moment without sound between two songs isn't a stop.
                        delay(3_000)
                        quiet = true
                    }
                }
                // The shapes, for the cards over them to be frosted.
                val shapes = rememberLayerBackdrop()
                val prefs = remember(settings) {
                    LyricsPrefs(
                        online = settings.lyricsOnline, blur = settings.lyricsBlur, glow = settings.lyricsGlow, size = settings.lyricsSize,
                        // Listening to a song takes its file, which isn't here.
                        listen = false,
                        effects = settings.lyricsEffects,
                        align = settings.lyricsAlign, spacing = settings.lyricsSpacing, font = settings.lyricsFont, weight = settings.lyricsWeight,
                        wordStyle = settings.lyricsWordStyle, sungColor = settings.lyricsSungColor, upcomingColor = settings.lyricsUpcomingColor,
                        backingColor = settings.lyricsBackingColor,
                    )
                }
                if (item != null) GetNextReady(item, shown, prefs, itemOf)
                val onShow = item != null && !resting && !away && !pairing && !reading && !setting && !browsing && peers.isNotEmpty()
                LaunchedEffect(onShow) { if (!onShow) LyricsMode.full = false }
                val allowed = Nearby.allowed(LocalContext.current)
                val floating = allowed && (peers.isEmpty() || pairing || reading || setting || browsing || item == null || resting || away)
                // Frosted glass can be turned off, and then there's nothing to record for it.
                val glass = shapes.takeIf { settings.tvFrost }
                // Home left alone for a while: the shapes, and nothing else. Any button brings it back.
                val idle = allowed && peers.isNotEmpty() && !pairing && !reading && !setting && !browsing && (item == null || resting || away)
                Screensaver.Watch(idle)
                val visible by animateFloatAsState(if (Screensaver.on) 0f else 1f, tween(900), label = "screensaver")
                // Solid all over, or what's under frosted glass would show through it as sharp as it is.
                Box(if (floating && glass != null) Modifier.fillMaxSize().layerBackdrop(shapes).background(Floor) else Modifier.fillMaxSize()) {
                    // Nothing under the full screen lyrics needs drawing.
                    if (item != null && !resting && !away && !LyricsMode.covering) {
                        PlayerBackground(item.cover, PlayerController.isPlaying)
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
                        // Asked for on Now Playing too. Where they're floating already, they're drawn below.
                        if (settings.tvPlayerShapes && !floating) BouncingShapes(Modifier.fillMaxSize().graphicsLayer { alpha = 0.7f }, config = ExpressiveConfig.Home)
                    }
                    // Not drawn behind the statistics, which have to scroll smoothly: they'd be all but covered anyway.
                    if (floating) BouncingShapes(Modifier.fillMaxSize().graphicsLayer { alpha = if (reading) 0f else 1f }, config = ExpressiveConfig.Home, running = !reading)
                }
                val motion = LocalMotion.current
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = visible
                    // For the screensaver the page draws back as it fades, and comes forward again after.
                    val s = 1f - 0.04f * (1f - visible) * travelAt(motion)
                    scaleX = s
                    scaleY = s
                }) { when {
                    !allowed -> Page { Message("Allow it to use your Wi-Fi", "PastaPlayer needs it to find your phone and your PC.") {
                        TvButton(R.drawable.ms_check, "Allow", first = true, onClick = onAllow)
                    } }
                    peers.isEmpty() || pairing -> {
                        BackHandler(enabled = peers.isNotEmpty()) { pairing = false }
                        Page { PairPage(peers, glass) { pairing = false } }
                    }
                    setting -> Page { TvSettings(settings, change, glass) {
                        setting = false
                        wasSetting = true
                    } }
                    browsing -> Page { TvLibrary(peers, glass, onPlayed = { browsing = false; away = false }) { browsing = false } }
                    reading -> Page { TvStats {
                        reading = false
                        wasReading = true
                    } }
                    item != null && !resting && !away -> {
                        BackHandler { away = true }
                        if (!LyricsMode.covering) Page { TvPlayer(item, shown, peers, prefs, settings, itemOf, onHome = { away = true }, onSettings = { setting = true }, onLibrary = { browsing = true }) { pairing = true } }
                    }
                    else -> {
                        // The remote's back on the statistics after those, and on the button any other time.
                        DisposableEffect(Unit) {
                            onDispose {
                                wasReading = false
                                wasSetting = false
                            }
                        }
                        Ready(peers, item, glass, settings, wasReading, wasSetting, onPlayer = { away = false }, onStats = { reading = true }, onSettings = { setting = true }, onLibrary = { browsing = true }) { pairing = true }
                    }
                } }
                BackHandler(enabled = Screensaver.on) { Screensaver.wake() }
                // Snow, in season, if it's on. A TV can't be tilted or shaken clear, so it only piles up a little,
                // and there's less of it than on a phone, for the TV's sake.
                if (settings.snowfall && snowSeason()) SnowfallOverlay(
                    pileUp = settings.snowPile, speed = settings.snowSpeed, rate = settings.snowRate.coerceAtMost(2f),
                    saveKey = "tv", scale = 0.6f, covered = LyricsMode.covering, deepest = 22f,
                )
                LyricsMotion { FullLyrics(playerOpen = onShow, prefs) {} }
                UpdatePopup()
                // Nothing to have enjoyed yet on a TV that isn't paired.
                FeedbackPopup(settings, change, inUse = peers.isNotEmpty())
            }
        }
    }
}

/** Nothing's on: Home's shapes drifting about, and what you've listened to, on all your devices together. */
@Composable
private fun Ready(
    peers: List<Peer>, left: MediaItem?, shapes: Backdrop?, settings: AppSettings, statsFirst: Boolean, settingsFirst: Boolean,
    onPlayer: () -> Unit, onStats: () -> Unit, onSettings: () -> Unit, onLibrary: () -> Unit, onDevices: () -> Unit,
) {
    val layout = remember(settings.layouts) { settings.layout(ScreenId.Home, TvReady.specs, TvReady.default) }
    val statsLeft = layout.side(TvReady.Stats, RightSide) == LeftSide
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            val entrance = rememberEntrance()
            if (layout.shows(TvReady.Stats) && statsLeft) ReadyStats(shapes, statsFirst, onStats, Modifier.width(400.dp))
            Column(Modifier.weight(1f).padding(start = if (statsLeft) 40.dp else 0.dp, end = if (statsLeft) 0.dp else 40.dp).springIn(entrance, 0)) {
                val title = layout.shows(TvReady.Title)
                if (title) Text("Ready\nwhen\nyou are", style = MaterialTheme.typography.displayLargeEmphasized, fontWeight = FontWeight.SemiBold)
                val playing = PlayerController.isPlaying
                if (layout.shows(TvReady.Status)) Text(if (left != null) "${left.title} is ${if (playing) "playing" else "paused"}." else waitingFor(peers), Modifier.padding(top = 14.dp, bottom = 28.dp), style = MaterialTheme.typography.titleMedium, color = Soft)
                else if (title) Spacer(Modifier.height(28.dp))
                val buttons = layout.ordered(TvReady.Buttons).filter { it != TvReady.Carry || left != null }
                // Where the remote starts, unless it's on its way back to something else.
                val start = if (statsFirst || settingsFirst) null
                    else buttons.firstOrNull { it == TvReady.Carry } ?: buttons.firstOrNull { it == TvReady.Library } ?: buttons.firstOrNull()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (kind in buttons) key(kind) {
                        when (kind) {
                            TvReady.Carry -> TvButton(if (playing) R.drawable.ms_music_note_fill else R.drawable.ms_play_arrow_fill, if (playing) "Now playing" else "Carry on", first = start == kind) {
                                if (!playing) PlayerController.toggle()
                                onPlayer()
                            }
                            TvReady.Library -> TvButton(R.drawable.ms_library_music, "Library", first = start == kind, onClick = onLibrary)
                            TvReady.Devices -> TvButton(R.drawable.ms_devices, "Devices", first = start == kind, onClick = onDevices)
                            TvReady.Settings -> TvButton(R.drawable.ms_settings, "Settings", first = settingsFirst || start == kind, onClick = onSettings)
                        }
                    }
                }
            }
            if (layout.shows(TvReady.Stats) && !statsLeft) ReadyStats(shapes, statsFirst, onStats, Modifier.width(400.dp))
        }
        if (layout.shows(TvReady.Clock)) {
            Clock(Modifier.align(if (layout.side(TvReady.Clock, RightSide) == LeftSide) Alignment.TopStart else Alignment.TopEnd).padding(horizontal = 40.dp, vertical = 18.dp))
        }
    }
}

private val Floor = Color(0xFF0B0A0A)
internal val Soft = Color.White.copy(alpha = 0.75f)

private class Listened(val all: ListeningSummary, val week: RangeStats, val top: List<SongStat>)

@Composable
private fun ReadyStats(shapes: Backdrop?, first: Boolean, onOpen: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val version = ListeningStats.version
    val stats by produceState<Listened?>(null, version) {
        value = runCatching {
            Listened(ListeningStats.summary(context, firstDay()), ListeningStats.range(context, StatsRange.Week, firstDay()), ListeningStats.mostPlayed(context, 4))
        }.getOrNull() ?: value
    }
    val s = stats ?: return Spacer(modifier)
    if (s.all.allMs == 0L) return Spacer(modifier)
    val entrance = rememberEntrance()
    // Frosted as one, because blurring what's under each part by itself is too much for a TV.
    val heights = remember { mutableStateListOf(0, 0, 0) }
    val parts = remember(heights.toList()) { stacked(heights.filter { it > 0 }) }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val grow by animateFloatAsState(if (focused) 1.03f else 1f, grows(), label = "stats")
    val focus = remember { FocusRequester() }
    if (first) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(modifier.springIn(entrance, 1).graphicsLayer { scaleX = grow; scaleY = grow }.focusRequester(focus).picked(focused, parts).clickable(source, null, onClickLabel = "Open the statistics", onClick = onOpen)) {
        // Only once it's known how tall they are: glass sticks to the outline it starts with.
        if (heights[0] > 0) key(parts, shapes) { Spacer(Modifier.matchParentSize().frosted(shapes, parts, c.surfaceContainer, plain = if (shapes != null) 0.92f else 1f)) }
        Column(verticalArrangement = Arrangement.spacedBy(PartGap)) {
            Part(Modifier.onSizeChanged { heights[0] = it.height }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(end = 14.dp).size(52.dp).background(c.primaryContainer, MaterialShapes.Cookie12Sided.toShape()), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ms_bar_chart), null, Modifier.size(24.dp), tint = c.onPrimaryContainer)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("You've listened for", style = MaterialTheme.typography.labelLarge, color = Soft)
                        Text(listeningTime(s.all.allMs), style = MaterialTheme.typography.headlineLargeEmphasized, fontWeight = FontWeight.Bold, color = c.primary, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Plays", style = MaterialTheme.typography.labelLarge, color = Soft)
                        Text("${s.all.plays}", style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                    }
                }
            }
            Part(Modifier.onSizeChanged { heights[1] = it.height }) {
                Row(Modifier.padding(bottom = 10.dp)) {
                    Text("This week: ${listeningTime(s.all.weekMs)}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text("Today: ${listeningTime(s.all.todayMs)}", style = MaterialTheme.typography.titleMedium, color = c.primary, maxLines = 1)
                }
                // Today's bar stands out.
                val now = LocalDateTime.now()
                BarChart(StatsRange.Week, s.week.bars, StatsRange.Week.barOf(now, StatsRange.Week.start(now, firstDay())), height = 84.dp) {}
            }
            if (s.top.isNotEmpty()) Part(Modifier.onSizeChanged { heights[2] = it.height }) {
                Text("Top songs", Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleMedium)
                val most = s.top.maxOf { it.plays }.coerceAtLeast(1)
                for ((i, song) in s.top.withIndex()) {
                    // Each one's bar is as long as it was played often, with its name on it. First place gets a sunburst, as on the phone.
                    Row(Modifier.padding(vertical = 2.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp).background(if (i == 0) c.primary else if (i < 3) c.secondaryContainer else Color.Transparent, (if (i == 0) MaterialShapes.Sunny else MaterialShapes.Cookie9Sided).toShape()),
                            contentAlignment = Alignment.Center,
                        ) { Text("${i + 1}", style = MaterialTheme.typography.labelMediumEmphasized, color = if (i == 0) c.onPrimary else if (i < 3) c.onSecondaryContainer else c.onSurfaceVariant) }
                        Box(Modifier.padding(start = 8.dp).weight(1f).fillMaxHeight()) {
                            Box(Modifier.fillMaxWidth(song.plays.toFloat() / most).fillMaxHeight().background(if (i == 0) c.primaryContainer else c.secondaryContainer, rounded(12.dp)))
                            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(song.title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${song.plays}", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge, color = Soft)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One of the parts the statistics are stacked from. */
@Composable
private fun Part(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp), content = content)

private val PartGap = 4.dp

/** Parts of these heights on top of each other, rounder at the ends of the stack. */
private fun stacked(heights: List<Int>) = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = with(density) {
        val round = CornerRadius(32.dp.rounded().toPx())
        val slight = CornerRadius(8.dp.rounded().toPx())
        var y = 0f
        Outline.Generic(Path().apply {
            for ((i, h) in heights.withIndex()) {
                val top = if (i == 0) round else slight
                val bottom = if (i == heights.lastIndex) round else slight
                addRoundRect(RoundRect(Rect(0f, y, size.width, y + h), top, top, bottom, bottom))
                y += h + PartGap.roundToPx()
            }
        })
    }
}

private fun waitingFor(peers: List<Peer>): String {
    val here = peers.filter { Sync.around[it.id]?.here == true }.map { it.name }
    return if (here.isEmpty()) "Open PastaPlayer on ${peers.joinToString(" or ") { it.name }}."
    else "Play something on ${here.joinToString(" or ")} and it shows up here."
}

/** Shows another device's song while this one has none playing. Returns that device, or null for the TV's own. */
@Composable
private fun showElsewhere(peers: List<Peer>, itemOf: (Peer, QueuedSong) -> MediaItem?): Peer? {
    // Whoever's playing; this TV first. Then whoever has something on.
    val pick = pickElsewhere(peers, Sync.around, PlayerController.ownPlaying, PlayerController.own != null)
    val last = remember { arrayOfNulls<SongElsewhere>(1) }
    val grouped = Group.host
    LaunchedEffect(pick?.first?.id, pick?.second, grouped) {
        // Following a sync group, which shows its own.
        if (grouped != null) return@LaunchedEffect
        val before = last[0]
        val song = pick?.second?.playing?.song
        val item = song?.let { s -> before?.item?.takeIf { before.peer.id == pick.first.id && before.song == s } ?: itemOf(pick.first, s) }
        val now = if (item != null) SongElsewhere(pick.first, item, pick.second, before) else null
        last[0] = now
        PlayerController.show(now?.let(::Followed))
    }
    return grouped?.let { id -> peers.firstOrNull { it.id == id } } ?: pick?.first
}

@Composable
private fun TvPlayer(
    item: MediaItem, there: Peer?, peers: List<Peer>, prefs: LyricsPrefs, settings: AppSettings, itemOf: (Peer, QueuedSong) -> MediaItem?,
    onHome: () -> Unit, onSettings: () -> Unit, onLibrary: () -> Unit, onDevices: () -> Unit,
) {
    val layout = remember(settings.layouts) { settings.layout(ScreenId.NowPlaying, TvNowPlaying.specs, TvNowPlaying.default) }
    val loader = rememberLyrics(item, prefs)
    val words = layout.shows(TvNowPlaying.Lyrics) && (loader.state as? LyricsState.Found)?.lyrics?.synced == true
    // The cover and the card on one side, the words on the other.
    val right = layout.side(TvNowPlaying.Cover, LeftSide) == RightSide
    val coverSize = layout.size(TvNowPlaying.Cover)
    val large = coverSize == BlockSize.Large
    val play = remember { FocusRequester() }
    // Below the buttons there's a place for the remote where nothing looks picked, to watch in peace.
    val rest = remember { FocusRequester() }
    var resting by remember { mutableStateOf(false) }
    val toRest = {
        resting = true
        runCatching { rest.requestFocus() }
        Unit
    }
    Box(Modifier.fillMaxSize()) {
        // TVs may cut off the edges.
        // The lyrics have their own room at the sides, which makes up what's taken off here.
        Row(
            Modifier.fillMaxSize().padding(start = if (words && right) 24.dp else 56.dp, end = if (words && !right) 24.dp else 56.dp, top = if (large) 20.dp else 32.dp, bottom = if (large) 20.dp else 32.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            val motion = MaterialTheme.motionScheme
            val level = LocalMotion.current
            @Composable
            fun Cover(side: Dp) = AnimatedContent(item, contentKey = { it.cover ?: it.mediaId }, transitionSpec = { expressiveSwap(motion, level = level) }, label = "cover") {
                TvCover(it.cover, Modifier.size(side), rounded(38.dp), side * 0.38f)
            }
            @Composable
            fun Words() = Box(
                // Going over to them with the remote gives them the whole screen.
                Modifier.weight(1f).fillMaxHeight().focusProperties { onEnter = { LyricsMode.full = true; cancelFocusChange() } },
            ) {
                LyricsMotion { LyricsPane(loader, prefs, remember(item.mediaId, settings.tvCoverButtons) { LyricsStage(side = if (settings.tvCoverButtons) 40.dp else 68.dp) }, top = 40.dp, cover = 0.dp, bottom = 40.dp, behindControls = false, modifier = Modifier.fillMaxSize()) }
            }
            if (words && right) {
                Words()
                Spacer(Modifier.width(16.dp))
            }
            // With the buttons on it, the cover moves to the left and what's next fills the room beside it,
            // over the player's card.
            if (settings.tvCoverButtons) Column(Modifier.width(if (words) 500.dp else 600.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                val side = when (coverSize) {
                    BlockSize.Small -> 208.dp
                    BlockSize.Normal -> 236.dp
                    BlockSize.Large -> 256.dp
                }
                val next = layout.shows(TvNowPlaying.UpNext)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (next) Arrangement.spacedBy(14.dp) else Arrangement.Center) {
                    Box(Modifier.size(side)) {
                        Cover(side)
                        OnCover(item, side, layout, there, peers, onHome, onDevices, onSettings, onLibrary)
                    }
                    if (next) UpNext(item, there, itemOf, settings, Modifier.weight(1f).height(side))
                }
                Spacer(Modifier.height(14.dp))
                PlayerCard(item, settings, layout, play, toRest, Modifier.fillMaxWidth())
            } else Column(Modifier.width(400.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                val side = when (coverSize) {
                    BlockSize.Small -> 150.dp
                    BlockSize.Normal -> 188.dp
                    BlockSize.Large -> 232.dp
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(side)) {
                        Cover(side)
                        if (layout.shows(TvNowPlaying.Favorite)) FavoriteButton(item, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp))
                    }
                    Where(layout, there, peers, onHome, onDevices, onSettings, onLibrary)
                }
                Spacer(Modifier.height(14.dp))
                PlayerCard(item, settings, layout, play, toRest, Modifier.fillMaxWidth())
            }
            if (words && !right) {
                Spacer(Modifier.width(16.dp))
                Words()
            }
        }
        // In the corners, out of the way of both the player and the words.
        for (corner in listOf(LeftSide, RightSide)) {
            val clock = layout.shows(TvNowPlaying.Clock) && layout.side(TvNowPlaying.Clock, RightSide) == corner
            val listening = layout.shows(TvNowPlaying.Stats) && layout.side(TvNowPlaying.Stats, LeftSide) == corner
            if (clock || listening) Row(
                Modifier.align(if (corner == LeftSide) Alignment.TopStart else Alignment.TopEnd).padding(horizontal = 40.dp, vertical = if (large) 6.dp else 18.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (listening) Listening()
                if (clock) Clock(Modifier)
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).size(1.dp).focusRequester(rest)
                // Only there on purpose: the arrows don't find it by themselves.
                .focusProperties { canFocus = resting }
                .onFocusChanged { if (!it.isFocused) resting = false }
                .onKeyEvent { e ->
                    when (e.key) {
                        Key.DirectionUp -> if (e.type == KeyEventType.KeyDown) runCatching { play.requestFocus() }
                        // On letting go, or the same press would pause.
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (e.type == KeyEventType.KeyUp) runCatching { play.requestFocus() }
                        Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight -> {}
                        else -> return@onKeyEvent false
                    }
                    true
                }
                .focusable(),
        )
    }
}

/** How long you've listened today and this week, for a corner of Now Playing. */
@Composable
private fun Listening() {
    val context = LocalContext.current
    val version = ListeningStats.version
    val said by produceState("", version) {
        value = runCatching {
            val s = ListeningStats.summary(context, firstDay())
            "Today ${listeningTime(s.todayMs)} · This week ${listeningTime(s.weekMs)}"
        }.getOrDefault(value)
    }
    Text(said, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
}

/** Whether [item] is a favorite, and a press to make it one or not. */
@Composable
private fun FavoriteButton(item: MediaItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val m = item.mediaMetadata
    val song = SongKey(m.title?.toString().orEmpty(), PlayerController.artistTag(item), m.albumTitle?.toString().orEmpty(), m.durationMs ?: PlayerController.duration)
    val favorite = song in Favorites
    Box(modifier) {
        CoverButton(if (favorite) R.drawable.ms_favorite_fill else R.drawable.ms_favorite, if (favorite) "Unfavorite" else "Favorite", on = favorite) {
            Favorites.set(context, song, !favorite)
        }
    }
}

/** What time it is, the way this TV writes it. */
@Composable
private fun Clock(modifier: Modifier) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    Text(
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(now)), modifier,
        style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f),
    )
}

/** The same card the phone's player has: the song, how far it is, and the buttons. */
@Composable
private fun PlayerCard(item: MediaItem, settings: AppSettings, layout: ScreenLayout, play: FocusRequester, onDown: () -> Unit, modifier: Modifier) {
    val card = rounded(38.dp)
    val tone = MaterialTheme.colorScheme.surfaceContainer
    Column(
        modifier
            .then(if (settings.tvFrost) Modifier.background(tone.copy(alpha = FrostTint), card).frostFinish(card) else Modifier.background(tone, card))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val way = PlayerController.direction
        val shuffle = layout.shows(TvNowPlaying.Shuffle)
        val repeat = layout.shows(TvNowPlaying.Repeat)
        // Shuffle and loop in the top corners, as on the phone.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            if (shuffle) ShuffleMode() else if (repeat) Spacer(Modifier.width(ModeSize))
            Column(Modifier.weight(1f).padding(horizontal = if (shuffle || repeat) 10.dp else 0.dp)) {
                SlideSqueeze(item, { it.mediaId }, way, Modifier.fillMaxWidth()) {
                    MarqueeText(it.title, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
                }
                SlideSqueeze(item.artist, { it }, way, Modifier.fillMaxWidth()) {
                    MarqueeText(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth())
                }
            }
            if (repeat) RepeatMode() else if (shuffle) Spacer(Modifier.width(ModeSize))
        }
        Spacer(Modifier.height(6.dp))
        Progress(play)
        Spacer(Modifier.height(8.dp))
        Controls(play, onDown)
    }
}

private val ModeSize = 40.dp

@Composable
private fun ShuffleMode() {
    // Another device's, while it's that one being shown; older versions can't be told to change it.
    val there = PlayerController.elsewhere
    val followed = there as? Followed
    val on = followed?.shuffle ?: PlayerController.shuffle
    ModeButton(R.drawable.ms_shuffle, "Shuffle", on, there == null || followed?.modes == true) {
        if (followed != null) followed.shuffle(!on) else PlayerController.toggleShuffle()
    }
}

@Composable
private fun RepeatMode() {
    val there = PlayerController.elsewhere
    val followed = there as? Followed
    val mode = followed?.repeat ?: PlayerController.repeat
    ModeButton(if (mode == Player.REPEAT_MODE_ONE) R.drawable.ms_repeat_one else R.drawable.ms_repeat, "Loop", mode != Player.REPEAT_MODE_OFF, there == null || followed?.modes == true) {
        if (followed == null) PlayerController.cycleRepeat()
        // Off, all, one, off, as here.
        else followed.repeat(
            when (mode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            },
        )
    }
}

/** Shuffle or loop: round when off, filled and squarer when on. One that can't be changed is only shown. */
@Composable
private fun ModeButton(@DrawableRes icon: Int, label: String, on: Boolean, can: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 10.dp.rounded() else if (on) 14.dp.rounded() else ModeSize / 2, grows(), label = "corner")
    val fill by animateColorAsState(if (on) c.primary else c.surfaceContainerHighest, label = "fill")
    val ink by animateColorAsState(if (on) c.onPrimary else c.onSurface, label = "ink")
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(corner.coerceAtLeast(0.dp))
    Box(
        Modifier.size(ModeSize).focusPop(focused).graphicsLayer { alpha = if (can) 1f else 0.5f }.background(fill, shape).picked(focused, shape).clip(shape)
            .then(if (can) Modifier.clickable(source, null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), "$label ${if (on) "on" else "off"}", Modifier.size(20.dp), tint = ink) }
}

/** The next song's lyrics, cover and colours come over the network, so they're fetched while this one plays. */
@Composable
private fun GetNextReady(item: MediaItem, there: Peer?, prefs: LyricsPrefs, itemOf: (Peer, QueuedSong) -> MediaItem?) {
    val context = LocalContext.current
    LaunchedEffect(item.mediaId, there?.id) {
        // This one's own come first.
        delay(3_000)
        val next = if (there != null) {
            val now = runCatching { Sync.node.playing(there, queue = true) }.getOrNull() ?: return@LaunchedEffect
            now.queue.getOrNull(now.at + 1)?.let { itemOf(there, it) }
        } else {
            val queue = PlayerController.queue
            queue.getOrNull(queue.indexOfFirst { it.index == PlayerController.currentIndex } + 1)?.item
        } ?: return@LaunchedEffect
        next.cover?.let { prepareCoverColors(context, it) }
        LyricsRepository.load(context, next, prefs.online, prefs.folder)
    }
}

private fun time(ms: Long) = (ms / 1000).let { "%d:%02d".format(it / 60, it % 60) }

/** How far it is. Left and right, when it's picked, go ten seconds back or on. */
@Composable
private fun Progress(below: FocusRequester) {
    val position by PlayerController.rememberPosition()
    val duration = PlayerController.duration.coerceAtLeast(1L)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val grow by animateFloatAsState(if (focused) 1.03f else 1f, label = "progress", animationSpec = grows())
    Column(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = grow; scaleY = grow }.clip(rounded(16.dp)).background(Color.White.copy(alpha = if (focused) 0.14f else 0f))
            .onKeyEvent { e ->
                val by = when (e.key) {
                    Key.DirectionLeft -> -10_000L
                    Key.DirectionRight -> 10_000L
                    else -> return@onKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) PlayerController.seekTo((position + by).coerceIn(0L, duration))
                true
            }
            // Back to play and pause, not to whichever button is in the middle.
            .focusProperties { down = below }
            .focusable(interactionSource = source)
            .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
    ) {
        WavySeekBar(
            (position.toFloat() / duration).coerceIn(0f, 1f), PlayerController.isPlaying, onDrag = {}, onSeek = {},
            modifier = Modifier.focusProperties { canFocus = false }, track = MaterialTheme.colorScheme.secondaryContainer,
        )
        Row(Modifier.fillMaxWidth()) {
            val style = MaterialTheme.typography.labelMedium
            Text(time(position), Modifier.weight(1f), style = style, color = Color.White.copy(alpha = 0.75f))
            Text(time(PlayerController.duration), style = style, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

/** Where the music is, and the one way it can go from there. */
private class Moving(
    /** What's wrong, if something is. */
    val wrong: String?,
    /** Its icon and what it's called, and doing it: nothing if there's nowhere to take it. */
    val move: Triple<Int, String, () -> Unit>?,
)

@Composable
private fun rememberMoving(there: Peer?, peers: List<Peer>): Moving {
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(problem) {
        delay(5_000)
        problem = null
    }
    // Only the device this TV's song comes from (its songs are "device/number"): a laptop that's asleep
    // is no concern of a song that isn't on it.
    val source = PlayerController.current?.mediaId?.substringBefore('/', "")
    val saved = PlayerController.current?.let(RemoteSongs::isSaved) == true
    val lost = if (there == null && !PlayerController.isPlaying && !saved) source?.let { Sync.around[it]?.problem } else null
    // One button, whichever way the music can go: the remote's still on it after it's moved.
    val other = there ?: peers.firstOrNull { Sync.around[it.id]?.here == true && it.kind != "tv" }
    return Moving(
        problem ?: lost,
        other?.let {
            val name = if (there != null) "Play here" else if (other.kind == "pc") "Play on PC" else "Play on phone"
            Triple(if (there != null) R.drawable.ms_tv else kindIcon(other.kind), name) {
                scope.launch { problem = if (there != null) Sync.carryOnHere(there) else Sync.carryOnThere(other) }
                Unit
            }
        },
    )
}

/** A button beside the cover or on it: its icon, what it's called and what it does. */
private class Side(val kind: String, @param:DrawableRes val icon: Int, val name: String, val go: () -> Unit)

/** The buttons that are shown, in the order they're in. */
private fun sideButtons(layout: ScreenLayout, moving: Moving, onHome: () -> Unit, onDevices: () -> Unit, onSettings: () -> Unit, onLibrary: () -> Unit): List<Side> =
    layout.ordered(TvNowPlaying.Buttons).mapNotNull { kind ->
        when (kind) {
            TvNowPlaying.Move -> moving.move?.let { (icon, name, go) -> Side(kind, icon, name, go) }
            TvNowPlaying.Library -> Side(kind, R.drawable.ms_library_music, "Library", onLibrary)
            TvNowPlaying.Devices -> Side(kind, R.drawable.ms_devices, "Devices", onDevices)
            TvNowPlaying.Home -> Side(kind, R.drawable.ms_home, "Home", onHome)
            TvNowPlaying.Settings -> Side(kind, R.drawable.ms_settings, "Settings", onSettings)
            else -> null
        }
    }

/** Where it's playing, with a way to move it: beside the cover. */
@Composable
private fun Where(layout: ScreenLayout, there: Peer?, peers: List<Peer>, onHome: () -> Unit, onDevices: () -> Unit, onSettings: () -> Unit, onLibrary: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val moving = rememberMoving(there, peers)
    Column(Modifier.fillMaxWidth()) {
        val wrong = moving.wrong
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(36.dp).background(c.primaryContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
                Icon(painterResource(if (there != null) kindIcon(there.kind) else R.drawable.ms_tv), null, Modifier.size(18.dp), tint = c.onPrimaryContainer)
            }
            Column {
                Text(if (wrong != null) "Something's wrong" else "Playing on", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                Text(wrong ?: there?.name ?: "This TV", style = if (wrong != null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmallEmphasized, maxLines = if (wrong != null) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (b in sideButtons(layout, moving, onHome, onDevices, onSettings, onLibrary)) key(b.kind) {
                TvButton(b.icon, b.name, Modifier.fillMaxWidth(), height = 32.dp, onClick = b.go)
            }
        }
    }
}

/** The same, on the cover: round buttons down one side of it, and where it's playing in a corner. */
@Composable
private fun BoxScope.OnCover(
    item: MediaItem, side: Dp, layout: ScreenLayout, there: Peer?, peers: List<Peer>,
    onHome: () -> Unit, onDevices: () -> Unit, onSettings: () -> Unit, onLibrary: () -> Unit,
) {
    val moving = rememberMoving(there, peers)
    val favorite = layout.shows(TvNowPlaying.Favorite)
    val buttons = sideButtons(layout, moving, onHome, onDevices, onSettings, onLibrary)
    // Smaller if that's what it takes to fit them on the cover, above the favorite button.
    val count = buttons.size.coerceAtLeast(1)
    val each = minOf(34.dp, (side - 10.dp - (if (favorite) 44.dp else 10.dp) - 3.dp * (count - 1)) / count)
    Column(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (b in buttons) key(b.kind) { CoverButton(b.icon, b.name, height = each, onClick = b.go) }
    }
    Row(
        Modifier.align(Alignment.BottomStart).padding(10.dp).widthIn(max = side - 20.dp - if (favorite) 40.dp else 0.dp).background(OnArt, rounded(18.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (there != null) kindIcon(there.kind) else R.drawable.ms_tv), "Playing on", Modifier.padding(end = 8.dp).size(16.dp))
        Text(moving.wrong ?: there?.name ?: "This TV", style = MaterialTheme.typography.labelLarge, maxLines = if (moving.wrong != null) 3 else 1, overflow = TextOverflow.Ellipsis)
    }
    if (favorite) FavoriteButton(item, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 8.dp))
}

/** Dark enough to read on, whatever the cover's like. */
private val OnArt = Color.Black.copy(alpha = 0.62f)

/** A small round button that opens out to say what it does while the remote's on it. */
@Composable
private fun CoverButton(@DrawableRes icon: Int, label: String, height: Dp = 34.dp, on: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fill by animateColorAsState(if (focused) c.primary else if (on) c.primaryContainer else OnArt, label = "fill")
    val ink by animateColorAsState(if (focused) c.onPrimary else if (on) c.onPrimaryContainer else Color.White, label = "ink")
    val shape = CircleShape
    Row(
        Modifier.focusPop(focused).pressSquish(source).height(height).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = onClick).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val motion = MaterialTheme.motionScheme
        // Before the icon, so it opens away from the edge and the icon stays where it is.
        AnimatedVisibility(
            focused,
            enter = expandHorizontally(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
            exit = shrinkHorizontally(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) { Text(label, Modifier.padding(start = 5.dp, end = 8.dp), color = ink, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1) }
        Icon(painterResource(icon), label, Modifier.size(18.dp), tint = ink)
    }
}

/** Previous, play and next as on the phone, sharing one row: the one the remote's on grows and pushes the others aside. */
@Composable
private fun Controls(play: FocusRequester, onDown: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val playing = PlayerController.isPlaying
    LaunchedEffect(LyricsMode.full) {
        if (LyricsMode.full) return@LaunchedEffect
        runCatching { play.requestFocus() }
        // Coming back from the full screen lyrics, those take the focus with them as they go.
        delay(450)
        runCatching { play.requestFocus() }
    }
    Row(
        Modifier.fillMaxWidth().onKeyEvent { e ->
            if (e.key != Key.DirectionDown) return@onKeyEvent false
            if (e.type == KeyEventType.KeyDown) onDown()
            true
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BigButton(1f, 26.dp.rounded(), c.secondaryContainer, c.onSecondaryContainer, PlayerController::previous) {
            Icon(painterResource(R.drawable.ms_skip_previous_fill), "Previous song", Modifier.size(28.dp))
        }
        // Round while paused; squarer while it plays.
        BigButton(1.28f, if (playing) 24.dp.rounded() else 32.dp, c.primary, c.onPrimary, PlayerController::toggle, Modifier.focusRequester(play)) { PlayPauseIcon(playing, 36.dp) }
        BigButton(1f, 26.dp.rounded(), c.secondaryContainer, c.onSecondaryContainer, PlayerController::next) {
            Icon(painterResource(R.drawable.ms_skip_next_fill), "Next song", Modifier.size(28.dp))
        }
    }
}

@Composable
private fun RowScope.BigButton(share: Float, corner: Dp, color: Color, ink: Color, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val spring = bouncy<Float>(0.58f, 480f)
    val far = travelAt(LocalMotion.current)
    val wide by animateFloatAsState(share * if (pressed) 1f + 0.7f * far else if (focused) 1f + 0.35f * far else 1f, spring, label = "share")
    val round by animateFloatAsState(if (pressed) 12f * Corners.round else if (focused) 18f * Corners.round else corner.value, spring, label = "corner")
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(round.coerceAtLeast(0f).dp)
    Box(
        modifier.weight(wide.coerceAtLeast(0.1f)).height(64.dp).background(color, shape).picked(focused, shape).clip(shape).clickable(source, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides ink, content = icon) }
}

/** The ring around whatever the remote's on. */
@Composable
internal fun Modifier.picked(focused: Boolean, shape: Shape): Modifier {
    val ring by animateColorAsState(if (focused) MaterialTheme.colorScheme.onSurface else Color.Transparent, label = "ring")
    return border(3.dp, ring, shape)
}

/** A button for a remote: easy to see from the sofa which one it's on. */
@Composable
internal fun TvButton(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, first: Boolean = false, height: Dp = 52.dp, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val focus = remember { FocusRequester() }
    // Round until it's picked, squarer then, tighter still when it's pressed: like every button in the app.
    val round by animateFloatAsState(if (pressed) 0.18f * Corners.round else if (focused) 0.32f * Corners.round else 0.5f, grows(), label = "round")
    val fill by animateColorAsState(if (focused) c.primary else c.secondaryContainer, label = "fill")
    val ink by animateColorAsState(if (focused) c.onPrimary else c.onSecondaryContainer, label = "ink")
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(height * round.coerceIn(0f, 0.5f))
    if (first) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier.focusPop(focused, 0.96f).pressSquish(source).focusRequester(focus).height(height).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = onClick).padding(horizontal = height * 0.36f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(height * 0.44f), tint = ink)
        Text(label, Modifier.padding(start = 10.dp), color = ink, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Message(title: String, text: String, button: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(56.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(104.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Flower.toShape()), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(title, Modifier.padding(top = 18.dp), style = MaterialTheme.typography.headlineLargeEmphasized)
        Text(text, Modifier.padding(top = 8.dp, bottom = 28.dp), style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.75f))
        button()
    }
}

private val CodeWidth = 380.dp
private val CardGap = 12.dp

/** The cards with the steps and the code. */
private object StepsAndCode : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = with(density) {
        val round = CornerRadius(38.dp.rounded().toPx())
        val right = size.width - CodeWidth.toPx()
        Outline.Generic(Path().apply {
            addRoundRect(RoundRect(Rect(0f, 0f, right - CardGap.toPx(), size.height), round))
            addRoundRect(RoundRect(Rect(right, 0f, size.width, size.height), round))
        })
    }
}

@Composable
private fun Step(number: Int, what: @Composable RowScope.() -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.padding(end = 14.dp).size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
        Text("$number", style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
    what()
}

@Composable
private fun StepText(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The code to type in on the phone or the PC, a new one whenever it's used up. */
@Composable
private fun PairPage(peers: List<Peer>, shapes: Backdrop?, onBack: () -> Unit) {
    val code by Sync.node.code.collectAsState()
    val name by Sync.node.name.collectAsState()
    val running = Sync.running
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        try {
            while (true) {
                Sync.node.openPairing()
                // They only last a few minutes.
                delay(4 * 60_000L)
            }
        } finally {
            Sync.node.closePairing()
        }
    }
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), contentAlignment = Alignment.Center) {
        // Both cards frosted as one, as on the statistics page.
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).frosted(shapes, StepsAndCode, c.surfaceContainer, plain = if (shapes != null) 0.92f else 1f),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            Column(Modifier.weight(1f).padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(if (peers.isEmpty()) "Pair your phone or PC" else "Pair another device", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.headlineLargeEmphasized, fontWeight = FontWeight.SemiBold)
                Step(1) { StepText("Open PastaPlayer on the same Wi-Fi") }
                Step(2) {
                    StepText("Settings")
                    Icon(painterResource(R.drawable.ms_arrow_right), "then", Modifier.padding(horizontal = 7.dp).size(18.dp), tint = c.primary)
                    StepText("Sync")
                }
                Step(3) { StepText("Pick “$name” and type the code") }
            }
            Column(Modifier.width(CodeWidth).fillMaxHeight().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(code?.let(::spaced) ?: Sync.trouble ?: "One moment", style = MaterialTheme.typography.displayLargeEmphasized, fontWeight = FontWeight.Bold, color = c.primary, maxLines = 1)
                val at = remember(running) { ownAddress(Sync.node.port) }
                if (at != null) Text("IP: $at", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, color = Soft)
            }
        }
        if (peers.isNotEmpty()) FlowRow(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TvButton(R.drawable.ms_arrow_back, "Back", first = true, onClick = onBack)
            for (p in peers.take(4)) {
                var sure by remember(p.id) { mutableStateOf(false) }
                TvButton(kindIcon(p.kind), if (sure) "Press again to unpair" else p.name) {
                    if (sure) scope.launch { Sync.node.unpair(p) } else sure = true
                }
            }
        }
    }
    // Used up by a wrong code typed too often: another one.
    LaunchedEffect(code, running) {
        if (running && code == null) {
            delay(1_500)
            Sync.node.openPairing()
        }
    }
}

/** A page of the TV, fading in as it arrives. */
@Composable
private fun Page(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().appears(rise = 0.dp)) { content() }
