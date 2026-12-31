package com.rigatoni534.pastaplayer.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.stats.listeningTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

class StatsReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget get() = StatsWidget()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NewDay) return super.onReceive(context, intent)
        val going = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetHub.refresh(context)
            } finally {
                going.finish()
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        context.getSystemService(AlarmManager::class.java).cancel(newDay(context))
    }

    companion object {
        private const val NewDay = "com.rigatoni534.pastaplayer.WIDGET_NEW_DAY"

        private fun newDay(context: Context) = PendingIntent.getBroadcast(
            context, 0, Intent(context, StatsReceiver::class.java).setAction(NewDay),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /**
         * Has "today" start again after midnight. It doesn't wake the phone: it comes the next time
         * the phone's up anyway.
         */
        fun atMidnight(context: Context) {
            val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, midnight + 1_000, newDay(context))
        }
    }
}

/** How long was listened today and this week, and the top song. */
internal class StatsWidget : PastaWidget(Kind.Stats, DpSize(250.dp, 180.dp)) {
    @Composable
    override fun Content(model: Model) {
        val stats = model.stats ?: return NothingPlaying()
        val context = LocalContext.current
        val size = LocalSize.current
        val tall = size.height >= 130.dp
        Frame(GlanceModifier.clickable(openApp(context, player = false))) {
            Column(GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = if (tall) 12.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (tall) Line(context.getString(R.string.widget_listened), 13, GlanceModifier.padding(bottom = 4.dp), soft = true)
                Row(GlanceModifier.fillMaxWidth()) {
                    Time(context.getString(R.string.widget_today), stats.todayMs, GlanceModifier.defaultWeight())
                    Time(context.getString(R.string.widget_week), stats.weekMs, GlanceModifier.defaultWeight())
                }
                if (tall && stats.topTitle != null) {
                    Spacer(GlanceModifier.defaultWeight())
                    Line(context.getString(R.string.widget_top), 12, GlanceModifier.padding(bottom = 4.dp), soft = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Cover(stats.topArt?.let(model.thumbs::get), 40.dp)
                        Column(GlanceModifier.padding(start = 10.dp)) {
                            Line(stats.topTitle, 14, strong = true)
                            Line(stats.topArtist.orEmpty(), 12, soft = true)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Time(label: String, ms: Long, modifier: GlanceModifier) {
        Column(modifier) {
            Line(listeningTime(ms), 20, strong = true)
            Line(label, 12, soft = true)
        }
    }
}
