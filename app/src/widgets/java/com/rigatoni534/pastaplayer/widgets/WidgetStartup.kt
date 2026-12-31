package com.rigatoni534.pastaplayer.widgets

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.BuildConfig
import com.rigatoni534.pastaplayer.MainActivity
import com.rigatoni534.pastaplayer.playback.PlaybackService
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.stats.ListeningStats
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Hooks the widgets up as the app's process starts, however it starts. A content provider only
 * because Android makes those first; it provides nothing.
 */
class WidgetStartup : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context?.applicationContext as? Application ?: return true
        // Their state has to be made before any screen is, not first by a widget in the background (see [ListeningStats.wake]).
        ListeningStats.wake()
        Playlists.get("")
        PlaybackService.watcher = { _, player -> watch(app, player) }
        Favorites.changed = WidgetHub::poke
        app.registerActivityLifecycleCallbacks(Screens(app))
        return true
    }

    /** Follows the player for as long as the service has it. */
    private fun watch(context: Context, player: Player): () -> Unit {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED,
                        Player.EVENT_MEDIA_METADATA_CHANGED,
                    )
                ) WidgetHub.poke(context)
            }
        }
        player.addListener(listener)
        return {
            player.removeListener(listener)
            if (WidgetHub.placed(context).isNotEmpty()) {
                // Where it had got to, while the player can still say.
                WidgetHub.snapshot(player)?.let { WidgetStore.save(context, it) }
                WidgetHub.poke(context)
            }
        }
    }

    private class Screens(private val app: Application) : Application.ActivityLifecycleCallbacks {
        private val scope = MainScope()

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (activity !is MainActivity || savedInstanceState != null) return
            bringBack(activity.intent)
            // Tapped again while the app's still there.
            (activity as MainActivity).addOnNewIntentListener(::bringBack)
            publishPreviews()
        }

        private fun bringBack(intent: Intent?) {
            if (intent?.getBooleanExtra(FromWidget, false) == true) scope.launch { WidgetPlayback.restorePaused(app) }
        }

        // Leaving the app: the theme, the playlists or what it's allowed to read may have changed.
        override fun onActivityStopped(activity: Activity) = WidgetHub.poke(app)

        /** The widget picker's pictures on Android 15 and later, drawn by the widgets themselves: once for each version. */
        private fun publishPreviews() {
            if (Build.VERSION.SDK_INT < 35) return
            val prefs = WidgetStore.prefs(app)
            if (prefs.getString("previews", null) == BuildConfig.VERSION_NAME) return
            scope.launch {
                val manager = GlanceAppWidgetManager(app)
                val done = Kind.entries.all { kind ->
                    runCatching { manager.setWidgetPreviews(kind.receiver.kotlin) == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS }
                        .onFailure { Log.w("Widgets", "No preview", it) }
                        .getOrDefault(false)
                }
                // Android only takes a couple an hour, so the rest get another go next time.
                if (done) prefs.edit().putString("previews", BuildConfig.VERSION_NAME).apply()
            }
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        /** On the intent a widget opens the app with. */
        const val FromWidget = "pastaplayer.fromWidget"
    }
}
