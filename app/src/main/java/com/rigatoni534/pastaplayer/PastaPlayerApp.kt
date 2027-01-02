package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.ui.LyricsMotion
import com.rigatoni534.pastaplayer.ui.notesTouches
import com.rigatoni534.pastaplayer.ui.CoverFlightOverlay
import com.rigatoni534.pastaplayer.ui.springAt
import com.rigatoni534.pastaplayer.ui.isCalm
import com.rigatoni534.pastaplayer.ui.LocalMotion
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.core.animateDpAsState
import com.rigatoni534.pastaplayer.player.UpNextPanel
import com.rigatoni534.pastaplayer.ui.roomForPanel
import com.rigatoni534.pastaplayer.ui.PanelWidth
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRail
import com.kyant.backdrop.Backdrop
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import com.rigatoni534.pastaplayer.ui.RailWidth
import com.rigatoni534.pastaplayer.ui.widePageSides
import com.rigatoni534.pastaplayer.ui.isWideWindow
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.ui.LocalWide
import androidx.annotation.DrawableRes
import com.rigatoni534.pastaplayer.stats.StatsScreen
import com.rigatoni534.pastaplayer.settings.shownTabs
import com.rigatoni534.pastaplayer.settings.openTab
import com.rigatoni534.pastaplayer.settings.AppTab
import com.rigatoni534.pastaplayer.playlists.PlaylistsScreen
import com.rigatoni534.pastaplayer.playlists.FavoritesScreen
import com.rigatoni534.pastaplayer.library.tabStep
import com.rigatoni534.pastaplayer.library.tabLabels
import com.rigatoni534.pastaplayer.library.repairTab
import com.rigatoni534.pastaplayer.library.barTabs
import com.rigatoni534.pastaplayer.library.TabLabels
import com.rigatoni534.pastaplayer.library.SwipeNoticeHost
import com.rigatoni534.pastaplayer.library.ProvideLibrary
import com.rigatoni534.pastaplayer.library.LibrarySearch
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.rigatoni534.pastaplayer.extras.SnowfallOverlay
import com.rigatoni534.pastaplayer.extras.snowAmount
import com.rigatoni534.pastaplayer.extras.snowCarve
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.home.HomeScreen
import com.rigatoni534.pastaplayer.library.LibraryRequests
import com.rigatoni534.pastaplayer.library.LibraryScreen
import com.rigatoni534.pastaplayer.lyrics.FullLyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.more.MoreRequests
import com.rigatoni534.pastaplayer.more.MoreScreen
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.MiniPlayer
import com.rigatoni534.pastaplayer.player.NowPlayingScreen
import com.rigatoni534.pastaplayer.player.PlayerPrefs
import com.rigatoni534.pastaplayer.player.PlayerSnowPrefs
import com.rigatoni534.pastaplayer.player.rememberCoverSeed
import com.rigatoni534.pastaplayer.player.rememberPlayerSheet
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.settings.SettingsScreen
import com.rigatoni534.pastaplayer.ui.GlassTabBar
import com.rigatoni534.pastaplayer.ui.LiquidGlassRoot
import com.rigatoni534.pastaplayer.ui.LocalBottomBarSpace
import com.rigatoni534.pastaplayer.ui.FrostPrefs
import com.rigatoni534.pastaplayer.ui.LocalFrost
import com.rigatoni534.pastaplayer.ui.LocalLiveBackground
import com.rigatoni534.pastaplayer.ui.frosted
import com.rigatoni534.pastaplayer.ui.rememberFrost
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import com.rigatoni534.pastaplayer.ui.LocalSongBackdrop
import com.rigatoni534.pastaplayer.ui.PlainInGlass
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SeeThroughSurfaces
import com.rigatoni534.pastaplayer.ui.SmartBurstOverlay
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.TitleBar
import com.rigatoni534.pastaplayer.ui.WindowButtons
import com.rigatoni534.pastaplayer.ui.movesWindow
import com.rigatoni534.pastaplayer.ui.pageFloor
import com.rigatoni534.pastaplayer.ui.rememberSongBackdrop
import com.rigatoni534.pastaplayer.ui.screenSlide
import com.rigatoni534.pastaplayer.ui.smartRoot
import com.rigatoni534.pastaplayer.ui.smartTap
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import com.rigatoni534.pastaplayer.feedback.FeedbackPopup
import com.rigatoni534.pastaplayer.update.UpdateNotice
import com.rigatoni534.pastaplayer.update.UpdatePopup
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private typealias Tab = AppTab

@get:DrawableRes
private val AppTab.icon: Int
    get() = when (this) {
        AppTab.Home -> R.drawable.ms_home
        AppTab.Library -> R.drawable.ms_library_music
        AppTab.Favorites -> R.drawable.ms_favorite
        AppTab.Playlists -> R.drawable.ms_queue_music_outline
        AppTab.Stats -> R.drawable.ms_bar_chart_outline
        AppTab.Settings -> R.drawable.ms_settings
        AppTab.More -> R.drawable.ms_more_horiz
    }

@get:DrawableRes
private val AppTab.iconFilled: Int
    get() = when (this) {
        AppTab.Home -> R.drawable.ms_home_fill
        AppTab.Library -> R.drawable.ms_library_music_fill
        AppTab.Favorites -> R.drawable.ms_favorite_fill
        AppTab.Playlists -> R.drawable.ms_queue_music
        AppTab.Stats -> R.drawable.ms_bar_chart
        AppTab.Settings -> R.drawable.ms_settings_fill
        AppTab.More -> R.drawable.ms_more_horiz_fill
    }

/** Asks the tabs to open the full player (from the notification or the Now Bar). */
object PlayerRequests {
    var open by androidx.compose.runtime.mutableIntStateOf(0)
}

/** The whole app: themed (by the song that's on, if allowed), over the song's backdrop. */
@Composable
fun PastaPlayerApp(settings: AppSettings, change: SettingsChange) {
    // Which characters split "A; B" into two artists: applied before anything shows one.
    if (ArtistNames.separators != settings.artistSeparators) ArtistNames.separators = settings.artistSeparators
    LaunchedEffect(settings.artistSeparators) { MusicLibrary.reorganize() }
    val app = LocalContext.current
    LaunchedEffect(Unit) {
        Playlists.load(app)
        Favorites.load(app)
    }
    // The song that's on colours the app (if allowed) and paints its background.
    val cover = PlayerController.current?.mediaMetadata?.artworkUri
    val songSeed = rememberCoverSeed(if (settings.songColors) cover else null)
    PastaPlayerTheme(settings, songSeed) {
        val solid = MaterialTheme.colorScheme.surface
        val backdrop = rememberSongBackdrop(settings.songBackground, settings.songBackgroundStrength, cover)
        FrostPrefs.tint = settings.frostTint
        FrostPrefs.blur = settings.frostBlur
        FrostPrefs.grain = settings.frostGrain
        FrostPrefs.matte = settings.frostMatte
        FrostPrefs.grainStrength = settings.frostGrainStrength
        FrostPrefs.edge = settings.frostEdge
        FrostPrefs.edgeStrength = settings.frostEdgeStrength
        FrostPrefs.hqBlur = settings.hqBlur
        val frostOn = settings.frostedGlass && !settings.liquidGlass && !settings.faithfulExpressive
        val glassActive = settings.liquidGlass || frostOn
        val liveEverywhere = settings.liveBackgroundEverywhere && !settings.faithfulExpressive
        CompositionLocalProvider(
            LocalSongBackdrop provides backdrop,
            LocalSolidSurface provides solid,
            LocalFrost provides frostOn,
            LocalLiveBackground provides liveEverywhere,
        ) {
            LiquidGlassRoot(glassActive) {
                // Without glass, pages turn see-through over the song's backdrop.
                SeeThroughSurfaces(!glassActive && (backdrop.showing || liveEverywhere)) {
                    Surface(
                        Modifier.fillMaxSize().then(if (glassActive) Modifier else Modifier.pageFloor()),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        val wide = isWideWindow()
                        Box(Modifier.fillMaxSize()) {
                            if (!glassActive && liveEverywhere) {
                                com.rigatoni534.pastaplayer.home.BouncingShapes(
                                    Modifier.fillMaxSize(),
                                    fadeFrom = 0.18f,
                                    config = com.rigatoni534.pastaplayer.home.ExpressiveConfig.Home.copy(opacity = if (backdrop.showing) 0.6f else 1f),
                                    running = true,
                                )
                            }
                            CompositionLocalProvider(
                                LocalWide provides wide,
                                LocalPageSides provides if (wide) widePageSides() else LocalPageSides.current,
                            ) {
                                com.rigatoni534.pastaplayer.setup.SetupGate(settings, change) { ProvideLibrary(settings, change) { MainTabs(settings, change) } }
                                FeedbackPopup(settings, change, inUse = settings.setupDone)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabs(settings: AppSettings, change: SettingsChange) {
    var tab by rememberSaveable { mutableStateOf(settings.openTab) }
    val shown = settings.shownTabs
    // A hidden tab can still be asked for (Home opening an album with Library hidden): it's on the bar
    // while you're there. One that's hidden while you're on it gives way to the first tab.
    var visiting by rememberSaveable { mutableStateOf<AppTab?>(null) }
    LaunchedEffect(shown) { if (tab != visiting) tab = repairTab(tab, shown) }
    val bar = barTabs(tab, shown)
    val sheet = rememberPlayerSheet(MaterialTheme.motionScheme.defaultSpatialSpec())
    // Tapping the notification or the Now Bar opens the player.
    val openRequest = PlayerRequests.open
    // (From a cold start, the song takes a moment to arrive.)
    LaunchedEffect(openRequest) {
        if (openRequest > 0 && withTimeoutOrNull(3_000) { snapshotFlow { PlayerController.current }.first { it != null } } != null) sheet.open()
    }
    // Give the live background shapes a gentle shove when the song changes or playback starts.
    val songId = PlayerController.current?.mediaId
    var seenSong by remember { mutableStateOf(false) }
    LaunchedEffect(songId) {
        if (!seenSong) {
            seenSong = true
            return@LaunchedEffect
        }
        if (songId != null) {
            com.rigatoni534.pastaplayer.home.ShapesShove.push(dx = 260f, dy = -110f, spin = 75f)
        }
    }
    val playing = PlayerController.isPlaying
    var seenPlay by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if (!seenPlay) {
            seenPlay = true
            return@LaunchedEffect
        }
        if (playing) {
            com.rigatoni534.pastaplayer.home.ShapesShove.push(dx = 0f, dy = -180f, spin = 55f)
        }
    }
    val wide = LocalWide.current
    fun select(asked: Tab) {
        // Home's statistics card goes to their own tab, when there is one.
        val stats = asked == Tab.More && MoreRequests.stats && Tab.Stats in shown
        if (stats) MoreRequests.stats = false
        val t = if (stats) Tab.Stats else asked
        visiting = t.takeIf { it !in shown }
        if (t != tab) {
            val step = tabStep(tab, t, shown).toFloat().coerceIn(-3f, 3f)
            val amount = 540f * step
            // Wide windows have a vertical rail (shove up/down with a touch of horizontal drift);
            // phones have a bottom bar (shove left/right).
            if (wide) com.rigatoni534.pastaplayer.home.ShapesShove.push(dx = amount * 0.25f, dy = amount, spin = 115f * step)
            else com.rigatoni534.pastaplayer.home.ShapesShove.push(dx = amount, dy = amount * 0.18f, spin = 115f * step)
            SmartMotion.open()
        }
        tab = t
    }
    fun openAlbum(id: Long) {
        LibraryRequests.album = id
        sheet.close()
        select(Tab.Library)
    }
    fun openArtist(name: String) {
        LibraryRequests.artist(name)
        sheet.close()
        select(Tab.Library)
    }
    // Ctrl+F or / on a PC: the search bar is in the Library.
    LaunchedEffect(LibrarySearch.asked) {
        if (LibrarySearch.asked != null) {
            sheet.close()
            select(Tab.Library)
        }
    }
    // Every time the app opens (or comes back to the front), look for a newer release.
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_START) { UpdateNotice.onAppOpened(context, AppChannel.displayVersion) }
    // In glass mode the page is recorded for the floating tab bar to bend (unless the tab bar is
    // set to the usual navigation bar). With live background everywhere, bars sample the live
    // opaque background directly so there's never a transparent hole behind the sidebar/tab bar.
    val liveEverywhere = LocalLiveBackground.current
    val outerGlass = LocalLiquidGlass.current
    val glassPageLayer = outerGlass?.takeIf { settings.glassTabBar && !liveEverywhere }?.let { rememberLayerBackdrop() }
    val glassPage: Backdrop? = if (settings.glassTabBar && liveEverywhere && outerGlass != null) outerGlass else glassPageLayer
    // Without it, the bars are frosted over the page.
    val frost = rememberFrost()
    val pageLayer = glassPageLayer ?: frost
    val barsFloat = glassPage != null || frost != null
    val sides = LocalPageSides.current
    Box(Modifier.fillMaxSize().smartRoot().notesTouches().movesWindow()) {
        Scaffold(
            bottomBar = {
              Column {
                AnimatedVisibility(
                    visible = PlayerController.current != null,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                    exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
                ) {
                    // In a wide window it floats over the page, lined up with what's on it.
                    val place = if (wide) (if (glassPage != null) 18.dp else 10.dp).let { Modifier.padding(start = sides.start - it, end = sides.end - it, bottom = 10.dp) } else Modifier
                    MiniPlayer(glassPage, frost, sheet, onOpen = { sheet.open() }, modifier = place)
                }
                if (!wide) TabBar(glassPage, frost, bar, tab, ::select)
              }
            },
        ) { padding ->
            val motion = MaterialTheme.motionScheme
            val level = LocalMotion.current
            // Settings has two columns of its own already.
            val panel = wide && PlayerController.current != null && tab != Tab.Settings && roomForPanel()
            val panelRoom by animateDpAsState(if (panel) PanelWidth + 20.dp else 0.dp, motion.defaultSpatialSpec(), label = "panel")
            CompositionLocalProvider(LocalPageSides provides if (wide) sides.copy(end = (sides.end + panelRoom).coerceAtLeast(16.dp)) else sides) {
                // Predictive back: on any tab but the one the app opens on, swiping back shows that one underneath.
                PredictiveBackHost(
                    current = tab,
                    backTarget = settings.openTab,
                    enabled = tab != settings.openTab,
                    onBack = {
                        visiting = null
                        tab = settings.openTab
                    },
                    modifier = if (pageLayer != null) {
                        // The page runs under the bars, which show it through; lists leave room at the end.
                        Modifier.fillMaxSize().layerBackdrop(pageLayer).pageFloor()
                    } else if (barsFloat) {
                        // Live background everywhere: keep the page transparent so the animated shapes show through.
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())
                    },
                    label = "tab",
                    // Tabs stay as you left them.
                    forget = false,
                    // The tabs sit side by side: picking one slides over to it.
                    transitionSpec = {
                        with(SmartMotion) { smartTransform(true, motion) } ?: screenSlide(tabStep(initialState, targetState, shown) > 0, motion, level)
                    },
                ) { t ->
                    CompositionLocalProvider(
                        LocalBottomBarSpace provides if (barsFloat) padding.calculateBottomPadding() else 0.dp,
                        com.rigatoni534.pastaplayer.ui.LocalTabsCovered provides (sheet.covering && PlayerController.current != null),
                    ) {
                        // Liquid glass → Where: Home and the other pages can each be plain Material 3.
                        PlainInGlass(!(if (t == Tab.Home) settings.glassHome else settings.glassPages), floor = true) {
                            when (t) {
                                Tab.Home -> HomeScreen(settings, change, onOpenAlbum = { openAlbum(it.id) }, onOpenArtist = { openArtist(it.name) }, onOpenStats = {
                                    MoreRequests.stats = true
                                    select(Tab.More)
                                }, pastaboard = settings.coolNowPlaying)
                                Tab.Library -> LibraryScreen()
                                Tab.Favorites -> FavoritesScreen()
                                Tab.Playlists -> PlaylistsScreen()
                                Tab.Stats -> StatsScreen(settings, change)
                                Tab.More -> MoreScreen(settings, change)
                                Tab.Settings -> SettingsScreen(settings, change)
                            }
                        }
                    }
                }
            }
            if (wide) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                AnimatedVisibility(
                    panel,
                    Modifier.padding(top = maxOf(24.dp, TitleBar.height + 4.dp), end = sides.end, bottom = padding.calculateBottomPadding() + 6.dp),
                    enter = slideInHorizontally(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(),
                    exit = slideOutHorizontally(motion.defaultSpatialSpec()) { it / 2 } + fadeOut(motion.fastEffectsSpec()),
                ) { UpNextPanel(glassPage, frost, onOpen = { sheet.open() }, modifier = Modifier.width(PanelWidth).fillMaxHeight()) }
            }
        }
        if (wide) TabRail(glassPage, frost, bar, tab, ::select)
        val snowing = settings.snowfall && snowSeason()
        // Over the pages, but under the player, which has snow of its own (behind its controls).
        if (snowing) {
            SnowfallOverlay(
                pileUp = settings.snowPile,
                speed = settings.snowSpeed,
                rate = settings.snowRate,
                keep = settings.snowKeep,
                stick = settings.snowStick,
                covered = sheet.covering,
            )
        }
        val lyricsPrefs = LyricsPrefs(settings.lyricsOnline, settings.lyricsBlur, settings.lyricsGlow, settings.lyricsSize, settings.lyricsFolder, settings.lyricsOnCover, settings.lyricsListen, settings.lyricsEffects, settings.lyricsAlign, settings.lyricsSpacing, settings.lyricsFont, settings.lyricsWeight, settings.lyricsWordStyle, settings.lyricsSungColor, settings.lyricsUpcomingColor, settings.lyricsBackingColor)
        NowPlayingScreen(
            sheet = sheet,
            onOpenAlbum = ::openAlbum,
            coverColors = !settings.songColors,
            prefs = PlayerPrefs(
                lyrics = lyricsPrefs,
                snow = if (snowing) PlayerSnowPrefs(settings.snowSpeed, snowAmount(settings.snowRate).coerceAtMost(2.2f), settings.snowPile) else null,
                beat = settings.squiggleBeat,
                coverShape = settings.coverShape,
                wavy = settings.wavySeek,
                volume = settings.playerVolume,
                settings = settings,
                change = change,
            ),
            onLyricsFolder = { folder -> change { it.copy(lyricsFolder = folder) } },
        )
        LyricsMotion { FullLyrics(sheet.open, lyricsPrefs, onLyricsFolder = { folder -> change { it.copy(lyricsFolder = folder) } }) }
        // What a swipe just did, over the mini player.
        SwipeNoticeHost(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = if (wide) 108.dp else 168.dp))
        WindowButtons(Modifier.align(Alignment.TopCenter))
        SmartBurstOverlay()
        CoverFlightOverlay()
        UpdatePopup()
    }
}

/** The tabs along the bottom: a floating capsule of glass over the page, or the usual navigation bar. */
@Composable
private fun TabBar(glassPage: Backdrop?, frost: Backdrop?, tabs: List<Tab>, tab: Tab, select: (Tab) -> Unit) {
    // With many tabs on a narrow phone only the picked one has room for its name.
    val labels = tabLabels(tabs.size, with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }.value)
    fun named(t: Tab) = labels == TabLabels.All || labels == TabLabels.Selected && t == tab
    if (glassPage != null) {
        // Made again when the tabs change: the bar holds on to what it was first given.
        key(tabs) {
            GlassTabBar(glassPage, tabs.size, tabs.indexOf(tab).coerceAtLeast(0), onSelect = { select(tabs[it]) }) { i, selected ->
                // The pill says which one is picked: with many tabs it's too narrow for a name.
                GlassTab(tabs[i], selected, labels == TabLabels.All, select)
            }
        }
    } else {
        val color = ShortNavigationBarDefaults.containerColor
        ShortNavigationBar(
            if (frost != null) Modifier.frosted(frost, RectangleShape, color) else Modifier,
            containerColor = if (frost != null) Color.Transparent else color,
        ) {
            tabs.forEach { t ->
                val selected = t == tab
                ShortNavigationBarItem(
                    selected = selected,
                    onClick = { select(t) },
                    modifier = Modifier.smartTap(MaterialTheme.colorScheme.secondaryContainer),
                    icon = { TabIcon(t, selected, null, if (named(t)) null else t.label) },
                    label = if (named(t)) {
                        { TabName(t) }
                    } else null,
                )
            }
        }
    }
}

/** The same tabs down the side, in a wide window. */
@Composable
private fun TabRail(glassPage: Backdrop?, frost: Backdrop?, tabs: List<Tab>, tab: Tab, select: (Tab) -> Unit) {
    if (glassPage != null) {
        Box(Modifier.width(RailWidth + 16.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            key(tabs) {
                GlassTabBar(glassPage, tabs.size, tabs.indexOf(tab).coerceAtLeast(0), onSelect = { select(tabs[it]) }, vertical = true) { i, selected ->
                    GlassTab(tabs[i], selected, true, select)
                }
            }
        }
    } else {
        WideNavigationRail(
            Modifier.width(RailWidth).fillMaxHeight().then(if (frost != null) Modifier.frosted(frost, RectangleShape, ShortNavigationBarDefaults.containerColor) else Modifier),
            colors = WideNavigationRailDefaults.colors(containerColor = if (frost != null) Color.Transparent else ShortNavigationBarDefaults.containerColor),
            arrangement = Arrangement.Center,
        ) {
            tabs.forEach { t ->
                val selected = t == tab
                WideNavigationRailItem(
                    railExpanded = false,
                    selected = selected,
                    onClick = { select(t) },
                    modifier = Modifier.smartTap(MaterialTheme.colorScheme.secondaryContainer),
                    icon = { TabIcon(t, selected, null) },
                    label = { TabName(t) },
                )
            }
        }
    }
}

@Composable
private fun TabName(t: Tab) {
    Text(t.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
}

@Composable
private fun GlassTab(t: Tab, selected: Boolean, named: Boolean, select: (Tab) -> Unit) {
    val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .fillMaxSize()
            .smartTap(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(interactionSource = null, indication = null) { select(t) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TabIcon(t, selected, tint, if (named) null else t.label)
        if (named) Text(t.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/** A tab's icon: filled when picked, with a quick squash-and-bounce, and drawn into the snow. */
@Composable
private fun TabIcon(t: Tab, selected: Boolean, tint: androidx.compose.ui.graphics.Color?, /** Its name, when it isn't written under it. */ said: String? = null) {
    val pop = remember { Animatable(1f) }
    val motion = LocalMotion.current
    LaunchedEffect(selected) {
        if (selected && !isCalm(motion)) {
            pop.snapTo(0.78f)
            pop.animateTo(1f, springAt(motion, 0.4f, 500f))
        }
    }
    val painter = painterResource(if (selected) t.iconFilled else t.icon)
    val modifier = Modifier.size(24.dp).snowCarve(painter).graphicsLayer {
        scaleX = pop.value
        scaleY = pop.value
    }
    if (tint != null) Icon(painter, contentDescription = said, tint = tint, modifier = modifier)
    else Icon(painter, contentDescription = said, modifier = modifier)
}
