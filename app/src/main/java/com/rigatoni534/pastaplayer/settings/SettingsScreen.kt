@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.settings

import com.rigatoni534.pastaplayer.ui.travelAt
import com.rigatoni534.pastaplayer.ui.LocalMotion
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.library.SearchBar
import com.rigatoni534.pastaplayer.setup.SetupRequests
import com.rigatoni534.pastaplayer.ui.LocalBottomBarSpace
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.PageSides
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.glass.LargeFlexibleTopAppBar
import com.rigatoni534.pastaplayer.ui.screenSlide

typealias SettingsChange = ((AppSettings) -> AppSettings) -> Unit

/** Each category gets its own Material shape. */
internal fun PageId.shape(): RoundedPolygon = when (this) {
    PageId.Look -> MaterialShapes.Cookie9Sided
    PageId.Presets -> MaterialShapes.Sunny
    PageId.Glass -> MaterialShapes.Clover4Leaf
    PageId.Layouts -> MaterialShapes.Cookie4Sided
    PageId.Snow -> MaterialShapes.SoftBurst
    PageId.Player -> MaterialShapes.Cookie6Sided
    PageId.Lyrics -> MaterialShapes.Puffy
    PageId.Library -> MaterialShapes.Cookie12Sided
    PageId.Sound -> MaterialShapes.Flower
    PageId.Devices -> MaterialShapes.Clover8Leaf
    PageId.Connections -> MaterialShapes.Pentagon
    PageId.Notifications -> MaterialShapes.Cookie7Sided
    PageId.About -> MaterialShapes.Gem
}

/**
 * Settings: a home page of categories with a search, each opening its own page with a springy slide.
 * What's on the pages is in the [Catalog], which the TV draws too.
 */
@Composable
fun SettingsScreen(settings: AppSettings, onChange: SettingsChange) {
    var pageName by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    // The item a search result asked for, to scroll to and pick out.
    var found by rememberSaveable { mutableStateOf<String?>(null) }
    // An editor or a sheet that's open, by its item's id.
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val here = hereNow()
    val page = PageId.entries.firstOrNull { it.name == pageName }
    val motion = MaterialTheme.motionScheme
    val level = LocalMotion.current
    val context = LocalContext.current
    // PCs have no equalizer of their own to open.
    val onPhones: (() -> Unit)? = if (Device.isPc) null else ({ openPhonesEqualizer(context) })

    fun open(id: String) {
        if (id == "about.setup") SetupRequests.again() else opened = id
    }

    fun show(p: PageId, item: String? = null) {
        found = item
        pageName = p.name
    }

    @Composable
    fun Page(p: PageId, onBack: (() -> Unit)?) {
        SettingsPageScaffold(p.title, onBack, found, onFoundShown = { found = null }) {
            settingsItems(p, settings, onChange, here, ::open, onPhones)
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Wide windows have room for both: the categories on the left, the picked one on the right.
        if (LocalWide.current) {
            val sides = LocalPageSides.current
            val shown = page ?: PageId.Look
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(sides.start + 380.dp)) {
                    CompositionLocalProvider(LocalPageSides provides PageSides(sides.start, 14.dp)) {
                        SettingsHome(settings, here, query, { query = it }, shown, ::show)
                    }
                }
                CompositionLocalProvider(LocalPageSides provides PageSides(14.dp, sides.end)) {
                    AnimatedContent(
                        shown,
                        Modifier.weight(1f),
                        transitionSpec = {
                            val down = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (slideInVertically(motion.defaultSpatialSpec()) { (it / 10 * travelAt(level)).toInt() * down } + fadeIn(motion.defaultEffectsSpec()))
                                .togetherWith(fadeOut(motion.fastEffectsSpec()))
                        },
                        label = "settingsPane",
                    ) { p -> Page(p, onBack = null) }
                }
            }
        } else {
            // Predictive back: swiping back shows the settings home underneath.
            PredictiveBackHost(
                current = page,
                backTarget = null,
                enabled = page != null,
                onBack = { pageName = null },
                label = "settingsPage",
                transitionSpec = {
                    val forward = targetState != null
                    with(SmartMotion) { smartTransform(forward, motion) } ?: screenSlide(forward, motion, level)
                },
            ) { p ->
                if (p == null) {
                    SettingsHome(settings, here, query, { query = it }) { picked, item ->
                        SmartMotion.open()
                        show(picked, item)
                    }
                } else Page(p, onBack = { pageName = null })
            }
        }
        opened?.let { SettingsOverlay(it, settings, onChange) { opened = null } }
    }
}

/** The categories, or what the search finds. [shown] is the page that's open next to them, in a wide window. */
@Composable
private fun SettingsHome(
    settings: AppSettings,
    here: Here,
    query: String,
    onQuery: (String) -> Unit,
    shown: PageId? = null,
    onOpen: (PageId, String?) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val focus = remember { FocusRequester() }
    BackHandler(enabled = query.isNotEmpty()) { onQuery("") }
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
            item(key = "search") {
                SearchBar(query, onQuery, onFocus = {}, onSearch = {}, focus = focus, modifier = Modifier.padding(bottom = 4.dp), hint = "Search settings")
            }
            if (query.isNotBlank()) {
                searchResults(findSettings(query, settings, here), query) { onOpen(it.page, it.item.id) }
            } else {
                var index = 0
                pagesFor(settings, here).groupBy { it.group }.forEach { (group, pages) ->
                    item(key = "group:${group.name}") { SectionHeader(group.title) }
                    pages.forEachIndexed { i, p ->
                        val mine = index++
                        item(key = p.name) {
                            CategoryRow(
                                position = positionIn(i, pages.size),
                                icon = p.icon,
                                shape = p.shape(),
                                title = p.title,
                                summary = p.summary,
                                index = mine,
                                selected = p == shown,
                            ) { onOpen(p, null) }
                        }
                    }
                }
            }
        }
    }
}

/** Where the [i]th of [count] rows that go together is. */
internal fun positionIn(i: Int, count: Int): GroupPosition = when {
    count == 1 -> GroupPosition.Single
    i == 0 -> GroupPosition.First
    i == count - 1 -> GroupPosition.Last
    else -> GroupPosition.Middle
}
