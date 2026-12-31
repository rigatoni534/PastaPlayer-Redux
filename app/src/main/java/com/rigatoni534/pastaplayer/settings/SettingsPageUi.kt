@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.settings

import com.rigatoni534.pastaplayer.ui.springIn
import com.rigatoni534.pastaplayer.ui.rememberEntrance
import com.rigatoni534.pastaplayer.ui.Entrance
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.integrations.discordPage
import com.rigatoni534.pastaplayer.integrations.hasDiscordPage
import com.rigatoni534.pastaplayer.musicPlaces
import com.rigatoni534.pastaplayer.sync.syncPage
import com.rigatoni534.pastaplayer.ui.LocalBottomBarSpace
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.LargeFlexibleTopAppBar
import com.rigatoni534.pastaplayer.ui.glass.NoIcon
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.smartTap
import kotlinx.coroutines.delay

/** This device, as the [Catalog] wants to know it. */
internal fun hereNow(): Here = Here(
    where = if (Device.isPc) Where.Pc else if (Device.isTv) Where.Tv else Where.Phone,
    device = Device.name,
    season = snowSeason(),
    materialYou = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    discord = hasDiscordPage,
)

/** For messages with something to press (Undo), at the bottom of the page. */
internal val LocalSnackbar = compositionLocalOf<SnackbarHostState?> { null }

/** One settings page: a title, and a list whose rows spring in. [found] is scrolled to and picked out. */
@Composable
internal fun SettingsPageScaffold(
    title: String,
    onBack: (() -> Unit)?,
    found: String? = null,
    onFoundShown: () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    val list = rememberLazyListState()
    val places = remember { HashMap<String, Int>() }
    LaunchedEffect(found) {
        if (found == null) return@LaunchedEffect
        // The list has to have been laid out once to know where things are.
        withFrameNanos {}
        withFrameNanos {}
        places[found]?.let { list.animateScrollToItem(it) }
        delay(2_200)
        onFoundShown()
    }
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
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = LocalBottomBarSpace.current)) },
    ) { padding ->
        val entrance = rememberEntrance()
        CompositionLocalProvider(LocalSnackbar provides snackbar) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(start = LocalPageSides.current.start, end = LocalPageSides.current.end, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp + LocalBottomBarSpace.current),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Every row on every page springs in after the one above it.
                SettingsListScope(this, entrance, places, found).content()
            }
        }
    }
}

/**
 * Wraps each item of a list in [springIn], counting them in order, so that the one a search asked
 * for can be scrolled to and picked out.
 */
private class SettingsListScope(
    private val base: LazyListScope,
    private val entrance: Entrance,
    private val places: MutableMap<String, Int>,
    private val found: String?,
) : LazyListScope by base {
    private var next = 0
    private var mark = -1

    /** The next item added is [id]'s. */
    fun starts(id: String) {
        places[id] = next
        if (id == found) mark = next
    }

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        val index = next++
        val e = entrance
        val picked = index == mark
        base.item(key, contentType) { Box(Modifier.springIn(e, index).then(if (picked) Modifier.pickedOut() else Modifier)) { content() } }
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

/** A ring and a wash of color that come and go once, over what was searched for. */
@Composable
private fun Modifier.pickedOut(): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(250)
        shown.animateTo(1f, tween(220))
        delay(1_200)
        shown.animateTo(0f, tween(500))
    }
    val color = MaterialTheme.colorScheme.primary
    val corner = rounded(24.dp)
    return drawWithContent {
        drawContent()
        val a = shown.value
        if (a <= 0f) return@drawWithContent
        val round = CornerRadius(corner.topStart.toPx(size, this))
        drawRoundRect(color.copy(alpha = 0.14f * a), cornerRadius = round)
        drawRoundRect(color.copy(alpha = a), cornerRadius = round, style = Stroke(2.dp.toPx()))
    }
}

/** These draw as whole pages' worth of rows of their own. */
private val Lists = setOf("presets.list", "sound.equalizer", "devices.sync", "connections.together", "connections.discord", "library.places")

/** These stand by themselves rather than join the group of rows around them. */
private val Alone = setOf(
    "look.ultra", "about.updates", "library.heardLess", "library.pasta",
    "player.buttonsPreview", "lyrics.preview", "library.preview",
)

private fun SettingItem.standsAlone() = id in Lists || id in Alone || control is Control.Note && id != "connections.widgets" || control is Control.Reset

/** A [page] of the [Catalog], drawn with the phone's and PC's rows. */
internal fun LazyListScope.settingsItems(
    page: PageId,
    settings: AppSettings,
    onChange: SettingsChange,
    here: Here,
    open: (String) -> Unit,
    /** Opens the equalizer that came with the phone, where there's one. */
    onPhones: (() -> Unit)? = null,
) {
    val counting = this as? SettingsListScope
    sectionsOf(page, settings, here).forEachIndexed { n, section ->
        section.title?.let { title -> item(key = "header:${page.name}:$n") { SectionHeader(title) } }
        val items = section.items
        items.forEachIndexed { i, it ->
            counting?.starts(it.id)
            // The rows that go together, on both sides of this one.
            var first = i
            while (first > 0 && !items[first - 1].standsAlone()) first--
            var last = i
            while (last < items.lastIndex && !items[last + 1].standsAlone()) last++
            val position = if (it.standsAlone()) GroupPosition.Single else positionIn(i - first, last - first + 1)
            if (it.id in Lists) listItem(it.id, settings, onChange, onPhones)
            else item(key = it.id) { SettingRow(it, position, settings, onChange, here, open) }
        }
    }
}

private fun LazyListScope.listItem(id: String, settings: AppSettings, onChange: SettingsChange, onPhones: (() -> Unit)?) {
    when (id) {
        "presets.list" -> presetsItems(settings, onChange)
        "sound.equalizer" -> equalizerPage(settings, onChange, onPhones)
        "devices.sync" -> syncPage()
        "connections.together" -> togetherItems(settings, onChange)
        "connections.discord" -> discordPage()
        "library.places" -> musicPlaces()
    }
}

/** The snow page, which More opens too. */
internal fun LazyListScope.snowPage(settings: AppSettings, onChange: SettingsChange) = settingsItems(PageId.Snow, settings, onChange, hereNow(), open = {})

/** The "Reset ... defaults" button. */
@Composable
internal fun ResetButton(title: String, onClick: () -> Unit) {
    com.rigatoni534.pastaplayer.ui.glass.TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).smartTap()) {
        Icon(painterResource(R.drawable.ms_auto_awesome), null, Modifier.width(18.dp))
        Spacer(Modifier.width(8.dp))
        Row { Text(title) }
    }
}
