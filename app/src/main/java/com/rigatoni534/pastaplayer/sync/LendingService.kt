package com.rigatoni534.pastaplayer.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps this device reachable while another one (the TV) is using its music. Android cuts off the
 * network of an app that's left the screen with nothing showing for itself, and the player's own
 * service isn't there if nothing has played here. So this shows a quiet notification for as long as
 * [Sync.lending] lasts.
 */
class LendingService : Service() {
    private val scope = MainScope()
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        makeChannel(this)
        val open = packageManager.getLaunchIntentForPackage(packageName)
        val notification = NotificationCompat.Builder(this, Channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Sharing your music")
            .setContentText("Another of your devices is using your library")
            .setContentIntent(open?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) })
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        if (runCatching { ServiceCompat.startForeground(this, Id, notification, type) }.isFailure) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (watching == null) watching = scope.launch {
            val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pastaplayer:sharing").apply { setReferenceCounted(false) }
            try {
                Sync.lending.collectLatest { on ->
                    while (on) {
                        awake.acquire(2 * 60_000L)
                        delay(60_000)
                    }
                    stopSelf()
                }
            } finally {
                awake.release()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val Channel = "lending"
        private const val Id = 7301

        /** While the app is on screen or only just left it: later Android refuses, and nothing happens. */
        fun start(context: Context) {
            if (Device.isTv) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, LendingService::class.java)) }
        }

        private fun makeChannel(context: Context) = context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(Channel, "Sharing your music", NotificationManager.IMPORTANCE_LOW))

        /** Whether the notification is there to be seen. Hidden, the service carries on just the same. */
        fun notificationShown(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            return manager.areNotificationsEnabled() && manager.getNotificationChannel(Channel)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        /** Android's own page for it: an app can't hide a service's notification itself, only the person can. */
        fun openNotificationSettings(context: Context) {
            makeChannel(context)
            val all = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            val page = Intent(if (all) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, Channel)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(page) }
        }
    }
}
