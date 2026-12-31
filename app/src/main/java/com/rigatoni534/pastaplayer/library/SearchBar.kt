package com.rigatoni534.pastaplayer.library

import com.rigatoni534.pastaplayer.ui.appears
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.rounded

/** Asks the Library to put the cursor in its search bar (Ctrl+F or / on a PC). */
object LibrarySearch {
    /** What to search for ("" leaves what's there), until the Library has taken it. Compose state. */
    var asked by mutableStateOf<String?>(null)
        private set

    fun ask(text: String = "") { asked = text }

    fun taken() { asked = null }
}

/** What was searched for lately, newest first. */
internal object Recents {
    var all by mutableStateOf<List<String>>(emptyList())
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("search", Context.MODE_PRIVATE)

    fun load(context: Context) {
        all = prefs(context).getString("recent", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    }

    private fun keep(context: Context, new: List<String>) {
        all = new
        prefs(context).edit().putString("recent", new.joinToString("\n")).apply()
    }

    fun add(context: Context, query: String) = keep(context, addRecent(all, query))

    fun clear(context: Context) = keep(context, emptyList())
}

/**
 * The library's search bar: a wide, flat box, very dark in dark themes, with a thin outline that's a
 * little lighter and the words on the left. Light themes and glass get it just as flat.
 */
@Composable
internal fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    onFocus: () -> Unit,
    onSearch: () -> Unit,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
    hint: String = "Search your library",
) {
    val c = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val manager = LocalFocusManager.current
    // Told by the words on it: in glass mode the surface itself is see-through.
    val dark = c.onSurface.luminance() > 0.5f
    val fill = when {
        glassActive() -> c.surfaceContainerLowest.copy(alpha = 0.55f)
        dark -> lerp(c.surfaceContainerLowest, c.scrim, 0.35f)
        else -> c.surfaceContainerLowest
    }
    val line by animateColorAsState(if (focused) c.primary else c.outlineVariant, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "searchLine")
    val shape = rounded(16.dp)
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
        singleLine = true,
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            onSearch()
            manager.clearFocus()
        }),
        decorationBox = { field ->
            Row(
                Modifier.height(60.dp).clip(shape).background(fill).border(1.dp, line, shape).padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }, modifier = Modifier.appears(rise = 0.dp)) { Icon(painterResource(R.drawable.ms_close), "Clear search", tint = c.onSurfaceVariant) }
            }
        },
    )
}

/** Reads the recent searches once. */
@Composable
internal fun rememberRecents(): List<String> {
    val context = LocalContext.current
    remember { Recents.load(context) }
    return Recents.all
}
