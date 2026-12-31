@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.CompositionLocalProvider
import com.rigatoni534.pastaplayer.ui.glass.NoIcon
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.ui.glass.LargeFlexibleTopAppBar

/**
 * A tab's page: a large flexible title bar over a list that scrolls clear of the bottom bar.
 * With no [content] it's a blank page, ready to be filled in.
 */
@Composable
fun TabPage(
    title: String,
    subtitle: String? = null,
    navigationIcon: @Composable () -> Unit = NoIcon,
    actions: @Composable RowScope.() -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    /** See-through page and title bar, for a page with its own background (Home's shapes). */
    transparent: Boolean = false,
    /** What the page is about (an album's cover, say): above the list, or next to it in a wide window. */
    about: (@Composable () -> Unit)? = null,
    /** Off for a page that brings its rows in itself. */
    stagger: Boolean = true,
    content: LazyListScope.() -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = if (transparent) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                subtitle = subtitle?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                navigationIcon = navigationIcon,
                actions = actions,
                colors = if (transparent) TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent) else TopAppBarDefaults.topAppBarColors(),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        CompositionLocalProvider(LocalListEntrance provides if (stagger) rememberEntrance() else null) {
        val sides = LocalPageSides.current
        val top = padding.calculateTopPadding() + 8.dp
        val bottom = 24.dp + LocalBottomBarSpace.current
        if (about != null && LocalWide.current) {
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(start = sides.start, top = top, bottom = bottom)
                        .width(340.dp),
                ) { about() }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    state = listState,
                    contentPadding = PaddingValues(start = 28.dp, end = sides.end, top = top, bottom = bottom),
                    content = content,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = sides.start, end = sides.end, top = top, bottom = bottom),
            ) {
                if (about != null) item { about() }
                content()
            }
        }
        }
    }
}
