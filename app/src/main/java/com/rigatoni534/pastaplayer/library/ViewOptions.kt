@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.settings.LibraryDensity
import com.rigatoni534.pastaplayer.settings.LibraryView
import com.rigatoni534.pastaplayer.settings.RowPart
import com.rigatoni534.pastaplayer.settings.SwipeAction
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet

/** The library's quick view menu: how it looks and what swiping does, changed with the list right there behind it. */
@Composable
internal fun ViewOptions(grid: Boolean, onGrid: (Boolean) -> Unit, onEditLayout: (() -> Unit)?, onDismiss: () -> Unit) {
    val host = LocalLibrary.current
    val settings = host.settings
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("View", style = MaterialTheme.typography.headlineSmallEmphasized)
            Choices("Show as", LibraryView.entries, { (it == LibraryView.Grid) == grid }, { it.label }) { onGrid(it == LibraryView.Grid) }
            if (grid) Choices("Columns", listOf(0, 2, 3, 4, 5, 6), { it == settings.libraryColumns }, { if (it == 0) "Auto" else "$it" }) { n ->
                host.change { it.copy(libraryColumns = n) }
            }
            Choices("Spacing", LibraryDensity.entries, { it == settings.libraryDensity }, { it.label }) { d -> host.change { it.copy(libraryDensity = d) } }
            Choices("Song rows show", RowPart.entries, { it in settings.rowShows }, { it.label }) { part ->
                host.change { it.copy(rowShows = if (part in it.rowShows) it.rowShows - part else it.rowShows + part) }
            }
            Choices("Swipe a song right", SwipeAction.entries, { it == settings.swipeRight }, { it.label }) { a -> host.change { it.copy(swipeRight = a) } }
            Choices("Swipe a song left", SwipeAction.entries, { it == settings.swipeLeft }, { it.label }) { a -> host.change { it.copy(swipeLeft = a) } }
            Spacer(Modifier.height(20.dp))
            if (onEditLayout != null) FilledTonalButton(onClick = onEditLayout, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(painterResource(R.drawable.ms_edit), null)
                Spacer(Modifier.width(8.dp))
                Text("Edit layout")
            }
        }
    }
}

@Composable
private fun <T> Choices(title: String, all: List<T>, picked: (T) -> Boolean, label: (T) -> String, onPick: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (choice in all) FilterChip(selected = picked(choice), onClick = { onPick(choice) }, label = { Text(label(choice)) })
    }
}
