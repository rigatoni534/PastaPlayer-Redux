@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.update

import com.rigatoni534.pastaplayer.ui.glass.glassBackground

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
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
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import com.rigatoni534.pastaplayer.ui.glass.Surface
import androidx.compose.material3.Text
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope

private sealed interface CheckState {
    data object Idle : CheckState
    data object Checking : CheckState
    data object UpToDate : CheckState
    data class Failed(val message: String) : CheckState
}

/** Settings → Updates: check for a newer release (website first, then GitHub) and install it in a couple of taps. */
@Composable
fun UpdateCard(appVersion: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var check by remember { mutableStateOf<CheckState>(CheckState.Idle) }
    val release = UpdateNotice.release
    val downloading = UpdateNotice.progress

    fun runCheck() {
        check = CheckState.Checking
        scope.launch {
            check = when (UpdateNotice.checkNow(appVersion)) {
                null -> CheckState.Failed("Couldn't check for updates. Check your connection.")
                true -> CheckState.Idle
                false -> CheckState.UpToDate
            }
        }
    }

    Surface(shape = RoundedCornerShape(24.dp), color = com.rigatoni534.pastaplayer.ui.glassColor(MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth().then(with(com.rigatoni534.pastaplayer.ui.LiquidGlassShapes) { Modifier.glass(RoundedCornerShape(24.dp)) })) {
        Column(Modifier.padding(20.dp)) {
            val error = UpdateNotice.error ?: (check as? CheckState.Failed)?.message
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ms_download), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Updates", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            downloading != null && release != null -> "Downloading ${release.version}… ${(downloading * 100).toInt()}%"
                            error != null -> error
                            release != null -> "Version ${release.version} is available"
                            check == CheckState.Checking -> "Checking for updates…"
                            check == CheckState.UpToDate -> "You're up to date ($appVersion)"
                            else -> "You're on $appVersion"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (check == CheckState.Checking) LoadingIndicator(Modifier.size(32.dp))
            }
            when {
                downloading != null -> {
                    Spacer(Modifier.height(12.dp))
                    LinearWavyProgressIndicator(progress = { downloading }, modifier = Modifier.fillMaxWidth())
                }
                release != null -> {
                    val notes = plainNotes(release.notes)
                    if (notes.isNotBlank()) {
                        Text(
                            notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { UpdateNotice.install(context, release) }) { Text("Update to ${release.version}") }
                        TextButton(onClick = { openPage(context, release.pageUrl) }) { Text("Details") }
                    }
                }
                else -> Row(Modifier.padding(top = 12.dp)) {
                    FilledTonalButton(onClick = ::runCheck, enabled = check != CheckState.Checking) { Text("Check for updates") }
                }
            }
        }
    }
}

private fun openPage(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Release notes (Markdown) as a few lines of plain text. */
private fun plainNotes(markdown: String): String =
    markdown.lines()
        .map { it.trim().removePrefix("#").removePrefix("#").removePrefix("#").trim().removePrefix("- ").removePrefix("* ").replace("**", "") }
        .filter { it.isNotBlank() }
        .take(6)
        .joinToString("\n")

/**
 * The update check that runs every time the app opens, plus the download / install shared by the
 * pop-up and the Updates card (so a download keeps going if you leave the screen).
 */
object UpdateNotice {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** A newer release, if there is one. */
    var release by mutableStateOf<Release?>(null)
        private set
    /** "Later" was tapped; the pop-up comes back next time the app opens. */
    var dismissed by mutableStateOf(false)
    /** Download progress 0..1 while an update downloads. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var lastCheck = 0L
    /** Waiting on "Allow installs from PastaPlayer"; picks up again when you come back. */
    private var wantsInstall = false

    /** Called whenever the app comes to the front. */
    fun onAppOpened(context: Context, appVersion: String) {
        dismissed = false
        val pending = release
        if (wantsInstall && pending != null && Updater.canInstall(context)) install(context, pending)
        // Don't check again if we just did (GitHub's API, the backup, limits how often you can).
        if (System.currentTimeMillis() - lastCheck < 2 * 60_000) return
        scope.launch { checkNow(appVersion) }
    }

    /** Returns true if an update is available, false if up to date, null if the check failed. */
    suspend fun checkNow(appVersion: String): Boolean? {
        lastCheck = System.currentTimeMillis()
        val latest = runCatching { Updater.latest() }.getOrElse { return null }
        release = latest?.takeIf { Updater.isNewer(it, appVersion) }
        return release != null
    }

    fun install(context: Context, release: Release) {
        val app = context.applicationContext
        wantsInstall = false
        error = null
        if (release.apkUrl == null) {
            openPage(context, release.pageUrl)
            return
        }
        if (!Updater.canInstall(app)) {
            wantsInstall = true
            Toast.makeText(app, "Allow PastaPlayer to install updates, then come back", Toast.LENGTH_LONG).show()
            Updater.openInstallPermission(app)
            return
        }
        if (progress != null) return
        progress = 0f
        scope.launch {
            runCatching { Updater.download(app, release) { p -> scope.launch { progress = p } } }
                .onSuccess { apk ->
                    runCatching { Updater.install(app, apk) }.onFailure { error = "Couldn't start the installer: ${it.message}" }
                }
                .onFailure { error = "Download failed: ${it.message}" }
            progress = null
        }
    }
}

/** Pops up whenever the app opens and a newer version is out: install it right there. */
@Composable
fun UpdatePopup() {
    val context = LocalContext.current
    val release = UpdateNotice.release ?: return
    val downloading = UpdateNotice.progress
    if (UpdateNotice.dismissed && downloading == null) return
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (downloading == null) UpdateNotice.dismissed = true },
        icon = {
            Box(
                Modifier.size(64.dp).clip(MaterialShapes.Cookie9Sided.toShape()).glassBackground(colors.primaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ms_download), null, tint = colors.onPrimaryContainer, modifier = Modifier.size(32.dp))
            }
        },
        title = { Text("Update available", style = MaterialTheme.typography.headlineSmallEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Version ${release.version} is ready to install.",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primary,
                )
                val notes = plainNotes(release.notes)
                if (notes.isNotBlank()) Text(notes, style = MaterialTheme.typography.bodyMedium, maxLines = 8)
                if (downloading != null) {
                    LinearWavyProgressIndicator(progress = { downloading }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
                UpdateNotice.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error) }
            }
        },
        confirmButton = {
            Button(onClick = { UpdateNotice.install(context, release) }, enabled = downloading == null) {
                Text(if (downloading != null) "Downloading… ${(downloading * 100).toInt()}%" else "Install")
            }
        },
        dismissButton = {
            if (downloading == null) TextButton(onClick = { UpdateNotice.dismissed = true }) { Text("Later") }
        },
    )
}
