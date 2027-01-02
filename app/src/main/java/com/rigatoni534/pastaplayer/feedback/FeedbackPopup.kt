@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.feedback

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.more.openLink
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glass.glassBackground
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.update.UpdateNotice
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * What there is to say. Each has a form in .github/ISSUE_TEMPLATE, and [code] is its address for a phone to scan:
 * if [form] changes, that has to be made again.
 */
internal enum class Feedback(val label: String, val form: String, @param:DrawableRes val icon: Int, @param:DrawableRes val code: Int) {
    Bug("Report a bug", "bug.yml", R.drawable.ms_bug_report_fill, R.drawable.qr_bug),
    Feature("Request a feature", "feature.yml", R.drawable.ms_lightbulb_fill, R.drawable.qr_feature);

    val url get() = "https://github.com/rigatoni534/PastaPlayer-Redux/issues/new?template=$form"
}

/** How long the app's been open before it asks. */
internal const val FeedbackAfter = 5_000L

/** About twice a month. */
internal const val FeedbackEvery = 15L * 24 * 60 * 60 * 1000

/** How long until it's time to ask, if it was [last] asked then. A clock that was set back doesn't put it off for longer. */
internal fun feedbackIn(last: Long, now: Long): Long = if (last == 0L || last > now) 0L else (last + FeedbackEvery - now).coerceAtLeast(0L)

/**
 * Asks now and then, on every device, how the user likes PastaPlayer, and where to say so if something's wrong or missing.
 * Not the first time the app's used: [inUse] says whether it was set up already when it was opened.
 */
@Composable
fun FeedbackPopup(settings: AppSettings, change: SettingsChange, inUse: Boolean) {
    val before = rememberSaveable { inUse }
    var open by rememberSaveable { mutableStateOf(false) }
    // An update goes first.
    val updating = UpdateNotice.release != null && (!UpdateNotice.dismissed || UpdateNotice.progress != null)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(settings.feedback, settings.feedbackAskedAt, updating) {
        if (!before || !settings.feedback || updating) return@LaunchedEffect
        // On a PC the app can stay open for weeks.
        delay(maxOf(FeedbackAfter, feedbackIn(settings.feedbackAskedAt, System.currentTimeMillis())))
        // Only with someone there to see it: a PC's window may well be closed to the tray.
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        open = true
        change { it.copy(feedbackAskedAt = System.currentTimeMillis()) }
    }
    if (open && !updating) FeedbackDialog(
        Device.isTv,
        onNever = {
            open = false
            change { it.copy(feedback = false) }
        },
    ) { open = false }
}

/** On a [tv], where there's seldom a browser, the chips show a code to scan instead. */
@Composable
internal fun FeedbackDialog(tv: Boolean, onNever: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (tv) null else { {
            val shape = MaterialShapes.Cookie9Sided.toShape()
            Box(Modifier.size(64.dp).clip(shape).glassBackground(c.primaryContainer, shape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ms_favorite_fill), null, tint = c.onPrimaryContainer, modifier = Modifier.size(32.dp))
            }
        } },
        title = { Text("Enjoying PastaPlayer?", style = MaterialTheme.typography.headlineSmallEmphasized) },
        text = {
            if (tv) ToScan() else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(Words)
                // Chips bring their own room above and below, except glass ones.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(if (glassActive()) 10.dp else 0.dp)) {
                    for (f in Feedback.entries) Chip(f, selected = true) { openLink(context, f.url) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = onNever) { Text("Don't ask again") } },
    )
}

private const val Words = "If you have any issues or feature requests, please speak up! It can make PastaPlayer better for everyone."

@Composable
private fun Chip(f: Feedback, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = FilterChip(
    selected = selected, onClick = onClick, label = { Text(f.label) }, modifier = modifier,
    leadingIcon = { Icon(painterResource(f.icon), null, Modifier.size(18.dp)) },
)

/** The chips, and the code of whichever the remote's on. */
@Composable
private fun ToScan() {
    var shown by remember { mutableStateOf(Feedback.Bug) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$Words Pick one and scan the code with your phone.", Modifier.padding(bottom = 8.dp))
            for (f in Feedback.entries) Chip(
                f, selected = shown == f,
                (if (f == Feedback.Bug) Modifier.focusRequester(first) else Modifier).onFocusChanged { if (it.isFocused) shown = f },
            ) { shown = f }
        }
        // Black on white whatever the colours are, with room around it, or phones can't read it.
        Image(painterResource(shown.code), "Code to scan: ${shown.label}", Modifier.background(Color.White, rounded(20.dp)).padding(18.dp).size(148.dp))
    }
}
