package com.rigatoni534.pastaplayer

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rigatoni534.pastaplayer.integrations.CoolIntegrations
import com.rigatoni534.pastaplayer.integrations.discordContext
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import coil3.SingletonImageLoader
import com.rigatoni534.pastaplayer.update.Updater
import kotlinx.coroutines.launch

open class MainActivity : ComponentActivity() {
    companion object {
        /** The notification's (and Now Bar's) tap: open the full player. */
        const val ActionOpenPlayer = "com.rigatoni534.pastaplayer.OPEN_PLAYER"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Covers of songs played from another device (a sync group).
        SingletonImageLoader.setSafe { RemoteSongs.images(it) }
        enableEdgeToEdge()
        discordContext = applicationContext
        handleIntent(intent)
        val settingsFlow = SettingsRepository.flow(applicationContext)
        com.rigatoni534.pastaplayer.stats.ListeningStats.wake()
        setContent {
            val settings: AppSettings? by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
            val scope = rememberCoroutineScope()
            val current = settings ?: return@setContent

            val change: SettingsChange = { transform ->
                scope.launch { SettingsRepository.update(applicationContext, transform) }
            }

            Screen(current, change)
        }
    }

    /** What's in it. The TV app has another screen. */
    @Composable
    protected open fun Screen(settings: AppSettings, change: SettingsChange) = PastaPlayerApp(settings, change)

    override fun onStart() {
        super.onStart()
        // Look for new music and reconnect to the player each time the app comes to the front.
        MusicLibrary.refresh(this)
        PlayerController.connect(this)
        Sync.hold(this, "app")
        // Better Together: say hello to Pastaboard (which lists PastaPlayer there the first time),
        // and find out whether it's been allowed since we last looked.
        val app = applicationContext
        lifecycleScope.launch { if (SettingsRepository.current(app).coolNowPlaying) CoolIntegrations.hello(app) }
    }

    override fun onStop() {
        // Music keeps playing in the service; the app just stops listening to it.
        PlayerController.disconnect()
        Sync.release("app")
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
