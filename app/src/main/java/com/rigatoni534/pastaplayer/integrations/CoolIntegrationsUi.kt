@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.integrations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.settings.Group
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.settings.SettingSubtitle
import com.rigatoni534.pastaplayer.settings.SettingTitle
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.glassColor
import com.rigatoni534.pastaplayer.ui.glassPane

/** "Not now" on Home's card hides it until PastaPlayer is opened again. */
object PastaboardCard {
    var dismissed by mutableStateOf(false)
}

/** Home's nudge when Pastaboard is waiting for the user to allow PastaPlayer (or they turned it off). */
@Composable
fun PastaboardAllowCard(status: CoolIntegrations.HostStatus, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    Surface(
        modifier = modifier.fillMaxWidth().glassPane(RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        color = glassColor(c.secondaryContainer),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ms_keyboard), null, Modifier.size(24.dp), tint = c.onPrimary) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).padding(top = 2.dp)) {
                    Text(
                        if (status.status == CoolIntegrations.StatusBlocked) "PastaPlayer is off in Pastaboard" else "Match your keyboard to your music",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Allow PastaPlayer in ${CoolIntegrations.displayName(status)} to match your keyboard to your music " +
                            "and share songs from it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                IconButton(onClick = { PastaboardCard.dismissed = true }) {
                    Icon(painterResource(R.drawable.ms_close), "Not now", Modifier.size(20.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { PastaboardCard.dismissed = true }) { Text("Not now") }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = { CoolIntegrations.manage(context, status.host) }) { Text("Allow in Pastaboard") }
            }
        }
    }
}

private fun statusText(s: CoolIntegrations.HostStatus): String = when (s.status) {
    CoolIntegrations.StatusAllowed -> "Allowed. PastaPlayer tells it what's playing."
    CoolIntegrations.StatusPending -> "Waiting for you to allow PastaPlayer. Until then, nothing PastaPlayer sends is used."
    CoolIntegrations.StatusBlocked -> "PastaPlayer is turned off in Pastaboard. Nothing it sends is used."
    CoolIntegrations.StatusUnreachable -> "It's installed, but didn't answer. It may be updating; try again in a moment."
    else -> "Something went wrong talking to it" + (s.error?.let { ": $it" } ?: ".")
}

/**
 * The state of things under the switch: off, looking, not installed, or each Pastaboard with what
 * it said, what it has on for PastaPlayer, and a button to allow PastaPlayer when it's waiting.
 */
@Composable
internal fun PastaboardStatus(enabled: Boolean) {
    val context = LocalContext.current
    // Ask again whenever the page opens (say, after coming back from allowing it in Pastaboard).
    LaunchedEffect(enabled) { if (enabled) CoolIntegrations.hello(context) }
    val hosts = CoolIntegrations.hosts
    when {
        !enabled -> Group(GroupPosition.Last) {
            SettingTitle(R.drawable.ms_keyboard, "Not sharing")
            SettingSubtitle("Pastaboard gets nothing from PastaPlayer, and your keyboard keeps its own colors.")
        }
        !CoolIntegrations.checked -> Group(GroupPosition.Last) {
            SettingTitle(R.drawable.ms_keyboard, "Looking for Pastaboard…")
        }
        hosts.isEmpty() -> Group(GroupPosition.Last) {
            SettingTitle(R.drawable.ms_keyboard, "Pastaboard isn't installed")
            SettingSubtitle("This works with Pastaboard Experimental, newer than v26. Install it and it'll show up here.")
        }
        else -> hosts.forEachIndexed { i, s ->
            Spacer(Modifier.height(2.dp))
            Group(if (i == hosts.lastIndex) GroupPosition.Last else GroupPosition.Middle) {
                SettingTitle(R.drawable.ms_keyboard, CoolIntegrations.displayName(s))
                SettingSubtitle(statusText(s))
                if (s.allowed) {
                    Row(Modifier.padding(start = 34.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FeaturePill("Song colors", s.songColors)
                        FeaturePill("Share Song", s.shareSong)
                    }
                }
                if (s.needsAllowing) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                        FilledTonalButton(onClick = { CoolIntegrations.manage(context, s.host) }) { Text("Allow in Pastaboard") }
                    }
                }
            }
        }
    }
}

/** On or off, for a Pastaboard feature as it is for PastaPlayer. */
@Composable
private fun FeaturePill(label: String, on: Boolean) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) c.primaryContainer else c.surfaceContainerHighest)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            "$label: ${if (on) "on" else "off"}",
            style = MaterialTheme.typography.labelLarge,
            color = if (on) c.onPrimaryContainer else c.onSurfaceVariant,
        )
    }
}

/** Raw replies, for checking the connection works (and for bug reports). */
@Composable
internal fun PastaboardDetails(enabled: Boolean) {
    val context = LocalContext.current
    Group(GroupPosition.Single) {
        SettingTitle(R.drawable.ms_code, "What Pastaboard said")
        val lines = if (CoolIntegrations.hosts.isEmpty()) {
            listOf("No app answers ${CoolIntegrations.ActionHost}")
        } else CoolIntegrations.hosts.flatMap { s ->
            listOfNotNull(
                s.host.packageName,
                "  status: ${s.status}",
                s.version?.let { "  host_version: $it" },
                s.features.takeIf { it.isNotEmpty() }?.let { "  features: ${it.joinToString()}" },
                "  song_colors: ${s.songColors} · share_song: ${s.shareSong}",
                s.error?.let { "  error: $it" },
            )
        }
        Text(
            lines.joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 34.dp, top = 6.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { CoolIntegrations.helloLater(context) }, enabled = enabled) { Text("Check again") }
        }
    }
}
