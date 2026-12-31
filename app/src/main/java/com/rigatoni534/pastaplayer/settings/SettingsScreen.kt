@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.settings

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.rigatoni534.pastaplayer.integrations.hasDiscordPage
import com.rigatoni534.pastaplayer.integrations.discordPage
import com.rigatoni534.pastaplayer.ui.glass.NoIcon
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxSize
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.PageSides
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.musicPlaces
import com.rigatoni534.pastaplayer.Device
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.extras.PastaSongs
import com.rigatoni534.pastaplayer.extras.SnowBus
import com.rigatoni534.pastaplayer.extras.SuperstormFrom
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.integrations.CoolIntegrations
import com.rigatoni534.pastaplayer.integrations.PastaboardDetails
import com.rigatoni534.pastaplayer.integrations.PastaboardStatus
import com.rigatoni534.pastaplayer.integrations.Together
import com.rigatoni534.pastaplayer.integrations.TogetherPerks
import com.rigatoni534.pastaplayer.integrations.WidgetPreview
import com.rigatoni534.pastaplayer.lyrics.CarbonaraEar
import com.rigatoni534.pastaplayer.lyrics.LyricsFolder
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.ArtistSeparator
import com.rigatoni534.pastaplayer.playback.PlaybackService
import com.rigatoni534.pastaplayer.settings.SongBackground
import com.rigatoni534.pastaplayer.sync.syncPage
import com.rigatoni534.pastaplayer.ui.LocalBottomBarSpace
import com.rigatoni534.pastaplayer.ui.MorphShape
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.ThemePresetRow
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.smartTap
import com.rigatoni534.pastaplayer.ui.glass.LargeFlexibleTopAppBar
import com.rigatoni534.pastaplayer.ui.glass.Slider
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.glass.ToggleButton
import com.rigatoni534.pastaplayer.ui.screenSlide
import kotlinx.coroutines.launch

typealias SettingsChange = ((AppSettings) -> AppSettings) -> Unit

private enum class SettingsPage(
    val title: String,
    val summary: String,
    @param:DrawableRes val icon: Int,
) {
    Look("Look & feel", "Themes, colors, font", R.drawable.ms_palette),
    Song("Backgrounds", "Song cover backdrop, colors and live shapes", R.drawable.ms_album),
    Glass("Glass", "Liquid glass or Material 3 frosted glass", R.drawable.ms_water_drop),
    Expressive("Expressive", "Faithful, Ultra and Smart Expressive", R.drawable.ms_auto_awesome),
    Lyrics("Lyrics", "Synced lyrics, their effects, and finding them online", R.drawable.ms_lyrics),
    Player("Player", "The seek bar, how artists are written, and a few songs", R.drawable.ms_graphic_eq),
    Equalizer("Equalizer", "Bass, treble and presets for what you play", R.drawable.ms_equalizer),
    // Keeps its old name in code: Better Together used to be called Cool Integrations.
    Cool("Better Together", "Your home screen and keyboard, joined in", R.drawable.ms_interests),
    Sync("Sync", "Your phone, PC and TV, all the same", R.drawable.ms_devices),
    Discord("Discord", "Show friends what you're listening to", R.drawable.ms_headphones),
}

/** Each category gets its own Material shape. */
private fun SettingsPage.shape(): RoundedPolygon = when (this) {
    SettingsPage.Look -> MaterialShapes.Cookie9Sided
    SettingsPage.Song -> MaterialShapes.Sunny
    SettingsPage.Glass -> MaterialShapes.Clover4Leaf
    SettingsPage.Expressive -> MaterialShapes.SoftBurst
    SettingsPage.Lyrics -> MaterialShapes.Puffy
    SettingsPage.Player -> MaterialShapes.Cookie6Sided
    SettingsPage.Equalizer -> MaterialShapes.Flower
    SettingsPage.Cool -> MaterialShapes.Pentagon
    SettingsPage.Sync -> MaterialShapes.Clover8Leaf
    SettingsPage.Discord -> MaterialShapes.Cookie7Sided
}

/**
 * Settings: a home page of categories, each opening its own page with a springy slide.
 * Same look and the same settings as Pastaboard's theme, glass and snow pages.
 */
@Composable
fun SettingsScreen(settings: AppSettings, onChange: SettingsChange) {
    var pageName by rememberSaveable { mutableStateOf<String?>(null) }
    val page = SettingsPage.entries.firstOrNull { it.name == pageName }
    val motion = MaterialTheme.motionScheme
    val context = LocalContext.current

    // Wide windows have room for both: the categories on the left, the picked one on the right.
    if (LocalWide.current) {
        val sides = LocalPageSides.current
        val shown = page ?: SettingsPage.Look
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(sides.start + 380.dp)) {
                CompositionLocalProvider(LocalPageSides provides PageSides(sides.start, 14.dp)) { SettingsHome(shown) { pageName = it.name } }
            }
            CompositionLocalProvider(LocalPageSides provides PageSides(14.dp, sides.end)) {
                AnimatedContent(
                    shown,
                    Modifier.weight(1f),
                    transitionSpec = {
                        val down = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (slideInVertically(motion.defaultSpatialSpec()) { it / 10 * down } + fadeIn(motion.defaultEffectsSpec()))
                            .togetherWith(fadeOut(motion.fastEffectsSpec()))
                    },
                    label = "settingsPane",
                ) { p -> SettingsPageScaffold(p.title, onBack = null) { settingsPage(p, settings, onChange, context) } }
            }
        }
        return
    }

    // Predictive back: swiping back shows the settings home underneath.
    PredictiveBackHost(
        current = page,
        backTarget = null,
        enabled = page != null,
        onBack = { pageName = null },
        label = "settingsPage",
        transitionSpec = {
            val forward = targetState != null
            with(SmartMotion) { smartTransform(forward, motion) } ?: screenSlide(forward, motion)
        },
    ) { p ->
        if (p == null) {
            SettingsHome {
                SmartMotion.open()
                pageName = it.name
            }
        } else {
            SettingsPageScaffold(p.title, onBack = { pageName = null }) {
                settingsPage(p, settings, onChange, context)
            }
        }
    }
}

private fun LazyListScope.settingsPage(page: SettingsPage, settings: AppSettings, onChange: SettingsChange, context: Context) = when (page) {
    SettingsPage.Look -> lookPage(settings, onChange)
    SettingsPage.Song -> songPage(settings, onChange)
    SettingsPage.Glass -> glassPage(settings, onChange)
    SettingsPage.Expressive -> expressivePage(settings, onChange)
    SettingsPage.Lyrics -> lyricsPage(settings, onChange)
    SettingsPage.Player -> playerPage(settings, onChange)
    // PCs have none of their own to open.
    SettingsPage.Equalizer -> equalizerPage(settings, onChange, if (Device.isPc) null else { { openPhonesEqualizer(context) } })
    SettingsPage.Cool -> coolPage(settings, onChange)
    SettingsPage.Sync -> syncPage()
    SettingsPage.Discord -> discordPage()
}

/** The categories. [shown] is the one that's open next to them, in a wide window. */
@Composable
private fun SettingsHome(shown: SettingsPage? = null, onOpen: (SettingsPage) -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Settings") },
                subtitle = { Text("Make PastaPlayer yours") },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = LocalPageSides.current.start, end = LocalPageSides.current.end, top = padding.calculateTopPadding() + 8.dp, bottom = 24.dp + LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Pastaboard is a phone keyboard, so there's nothing to be together with on a PC.
            val groups = listOf(
                "Appearance" to listOf(SettingsPage.Look, SettingsPage.Song, SettingsPage.Glass, SettingsPage.Expressive),
                "Music" to listOf(SettingsPage.Player, SettingsPage.Lyrics, SettingsPage.Equalizer),
                "Connected" to buildList {
                    if (!Device.isPc) add(SettingsPage.Cool)
                    add(SettingsPage.Sync)
                    if (hasDiscordPage) add(SettingsPage.Discord)
                },
            )
            var idx = 0
            groups.forEach { (heading, pages) ->
                item { SectionHeader(heading) }
                pages.forEachIndexed { i, p ->
                    val myIndex = idx++
                    item(key = p.name) {
                        CategoryRow(
                            position = when {
                                pages.size == 1 -> GroupPosition.Single
                                i == 0 -> GroupPosition.First
                                i == pages.lastIndex -> GroupPosition.Last
                                else -> GroupPosition.Middle
                            },
                            icon = p.icon,
                            shape = p.shape(),
                            title = p.title,
                            summary = p.summary,
                            index = myIndex,
                            selected = p == shown,
                        ) { onOpen(p) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsPageScaffold(title: String, onBack: (() -> Unit)?, content: LazyListScope.() -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = if (onBack == null) NoIcon else {
                    { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ms_arrow_back), "Back") } }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val entrance = rememberEntrance()
        LazyColumn(
            contentPadding = PaddingValues(start = LocalPageSides.current.start, end = LocalPageSides.current.end, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp + LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Every row on every page springs in after the one above it.
            EntranceListScope(this, entrance).content()
        }
    }
}

/** Wraps each item of a list in [springIn], counting them in order. */
private class EntranceListScope(private val base: LazyListScope, private val entrance: Entrance) : LazyListScope by base {
    private var next = 0

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        val index = next++
        val e = entrance
        base.item(key, contentType) { Box(Modifier.springIn(e, index)) { content() } }
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        val first = next
        next += count
        val e = entrance
        base.items(count, key, contentType) { i -> Box(Modifier.springIn(e, first + i)) { itemContent(i) } }
    }
}

private fun openPhonesEqualizer(context: Context) {
    val intent = PlaybackService.equalizerIntent(context.packageName)
    if (intent == null) {
        Toast.makeText(context, "Play something first, then open the equalizer", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "This phone doesn't have an equalizer", Toast.LENGTH_SHORT).show()
    }
}

// ---- Pages ---------------------------------------------------------------------------------------

private fun LazyListScope.lookPage(settings: AppSettings, onChange: SettingsChange) {
    item { SectionHeader("Theme") }
    item {
        Group(position = GroupPosition.First) {
            SettingTitle(R.drawable.ms_dark_mode, "Mode")
            Spacer(Modifier.height(12.dp))
            ThemeModeButtons(settings.themeMode) { mode -> onChange { it.copy(themeMode = mode) } }
        }
    }
    item {
        Group(position = GroupPosition.Middle) {
            SettingTitle(R.drawable.ms_palette, "Themes")
            Spacer(Modifier.height(8.dp))
            ThemePresetRow(settings, onChange)
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        item {
            SwitchRow(GroupPosition.Middle, R.drawable.ms_palette, if (Device.isPc) "Windows colors" else "Wallpaper colors", if (Device.isPc) "Match the accent color you picked in Windows" else "Match your wallpaper with Material You",
                settings.dynamicColor) { v -> onChange { it.copy(dynamicColor = v) } }
        }
    }
    item {
        AnimatedVisibility(
            visible = !settings.dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Group(position = GroupPosition.Middle) {
                SettingTitle(R.drawable.ms_palette, "Custom color")
                Spacer(Modifier.height(12.dp))
                ColorSwatches(settings.seedColor) { c -> onChange { it.copy(seedColor = c) } }
                Spacer(Modifier.height(12.dp))
                SettingSubtitle("Or any hue")
                HueSlider(settings.seedColor) { c -> onChange { it.copy(seedColor = c) } }
                Spacer(Modifier.height(16.dp))
                SettingSubtitle("Palette style")
                FlowRow(Modifier.padding(start = 34.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ColorStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.colorStyle == style,
                            onClick = { onChange { it.copy(colorStyle = style) } },
                            label = { Text(style.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                SettingSubtitle("Contrast")
                Row(Modifier.padding(start = 34.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0f to "Standard", 0.5f to "Medium", 1f to "High").forEach { (level, label) ->
                        FilterChip(
                            selected = settings.contrast == level,
                            onClick = { onChange { it.copy(contrast = level) } },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }
    }
    item {
        SwitchRow(GroupPosition.Last, R.drawable.ms_dark_mode, "Pure black", "Black background in dark mode, easier on OLED batteries",
            settings.amoled) { v -> onChange { it.copy(amoled = v) } }
    }
    item { SectionHeader("Text") }
    item { FontItem(settings, onChange, GroupPosition.Single) }
}

/** Any colour for the theme, by its hue. It's taken on when let go, so the app isn't recoloured all the way along. */
@Composable
private fun HueSlider(seed: Int, onPick: (Int) -> Unit) {
    val r = (seed shr 16 and 255) / 255f
    val g = (seed shr 8 and 255) / 255f
    val b = (seed and 255) / 255f
    val top = maxOf(r, g, b)
    val spread = top - minOf(r, g, b)
    val now = when {
        spread == 0f -> 0f
        top == r -> ((g - b) / spread).mod(6f)
        top == g -> (b - r) / spread + 2
        else -> (r - g) / spread + 4
    } * 60
    var hue by remember(seed) { mutableFloatStateOf(now) }
    Row(Modifier.padding(start = 34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(32.dp).background(Color.hsv(hue.coerceIn(0f, 359f), 0.7f, 0.85f), CircleShape))
        Slider(hue, { hue = it }, Modifier.weight(1f), valueRange = 0f..359f, onValueChangeFinished = { onPick(Color.hsv(hue.coerceIn(0f, 359f), 0.7f, 0.85f).toArgb()) })
    }
}

private fun LazyListScope.songPage(settings: AppSettings, onChange: SettingsChange) {
    item { SectionHeader("Now playing") }
    item {
        Group(GroupPosition.First) {
            SettingTitle(R.drawable.ms_album, "Background")
            SettingSubtitle("Behind the whole app while a song plays")
            Spacer(Modifier.height(14.dp))
            SongBackgroundButtons(settings.songBackground) { v -> onChange { it.copy(songBackground = v) } }
        }
    }
    item {
        SliderRow(GroupPosition.Middle, settings.songBackground != SongBackground.Off, R.drawable.ms_visibility, "Strength",
            settings.songBackgroundStrength, 0f..1f,
            { when { it < 0.25f -> "Subtle"; it < 0.6f -> "Balanced"; it < 0.85f -> "Bold"; else -> "Vivid" } }) { v -> onChange { it.copy(songBackgroundStrength = v) } }
    }
    item {
        ToggleRow(GroupPosition.Last, true, R.drawable.ms_palette, "Song colors",
            "The whole app takes its colors from the album cover, in your palette style. Off: only the player does.",
            settings.songColors) { v -> onChange { it.copy(songColors = v) } }
    }
    item { SectionHeader("Everywhere") }
    item {
        ToggleRow(
            GroupPosition.Single,
            enabled = !settings.faithfulExpressive,
            R.drawable.ms_auto_awesome,
            "Live background everywhere",
            if (settings.faithfulExpressive) "Unavailable while Faithful Expressive is on"
            else "Keep the drifting Expressive shapes behind every page — they get shoved around when you switch tabs!",
            settings.liveBackgroundEverywhere,
        ) { v -> onChange { it.copy(liveBackgroundEverywhere = v) } }
    }
}

/** Album art / Gradient / Off, as one connected button group. */
@Composable
private fun SongBackgroundButtons(selected: SongBackground, onSelect: (SongBackground) -> Unit) {
    val options = SongBackground.entries
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelect(option) },
                modifier = Modifier.weight(1f),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(option.label, maxLines = 1)
            }
        }
    }
}

private fun LazyListScope.glassPage(settings: AppSettings, onChange: SettingsChange) {
    val liquid = settings.liquidGlass
    val frost = settings.frostedGlass && !liquid
    val tunable = liquid && !settings.faithfulGlass
    val frostAllowed = !liquid && !settings.faithfulExpressive

    item {
        ToggleRow(
            GroupPosition.First,
            enabled = !frost,
            R.drawable.ms_water_drop,
            "Liquid glass",
            "Cards, bars, buttons and popups turn to glass that bends and blurs what's behind it." + if (Device.isPc) "" else " Bending needs Android 13 or newer.",
            liquid,
        ) { v -> onChange { it.copy(liquidGlass = v, frostedGlass = if (v) false else it.frostedGlass) } }
    }
    item {
        ToggleRow(
            GroupPosition.Last,
            enabled = frostAllowed,
            R.drawable.ms_cloud,
            "Frosted glass",
            if (settings.faithfulExpressive) "Unavailable while Faithful Expressive is on"
            else "Smooth Material 3 Expressive matte blur for floating bars and player controls — no bending or glossy shine",
            frost,
        ) { v -> onChange { it.copy(frostedGlass = v, liquidGlass = if (v) false else it.liquidGlass) } }
    }

    if (!liquid && !frost) {
        item {
            Text(
                "Pick Liquid glass or Frosted glass above to see its settings. Only one can be on at a time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 16.dp, end = 8.dp),
            )
        }
        return
    }

    if (liquid) {
        item { SectionHeader("Style") }
        item {
            ToggleRow(GroupPosition.Single, true, R.drawable.ms_verified, "Faithful Liquid Glass",
                "Like Apple does it: glass only for navigation and controls, songs and cards stay solid, with Apple's look instead of the sliders below",
                settings.faithfulGlass) { v -> onChange { it.copy(faithfulGlass = v) } }
        }

        item { SectionHeader("Where") }
        item {
            ToggleRow(GroupPosition.First, true, R.drawable.ms_home, "Home",
                "Glass cards over the bouncing shapes", settings.glassHome) { v -> onChange { it.copy(glassHome = v) } }
        }
        item {
            ToggleRow(GroupPosition.Middle, true, R.drawable.ms_library_music, "Other pages",
                "Library, More, Settings, albums and artists. Off, they're the usual solid Material 3, without the shapes behind",
                settings.glassPages) { v -> onChange { it.copy(glassPages = v) } }
        }
        item {
            ToggleRow(GroupPosition.Middle, settings.glassPages && !settings.faithfulGlass, R.drawable.ms_interests, "Shapes behind pages",
                "Still Material shapes behind the other pages, so the glass always has something to bend",
                settings.glassShapes) { v -> onChange { it.copy(glassShapes = v) } }
        }
        item {
            ToggleRow(GroupPosition.Middle, true, R.drawable.ms_more_horiz, "Tab bar",
                "A floating glass capsule. Off, it's the usual navigation bar", settings.glassTabBar) { v -> onChange { it.copy(glassTabBar = v) } }
        }
        item {
            ToggleRow(GroupPosition.Last, true, R.drawable.ms_chat_bubble, "Popups",
                "Dialogs, sheets and menus as glass", settings.glassPopups) { v -> onChange { it.copy(glassPopups = v) } }
        }

        item { SectionHeader("Look") }
        item {
            SliderRow(GroupPosition.First, tunable, R.drawable.ms_visibility, "Clarity", settings.glassClarity, 0f..1f,
                { when { it < 0.25f -> "Frosted"; it < 0.6f -> "Balanced"; it < 0.85f -> "Clear"; else -> "Crystal" } }) { v -> onChange { it.copy(glassClarity = v) } }
        }
        item {
            SliderRow(GroupPosition.Middle, tunable, R.drawable.ms_cloud, "Blur", settings.glassBlur, 0f..3f,
                { if (it < 0.05f) "None" else "${"%.1f".format(it)}×" }) { v -> onChange { it.copy(glassBlur = v) } }
        }
        item {
            SliderRow(GroupPosition.Middle, tunable, R.drawable.ms_brightness_auto, "Refraction", settings.glassBend, 0f..2.5f,
                { if (it < 0.05f) "Flat" else "${"%.1f".format(it)}×" }) { v -> onChange { it.copy(glassBend = v) } }
        }
        item {
            ToggleRow(GroupPosition.Middle, tunable, R.drawable.ms_palette, "Rainbow edges",
                "Colors split a little where the glass bends, like a real lens", settings.glassRainbow) { v -> onChange { it.copy(glassRainbow = v) } }
        }
        item {
            ToggleRow(GroupPosition.Last, true, R.drawable.ms_light_mode, "Edge highlights",
                "A thin shine along the edges of glass, like light catching it. Off, only the tab bar and the mini player keep theirs",
                settings.glassHighlights) { v -> onChange { it.copy(glassHighlights = v) } }
        }
        item { SectionHeader("Performance") }
        item { HqBlurRow(settings, onChange) }
        item {
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = {
                    val d = AppSettings()
                    onChange {
                        it.copy(
                            glassClarity = d.glassClarity,
                            glassBlur = d.glassBlur,
                            glassBend = d.glassBend,
                            glassRainbow = d.glassRainbow,
                            glassHighlights = d.glassHighlights,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().smartTap(),
            ) {
                Icon(painterResource(R.drawable.ms_auto_awesome), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset liquid glass defaults")
            }
        }
        if (!Device.isPc) item {
            Text(
                "Bending and blurring what's behind the glass needs Android 13 or newer. On older versions the glass is a flat tint.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 12.dp, end = 8.dp),
            )
        }
    } else {
        item { SectionHeader("Style") }
        item {
            ToggleRow(GroupPosition.Single, true, R.drawable.ms_verified, "Faithful Frosted Glass",
                "Only navigation and controls are frosted; songs and cards stay solid, like Material 3 Expressive",
                settings.faithfulFrost) { v -> onChange { it.copy(faithfulFrost = v) } }
        }

        item { SectionHeader("Where") }
        item {
            ToggleRow(GroupPosition.First, !settings.faithfulFrost && !settings.liveBackgroundEverywhere, R.drawable.ms_interests, "Shapes behind pages",
                if (settings.liveBackgroundEverywhere) "Replaced by Live background everywhere"
                else "Still Material shapes behind pages, so frosted surfaces always have soft color to diffuse",
                settings.glassShapes) { v -> onChange { it.copy(glassShapes = v) } }
        }
        item {
            ToggleRow(GroupPosition.Last, true, R.drawable.ms_chat_bubble, "Popups",
                "Dialogs, sheets and menus as frosted glass", settings.glassPopups) { v -> onChange { it.copy(glassPopups = v) } }
        }

        item { SectionHeader("Look") }
        item {
            SliderRow(GroupPosition.First, true, R.drawable.ms_visibility, "Tint", settings.frostTint, 0.12f..0.72f,
                { when { it < 0.28f -> "Airy"; it < 0.45f -> "Balanced"; it < 0.6f -> "Matte"; else -> "Heavy" } }) { v -> onChange { it.copy(frostTint = v) } }
        }
        item {
            SliderRow(GroupPosition.Middle, true, R.drawable.ms_cloud, "Blur", settings.frostBlur, 0.25f..2.5f,
                { "${"%.1f".format(it)}×" }) { v -> onChange { it.copy(frostBlur = v) } }
        }
        item {
            SliderRow(GroupPosition.Middle, true, R.drawable.ms_auto_awesome, "Matte haze", settings.frostMatte, 0f..1f,
                { when { it < 0.05f -> "Clear"; it < 0.4f -> "Satin"; it < 0.75f -> "Milky"; else -> "Thick" } }) { v -> onChange { it.copy(frostMatte = v) } }
        }
        item {
            SliderRow(GroupPosition.Middle, true, R.drawable.ms_interests, "Grain", settings.frostGrainStrength, 0f..1f,
                { when { it < 0.05f -> "Smooth"; it < 0.35f -> "Fine"; it < 0.7f -> "Etched"; else -> "Coarse" } }) { v -> onChange { it.copy(frostGrainStrength = v, frostGrain = v > 0.02f) } }
        }
        item {
            SliderRow(GroupPosition.Last, true, R.drawable.ms_light_mode, "Edge highlight", settings.frostEdgeStrength, 0f..1f,
                { when { it < 0.05f -> "Off"; it < 0.35f -> "Soft"; it < 0.7f -> "Crisp"; else -> "Bright" } }) { v -> onChange { it.copy(frostEdgeStrength = v, frostEdge = v > 0.02f) } }
        }
        item { SectionHeader("Performance") }
        item { HqBlurRow(settings, onChange) }
        item {
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = {
                    val d = AppSettings()
                    onChange {
                        it.copy(
                            frostTint = d.frostTint,
                            frostBlur = d.frostBlur,
                            frostMatte = d.frostMatte,
                            frostGrain = d.frostGrain,
                            frostGrainStrength = d.frostGrainStrength,
                            frostEdge = d.frostEdge,
                            frostEdgeStrength = d.frostEdgeStrength,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().smartTap(),
            ) {
                Icon(painterResource(R.drawable.ms_auto_awesome), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset frosted glass defaults")
            }
        }
        if (!Device.isPc) item {
            Text(
                "Blurring what's behind frosted surfaces needs Android 12 or newer. On older versions they fall back to a flat tint.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 12.dp, end = 8.dp),
            )
        }
    }
}

@Composable
private fun HqBlurRow(settings: AppSettings, onChange: SettingsChange) {
    var ask by remember { mutableStateOf(false) }
    ToggleRow(
        GroupPosition.Single,
        enabled = true,
        R.drawable.ms_verified,
        "High-quality blur",
        "Full-resolution, uncapped blur for frosted and liquid glass. May cause lag or higher battery use.",
        settings.hqBlur,
    ) { turnOn ->
        if (turnOn) ask = true else onChange { it.copy(hqBlur = false) }
    }
    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("Enable high-quality blur?") },
            text = {
                Text("High-quality blur renders at a much higher resolution with no blur radius cap. It looks smoother and creamier behind frosted and liquid glass, but it uses noticeably more GPU power and may cause lag, stutter, or higher battery drain.")
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = false
                    onChange { it.copy(hqBlur = true) }
                }) { Text("I understand, turn on") }
            },
            dismissButton = {
                TextButton(onClick = { ask = false }) { Text("Cancel") }
            },
        )
    }
}

private fun LazyListScope.expressivePage(settings: AppSettings, onChange: SettingsChange) {
    val extras = !settings.faithfulExpressive
    item { SectionHeader("Style") }
    item {
        SwitchRow(GroupPosition.Single, R.drawable.ms_verified, "Faithful Expressive",
            "Material 3 Expressive by the book: the standard motion springs, type and colors. Ultra Expressive and Smart Expressive stay off while this is on.",
            settings.faithfulExpressive) { v -> onChange { it.copy(faithfulExpressive = v) } }
    }
    item { SectionHeader("Just for fun") }
    item { UltraCard(settings, onChange, enabled = extras) }
    item { Spacer(Modifier.height(8.dp)) }
    item {
        ToggleRow(GroupPosition.Single, extras, R.drawable.ms_auto_awesome, "Smart Expressive",
            "Animations follow what you tap: it swells up and melts into the page it opens, and back shrinks the page into where it came from",
            settings.smartExpressive && extras) { v -> onChange { it.copy(smartExpressive = v) } }
    }
}

/** How much Carbonara-Sync has learned, and a way to start it over. */
@Composable
private fun LearnedRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songs = CarbonaraEar.learned
    LaunchedEffect(Unit) { CarbonaraEar.remember(context) }
    Group(position = GroupPosition.Last) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(
                    R.drawable.ms_auto_awesome,
                    when (songs) {
                        null, 0 -> "Nothing learned yet"
                        1 -> "Learned from 1 song"
                        else -> "Learned from $songs songs"
                    },
                )
                SettingSubtitle(
                    "It already knows what words sound like, and every song with synced lyrics teaches it more about the voices you listen to. " +
                        "Songs it heard early on get another listen once it knows more",
                )
            }
            if (songs != null && songs > 0) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { scope.launch { CarbonaraEar.forget(context) } }) { Text("Reset") }
            }
        }
    }
}

/**
 * Where the .lrc files are. Android won't let a music app read them by itself, so the user picks the
 * folder once and PastaPlayer keeps access to it.
 */
@Composable
private fun LyricsFolderRow(folder: String?, onPick: (String?) -> Unit) {
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            LyricsFolder.keep(context, uri)
            onPick(uri.toString())
        }
    }
    Group(position = GroupPosition.First, onClick = { pick.launch(folder?.let(Uri::parse) ?: LyricsFolder.musicFolder) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(R.drawable.ms_library_music, "Lyrics folder")
                SettingSubtitle(
                    if (folder == null && Device.isPc) "Lyrics right next to a song are found by themselves. If your .lrc files are somewhere else, choose that folder"
                    else if (folder == null) "Got .lrc files? Android doesn't let music apps see them on their own. Choose the folder " +
                        "they're in (like Music) and PastaPlayer finds the one for each song by its name"
                    else "${LyricsFolder.label(folder)}. Files are matched to songs by name, in any folder inside it",
                )
            }
            if (folder != null) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    LyricsFolder.forget()
                    onPick(null)
                }) { Text("Remove") }
            }
        }
    }
}

private fun LazyListScope.lyricsPage(settings: AppSettings, onChange: SettingsChange) {
    item { SectionHeader("Carbonara-Sync 3.0") }
    item {
        ToggleRow(GroupPosition.First, true, R.drawable.ms_graphic_eq, "Listen for the words",
            "PastaPlayer listens to each song to find where every word is really sung, holds notes as long as the singer does, and " +
                "fixes lyrics that run early or late, and puts lines that are each off by themselves closer to where they're sung. It takes a few seconds, once per song, and stays on your ${Device.name}. Off, it estimates from the words alone",
            settings.lyricsListen) { v -> onChange { it.copy(lyricsListen = v) } }
    }
    item { LearnedRow() }
    item { SectionHeader("Finding lyrics") }
    item { LyricsFolderRow(settings.lyricsFolder) { f -> onChange { it.copy(lyricsFolder = f) } } }
    item {
        ToggleRow(GroupPosition.Last, true, R.drawable.ms_language, "Look them up online",
            "When a song has no lyrics of its own (in the file or your lyrics folder), ask LRCLIB, a free lyrics library. " +
                "This sends the song's title, artist, album and length to lrclib.net. Off, you can still search for one song from the player",
            settings.lyricsOnline) { v -> onChange { it.copy(lyricsOnline = v) } }
    }
    item { SectionHeader("Effects") }
    item {
        ToggleRow(GroupPosition.First, true, R.drawable.ms_water_drop, "Blur faraway lines",
            "Lines further from the one being sung go out of focus. Scroll and everything sharpens" + if (Device.isPc) "" else ". Needs Android 12 or later",
            settings.lyricsBlur) { v -> onChange { it.copy(lyricsBlur = v) } }
    }
    item {
        ToggleRow(GroupPosition.Middle, true, R.drawable.ms_light_mode, "Glow",
            "In the lyrics, words glow in the song's colour, as strongly as the singer sings them", settings.lyricsGlow) { v -> onChange { it.copy(lyricsGlow = v) } }
    }
    item {
        ToggleRow(GroupPosition.Middle, true, R.drawable.ms_auto_awesome, "Full screen effects",
            "Posters, scenery and sparks in full screen lyrics. Off, they look as they do on Now Playing",
            settings.lyricsEffects) { v -> onChange { it.copy(lyricsEffects = v) } }
    }
    item {
        ToggleRow(GroupPosition.Middle, true, R.drawable.ms_album, "On the cover",
            "With the lyrics closed, the line being sung shows over the album cover (for songs with synced lyrics)",
            settings.lyricsOnCover) { v -> onChange { it.copy(lyricsOnCover = v) } }
    }
    item {
        SliderRow(GroupPosition.Last, true, R.drawable.ms_text_fields, "Text size", settings.lyricsSize, 0.8f..1.4f,
            { "${(it * 100).toInt()}%" }) { v -> onChange { it.copy(lyricsSize = v) } }
    }
}

private fun LazyListScope.playerPage(settings: AppSettings, onChange: SettingsChange) {
    // The phone has its media notification already.
    if (Device.isPc) {
        item { SectionHeader("Notifications") }
        item {
            ToggleRow(GroupPosition.Single, true, R.drawable.ms_music_note_fill, "Say what's playing",
                "A card with the cover pops up in the screen's bottom corner when a new song comes on and PastaPlayer isn't the window you're in. It makes no sound",
                settings.songNotices) { v -> onChange { it.copy(songNotices = v) } }
        }
    }
    item { SectionHeader("Now Playing screen") }
    item {
        Group(GroupPosition.First) {
            SettingTitle(R.drawable.ms_album, "Cover shape")
            FlowRow(Modifier.padding(start = 34.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoverShape.entries.forEach { shape ->
                    FilterChip(selected = settings.coverShape == shape, onClick = { onChange { it.copy(coverShape = shape) } }, label = { Text(shape.label) })
                }
            }
        }
    }
    item {
        ToggleRow(GroupPosition.Middle, true, R.drawable.ms_volume_up, "Volume bar", "A slider for the volume under the controls",
            settings.playerVolume) { v -> onChange { it.copy(playerVolume = v) } }
    }
    item {
        ToggleRow(GroupPosition.Middle, true, R.drawable.ms_graphic_eq, "Squiggly seek bar", "Off, it's a straight line",
            settings.wavySeek) { v -> onChange { it.copy(wavySeek = v) } }
    }
    item {
        ToggleRow(GroupPosition.Last, settings.wavySeek, R.drawable.ms_graphic_eq, "Squiggle to the beat",
            "The squiggle moves at the speed of the song: a crest or a dip for every beat. The tempo comes from the song's BPM tag, or " +
                "PastaPlayer works it out from the sound. Off, it drifts along slowly",
            settings.squiggleBeat) { v -> onChange { it.copy(squiggleBeat = v) } }
    }
    item { SectionHeader("Artists") }
    item {
        Group(GroupPosition.Single) {
            SettingTitle(R.drawable.ms_person, "Several artists on one song")
            SettingSubtitle("Which characters separate artists in your files' tags. They're shown as “One, Two, and Three”, and each gets the song on their page.")
            FlowRow(Modifier.padding(start = 34.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ArtistSeparator.entries.forEach { sep ->
                    val on = sep.id in settings.artistSeparators
                    FilterChip(
                        selected = on,
                        onClick = {
                            onChange {
                                val now = it.artistSeparators
                                it.copy(artistSeparators = if (sep.id in now) now.filter { c -> c != sep.id } else now + sep.id)
                            }
                        },
                        label = { Text(sep.label) },
                    )
                }
            }
            Text(
                "“${ArtistNames.display("Artist One; Artist Two; Artist Three", settings.artistSeparators)}”",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 34.dp, top = 8.dp),
            )
            if (settings.artistSeparators.any { it != ';' }) {
                SettingSubtitle("Slashes, commas and bars are in some artists' own names too, so a few might get split by mistake.")
            }
        }
    }
    musicPlaces()
    item { SectionHeader("Something to play") }
    item { PastaSongsRow() }
}

/** Adds the songs from PastaPlayer's screenshots to the phone's music, or takes them out again. */
@Composable
private fun PastaSongsRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val here = PastaSongs.here
    val progress = PastaSongs.progress
    LaunchedEffect(Unit) { PastaSongs.check(context) }
    // Android may ask before deleting; once that's allowed, look again if everything's gone.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) scope.launch { PastaSongs.remove(context) }
        else scope.launch { PastaSongs.check(context) }
    }
    val on = progress != null || (here ?: 0) > 0
    val some = progress == null && here != null && here in 1 until PastaSongs.count
    fun change(v: Boolean) {
        if (v) PastaSongs.add(context)
        else scope.launch { PastaSongs.remove(context)?.let { ask.launch(IntentSenderRequest.Builder(it).build()) } }
    }
    Group(position = GroupPosition.Single, onClick = if (here != null) ({ change(!on) }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(R.drawable.ms_music_note, "The Pasta Collection")
                SettingSubtitle(
                    when {
                        progress != null -> "Getting song ${PastaSongs.current.coerceAtLeast(1)} of ${PastaSongs.count}"
                        PastaSongs.problem != null -> PastaSongs.problem!!
                        some -> "$here of ${PastaSongs.count} songs are on your ${Device.name}"
                        on -> "${PastaSongs.count} songs, in Music/PastaPlayer. Turn off to delete them from your ${Device.name}"
                        else -> "The songs from PastaPlayer's screenshots, made for real: ${PastaSongs.count} originals with covers, " +
                            "seven of them with synced lyrics. Downloads ${PastaSongs.megabytes}\u00A0MB to your Music folder"
                    },
                )
            }
            if (some) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { change(true) }) { Text("Get the rest") }
            }
            Spacer(Modifier.width(12.dp))
            ExpressiveSwitch(on, ::change, here != null)
        }
        if (progress != null) {
            LinearWavyProgressIndicator(
                progress = { PastaSongs.progress ?: 1f },
                modifier = Modifier.fillMaxWidth().padding(start = 34.dp, top = 12.dp),
            )
        }
    }
}

/** Better Together (Cool Integrations in the code and the protocol). */
private fun LazyListScope.coolPage(settings: AppSettings, onChange: SettingsChange) {
    item { SectionHeader("On your home screen") }
    item {
        WidgetPreview(
            settings.coolNowPlaying,
            LyricsPrefs(online = settings.lyricsOnline, folder = settings.lyricsFolder, listen = settings.lyricsListen),
        )
    }
    item { SectionHeader("What they do together") }
    item {
        val context = LocalContext.current
        ToggleRow(GroupPosition.First, true, R.drawable.ms_interests, "Play together",
            "Widgets get the lyrics, and Pastaboard hears what's playing once you allow PastaPlayer there.",
            settings.coolNowPlaying) { v ->
            onChange { it.copy(coolNowPlaying = v) }
            // On: say hello (so PastaPlayer shows up in Pastaboard). Off: the keyboard forgets the song now.
            if (v) CoolIntegrations.helloLater(context) else CoolIntegrations.clearLater(context)
        }
    }
    item { TogetherPerks(settings.coolNowPlaying) }
    item { SectionHeader("Your keyboard") }
    item { PastaboardStatus(settings.coolNowPlaying) }
    item { PastaboardDetails(settings.coolNowPlaying) }
    item {
        val context = LocalContext.current
        LaunchedEffect(Unit) { Together.load(context) }
        val songs = Together.songs
        // "Cool Integrations" is what Pastaboard itself calls it.
        Text(
            (if (songs > 1) "$songs songs played with your keyboard so far. " else "") +
                "Pastaboard keeps what PastaPlayer sends in memory only, and only uses it on your phone. You can turn PastaPlayer " +
                "off there at any time (in Pastaboard: More → Experimental → Cool Integrations → Apps).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

internal fun LazyListScope.snowPage(settings: AppSettings, onChange: SettingsChange) {
    val season = snowSeason()
    item { SectionHeader("Seasonal") }
    item {
        val on = settings.snowfall && season
        Group(position = GroupPosition.First, onClick = if (season) ({ onChange { it.copy(snowfall = !it.snowfall) } }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).alpha(if (season) 1f else 0.5f)) {
                    SettingTitle(R.drawable.ms_ac_unit, "Snowfall")
                    SettingSubtitle(
                        if (season) "Snow falls over the app, and settles on the cover in the player." + if (Device.isPc) "" else " Tilt your phone and it follows; shake it to send the snow flying."
                        else "Only available from December 1 to February 1",
                    )
                }
                Spacer(Modifier.width(12.dp))
                ExpressiveSwitch(on, { v: Boolean -> onChange { it.copy(snowfall = v) } }.takeIf { season }, season)
            }
        }
    }
    val enabled = season && settings.snowfall
    item {
        SliderRow(GroupPosition.Middle, enabled, R.drawable.ms_timer, "Snowfall speed", settings.snowSpeed, 0.3f..2.5f,
            { "${"%.1f".format(it)}×" }) { v -> onChange { it.copy(snowSpeed = v) } }
    }
    item {
        SliderRow(GroupPosition.Last, enabled, R.drawable.ms_cloud, "Snowfall rate", settings.snowRate, 0.2f..2.3f,
            { when { it < 0.5f -> "A few flakes"; it < 0.9f -> "Light"; it < 1.3f -> "Normal"; it < 1.7f -> "Heavy"; it < SuperstormFrom -> "Blizzard"; else -> "Superstorm" } }) { v -> onChange { it.copy(snowRate = v) } }
    }
    item { SectionHeader("Snow on the ground") }
    item {
        ToggleRow(GroupPosition.First, enabled, R.drawable.ms_height, "Let it pile up",
            "Snow builds up along the bottom" + (if (Device.isPc) "" else " and slides around when you tilt") + ". With Keep it between visits on, it never stops piling up", settings.snowPile) { v -> onChange { it.copy(snowPile = v) } }
    }
    val piling = enabled && settings.snowPile
    item {
        ToggleRow(GroupPosition.Middle, piling, R.drawable.ms_history, "Keep it between visits",
            "The snow is still there next time. It can build up anywhere, as high as it likes, and slides wherever gravity pulls it", settings.snowKeep) { v -> onChange { it.copy(snowKeep = v) } }
    }
    if (!Device.isPc) item {
        ToggleRow(GroupPosition.Middle, piling, R.drawable.ms_lock, "Snow stays put",
            "Shaking or turning the phone over won't get rid of it. It still slides around when you tilt.", settings.snowStick) { v -> onChange { it.copy(snowStick = v) } }
    }
    item {
        val context = LocalContext.current
        Group(position = GroupPosition.Last, onClick = if (piling) ({ SnowBus.clearAll(context) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).alpha(if (piling) 1f else 0.5f)) {
                    SettingTitle(R.drawable.ms_delete, "Clear snow")
                    SettingSubtitle("Sweep away all the snow on the ground")
                }
                FilledTonalButton(onClick = { SnowBus.clearAll(context) }, enabled = piling) { Text("Clear") }
            }
        }
    }
}

// ---- Rows ----------------------------------------------------------------------------------------

/** The featured Ultra Expressive switch: a hero shape that morphs and spins when it's on. */
@Composable
private fun UltraCard(settings: AppSettings, onChange: SettingsChange, enabled: Boolean = true) {
    val on = (settings.ultraExpressive || settings.ultraMax) && enabled
    val max = settings.ultraMax && enabled
    val context = LocalContext.current
    // Five toggles within a few seconds unlocks ULTRAEXPRESSIVE.
    val toggles = remember { ArrayList<Long>() }
    val onToggle: (Boolean) -> Unit = { v ->
        val now = System.currentTimeMillis()
        toggles.removeAll { now - it > 6000 }
        toggles += now
        when {
            !v && max -> onChange { it.copy(ultraExpressive = false, ultraMax = false) }
            toggles.size >= 5 && !max -> {
                toggles.clear()
                onChange { it.copy(ultraExpressive = true, ultraMax = true) }
                Toast.makeText(context, "ULTRAEXPRESSIVE", Toast.LENGTH_LONG).show()
            }
            else -> onChange { it.copy(ultraExpressive = v) }
        }
    }
    val colors = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst) }
    val transition = rememberInfiniteTransition(label = "ultra")
    val wobble by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "ultraWobble",
    )
    val spin by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "ultraSpin")
    val progress by animateFloatAsState(if (on) wobble else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "ultraProgress")
    Surface(
        onClick = { onToggle(!on) },
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        color = if (on) colors.tertiaryContainer else colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(MorphShape(morph, progress, if (on) spin else 0f))
                    .background(if (on) colors.tertiary else colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ms_auto_awesome_fill),
                    null,
                    tint = if (on) colors.onTertiary else colors.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(if (max) "ULTRAEXPRESSIVE" else "Ultra Expressive", style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    if (max) "You asked for this. Everything is far too expressive now. Turn it off to calm down."
                    else "Bouncier motion and bolder colors everywhere",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (on) colors.onTertiaryContainer else colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            ExpressiveSwitch(on, onToggle.takeIf { enabled }, enabled)
        }
    }
}

@Composable
private fun FontItem(settings: AppSettings, onChange: SettingsChange, position: GroupPosition) {
    var showFonts by rememberSaveable { mutableStateOf(false) }
    Group(position = position, onClick = { showFonts = true }) {
        SettingTitle(R.drawable.ms_text_fields, "Font")
        SettingSubtitle(settings.fontName ?: com.rigatoni534.pastaplayer.ui.theme.FlexName)
    }
    if (showFonts) {
        FontSheet(
            current = settings.fontName,
            onDismiss = { showFonts = false },
            onPick = { name ->
                onChange { it.copy(fontName = name) }
                showFonts = false
            },
        )
    }
}

/** A switch row that can be greyed out while the setting it depends on is off. */
@Composable
private fun ToggleRow(
    position: GroupPosition,
    enabled: Boolean,
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Group(position = position, onClick = if (enabled) ({ onChange(!checked) }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).alpha(if (enabled) 1f else 0.5f)) {
                SettingTitle(icon, title)
                SettingSubtitle(subtitle)
            }
            Spacer(Modifier.width(12.dp))
            ExpressiveSwitch(checked, onChange.takeIf { enabled }, enabled)
        }
    }
}

/** A slider row that saves when you let go, with its value shown on the right. */
@Composable
private fun SliderRow(
    position: GroupPosition,
    enabled: Boolean,
    @DrawableRes icon: Int,
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: (Float) -> String,
    onChange: (Float) -> Unit,
) {
    var live by remember(value) { mutableFloatStateOf(value) }
    Group(position = position) {
        Column(Modifier.alpha(if (enabled) 1f else 0.5f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SettingTitle(icon, title) }
                Text(label(live), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = live,
                onValueChange = { live = it },
                onValueChangeFinished = { onChange(live) },
                valueRange = range,
                enabled = enabled,
                modifier = Modifier.padding(start = 26.dp),
            )
        }
    }
}
