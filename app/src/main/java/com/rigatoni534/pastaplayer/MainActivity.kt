package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.rigatoni534.pastaplayer.integrations.CoolIntegrations
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.rigatoni534.pastaplayer.extras.SnowfallOverlay
import com.rigatoni534.pastaplayer.extras.snowCarve
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.home.HomeScreen
import com.rigatoni534.pastaplayer.library.LibraryRequests
import com.rigatoni534.pastaplayer.library.LibraryScreen
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.MiniPlayer
import com.rigatoni534.pastaplayer.player.NowPlayingScreen
import com.rigatoni534.pastaplayer.more.MoreScreen
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.settings.SettingsScreen
import com.rigatoni534.pastaplayer.ui.GlassTabBar
import com.rigatoni534.pastaplayer.ui.LiquidGlassRoot
import com.rigatoni534.pastaplayer.ui.PlainInGlass
import com.rigatoni534.pastaplayer.ui.LocalBottomBarSpace
import com.rigatoni534.pastaplayer.ui.LocalGlassBase
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SmartBurstOverlay
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.player.rememberCoverSeed
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import com.rigatoni534.pastaplayer.ui.LocalSongBackdrop
import com.rigatoni534.pastaplayer.ui.SeeThroughSurfaces
import com.rigatoni534.pastaplayer.ui.pageFloor
import com.rigatoni534.pastaplayer.ui.rememberSongBackdrop
import com.rigatoni534.pastaplayer.ui.smartRoot
import com.rigatoni534.pastaplayer.ui.smartTap
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import com.rigatoni534.pastaplayer.update.UpdateNotice
import com.rigatoni534.pastaplayer.update.UpdatePopup
import com.rigatoni534.pastaplayer.update.Updater
import kotlinx.coroutines.launch

private enum class Tab(val label: String, @param:DrawableRes val icon: Int, @param:DrawableRes val iconFilled: Int) {
    Home("Home", R.drawable.ms_home, R.drawable.ms_home_fill),
    Library("Library", R.drawable.ms_library_music, R.drawable.ms_library_music_fill),
    More("More", R.drawable.ms_more_horiz, R.drawable.ms_more_horiz_fill),
    Settings("Settings", R.drawable.ms_settings, R.drawable.ms_settings_fill),
}

/** Home / Library / More / Settings, in the app's Material 3 Expressive (or liquid glass) look. */
/** Asks the tabs to open the full player (from the notification or the Now Bar). */
object PlayerRequests {
    var open by androidx.compose.runtime.mutableIntStateOf(0)
}

class MainActivity : ComponentActivity() {
    companion object {
        /** The notification's (and Now Bar's) tap: open the full player. */
        const val ActionOpenPlayer = "com.rigatoni534.pastaplayer.OPEN_PLAYER"
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        val settingsFlow = SettingsRepository.flow(applicationContext)
        setContent {
            val settings: AppSettings? by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
            val scope = rememberCoroutineScope()
            val current = settings ?: return@setContent

            val change: SettingsChange = { transform ->
                scope.launch { SettingsRepository.update(applicationContext, transform) }
            }

            PastaPlayerApp(current, change)
        }
    }

    override fun onStart() {
        super.onStart()
        // Look for new music and reconnect to the player each time the app comes to the front.
        MusicLibrary.refresh(this)
        PlayerController.connect(this)
        // Cool Integrations: say hello to Pastaboard (which lists PastaPlayer there the first time),
        // and find out whether it's been allowed since we last looked.
        val app = applicationContext
        lifecycleScope.launch { if (SettingsRepository.current(app).coolNowPlaying) CoolIntegrations.hello(app) }
    }

    override fun onStop() {
        // Music keeps playing in the service; the app just stops listening to it.
        PlayerController.disconnect()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Package installer callbacks while an update installs. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ActionOpenPlayer) {
            PlayerRequests.open++
            return
        }
        if (intent?.action != Updater.ActionInstallStatus) return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let(::launchInstallerConfirmation)
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Toast.makeText(
                this,
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "The update didn't install",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    /**
     * Any app can start this activity, so only open the confirmation screen if it really belongs
     * to the system's package installer, and never pass on access to files or links.
     */
    private fun launchInstallerConfirmation(confirm: Intent) {
        val target = packageManager.resolveActivity(confirm, 0)?.activityInfo ?: return
        val system = target.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
        if (!system || target.packageName == packageName) return
        confirm.removeFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
        )
        confirm.setClassName(target.packageName, target.name)
        runCatching { startActivity(confirm) }
    }
}

/** The whole app: themed (by the song that's on, if allowed), over the song's backdrop. */
@Composable
fun PastaPlayerApp(settings: AppSettings, change: SettingsChange) {
    // The song that's on colours the app (if allowed) and paints its background.
    val cover = PlayerController.current?.mediaMetadata?.artworkUri
    val songSeed = rememberCoverSeed(if (settings.songColors) cover else null)
    PastaPlayerTheme(settings, songSeed) {
        val solid = MaterialTheme.colorScheme.surface
        val backdrop = rememberSongBackdrop(settings.songBackground, settings.songBackgroundStrength, cover)
        CompositionLocalProvider(LocalSongBackdrop provides backdrop, LocalSolidSurface provides solid) {
            LiquidGlassRoot(settings.liquidGlass) {
                // Without glass, pages turn see-through over the song's backdrop.
                SeeThroughSurfaces(!settings.liquidGlass && backdrop.showing) {
                    Surface(
                        Modifier.fillMaxSize().then(if (settings.liquidGlass) Modifier else Modifier.pageFloor()),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        MainTabs(settings, change)
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabs(settings: AppSettings, change: SettingsChange) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var nowPlaying by rememberSaveable { mutableStateOf(false) }
    // Tapping the notification or the Now Bar opens the player.
    val openRequest = PlayerRequests.open
    LaunchedEffect(openRequest) { if (openRequest > 0 && PlayerController.current != null) nowPlaying = true }
    fun select(t: Tab) {
        if (t != tab) SmartMotion.open()
        tab = t
    }
    fun openAlbum(id: Long) {
        LibraryRequests.album = id
        nowPlaying = false
        select(Tab.Library)
    }
    fun openArtist(name: String) {
        LibraryRequests.artist(name)
        nowPlaying = false
        select(Tab.Library)
    }
    // Every time the app opens (or comes back to the front), look for a newer release.
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_START) { UpdateNotice.onAppOpened(context, AppChannel.displayVersion) }
    // In glass mode the page is recorded for the floating tab bar to bend (unless the tab bar is
    // set to the usual navigation bar).
    val glassPage = LocalLiquidGlass.current?.takeIf { settings.glassTabBar }?.let { rememberLayerBackdrop() }
    Box(Modifier.fillMaxSize().smartRoot()) {
        Scaffold(
            bottomBar = {
              Column {
                AnimatedVisibility(
                    visible = PlayerController.current != null,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                    exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
                ) {
                    MiniPlayer(glassPage, onOpen = {
                        SmartMotion.open()
                        nowPlaying = true
                    })
                }
                if (glassPage != null) {
                    // Liquid glass: a floating capsule over the page.
                    GlassTabBar(glassPage, Tab.entries.size, tab.ordinal, onSelect = { select(Tab.entries[it]) }) { i, selected ->
                        val t = Tab.entries[i]
                        val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        Column(
                            Modifier
                                .fillMaxSize()
                                .smartTap(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable(interactionSource = null, indication = null) { select(t) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            TabIcon(t, selected, tint)
                            Text(t.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                        }
                    }
                } else {
                    ShortNavigationBar {
                        Tab.entries.forEach { t ->
                            val selected = t == tab
                            ShortNavigationBarItem(
                                selected = selected,
                                onClick = { select(t) },
                                modifier = Modifier.smartTap(MaterialTheme.colorScheme.secondaryContainer),
                                icon = { TabIcon(t, selected, null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                }
              }
            },
        ) { padding ->
            val motion = MaterialTheme.motionScheme
            // Predictive back: on any tab but Home, swiping back shows Home underneath.
            PredictiveBackHost(
                current = tab,
                backTarget = Tab.Home,
                enabled = tab != Tab.Home,
                onBack = { tab = Tab.Home },
                modifier = if (glassPage != null) {
                    // The page runs under the glass bar (which bends it); lists leave room at the end.
                    Modifier.fillMaxSize().layerBackdrop(glassPage).pageFloor()
                } else {
                    Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())
                },
                label = "tab",
                // Fade through: the new tab rises in slightly smaller and grows to size, nudged
                // toward the side it came from.
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    with(SmartMotion) { smartTransform(true, motion) } ?: (fadeIn(motion.defaultEffectsSpec()) +
                        scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f) +
                        slideInHorizontally(motion.defaultSpatialSpec()) { w -> if (forward) w / 14 else -w / 14 })
                        .togetherWith(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.97f))
                },
            ) { t ->
                CompositionLocalProvider(
                    LocalBottomBarSpace provides if (glassPage != null) padding.calculateBottomPadding() else 0.dp,
                    com.rigatoni534.pastaplayer.ui.LocalTabsCovered provides (nowPlaying && PlayerController.current != null),
                ) {
                    // Liquid glass → Where: Home and the other pages can each be plain Material 3.
                    PlainInGlass(!(if (t == Tab.Home) settings.glassHome else settings.glassPages), floor = true) {
                        when (t) {
                            Tab.Home -> HomeScreen(onOpenAlbum = { openAlbum(it.id) }, onOpenArtist = { openArtist(it.name) }, pastaboard = settings.coolNowPlaying)
                            Tab.Library -> LibraryScreen()
                            Tab.More -> MoreScreen()
                            Tab.Settings -> SettingsScreen(settings, change)
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = nowPlaying && PlayerController.current != null,
            enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it / 2 } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            NowPlayingScreen(
                onClose = { nowPlaying = false },
                onOpenAlbum = ::openAlbum,
                coverColors = !settings.songColors,
                lyrics = LyricsPrefs(settings.lyricsOnline, settings.lyricsBlur, settings.lyricsGlow, settings.lyricsSize, settings.lyricsFolder),
                onLyricsFolder = { folder -> change { it.copy(lyricsFolder = folder) } },
            )
        }
        if (settings.snowfall && snowSeason()) {
            SnowfallOverlay(
                pileUp = settings.snowPile,
                speed = settings.snowSpeed,
                rate = settings.snowRate,
                keep = settings.snowKeep,
                stick = settings.snowStick,
            )
        }
        SmartBurstOverlay()
        UpdatePopup()
    }
}

/** A tab's icon: filled when picked, with a quick squash-and-bounce, and drawn into the snow. */
@Composable
private fun TabIcon(t: Tab, selected: Boolean, tint: androidx.compose.ui.graphics.Color?) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            pop.snapTo(0.78f)
            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f))
        }
    }
    val painter = painterResource(if (selected) t.iconFilled else t.icon)
    val modifier = Modifier.size(24.dp).snowCarve(painter).graphicsLayer {
        scaleX = pop.value
        scaleY = pop.value
    }
    if (tint != null) Icon(painter, contentDescription = null, tint = tint, modifier = modifier)
    else Icon(painter, contentDescription = null, modifier = modifier)
}
