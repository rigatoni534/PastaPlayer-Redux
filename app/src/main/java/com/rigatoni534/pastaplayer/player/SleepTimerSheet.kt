@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.player

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.playback.SleepTimer
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.glass.ToggleButton
import kotlinx.coroutines.delay

/** What the timer was set to, to show which choice is on. */
private var picked by mutableStateOf<Int?>(null)

/** Milliseconds until the timer pauses the music, counting down once a second; null when none is set. */
@Composable
private fun rememberTimeLeft(): Long? {
    val endsAt = SleepTimer.endsAt
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(endsAt) {
        while (endsAt != null) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    return endsAt?.let { (it - now).coerceAtLeast(0) }
}

/** A little moon between the times under the seek bar; while a timer's set it counts down. */
@Composable
internal fun SleepTimerChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val left = rememberTimeLeft()
    val on = left != null || SleepTimer.endOfSong
    val color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.clip(CircleShape).clickable(onClickLabel = "Sleep timer", onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ms_bedtime), "Sleep timer", Modifier.size(18.dp), tint = color)
        if (on) {
            Spacer(Modifier.width(6.dp))
            val s = (left ?: 0) / 1000
            Text(
                if (left == null) "End of song" else if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60),
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
    }
}

@Composable
internal fun SleepTimerSheet(onDismiss: () -> Unit) {
    val left = rememberTimeLeft()
    val endOfSong = SleepTimer.endOfSong
    if (left == null && !endOfSong) picked = null
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Sleep timer", style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                when {
                    endOfSong -> "Pausing when this song ends"
                    left != null -> "Pausing in ${if (left >= 60_000) "${(left + 59_999) / 60_000} min" else "${left / 1000} s"}"
                    else -> "The music fades out and pauses"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            // Two rows of connected buttons.
            val choices = listOf<Pair<String, Int?>>("15 min" to 15, "30 min" to 30, "1 hour" to 60, "End of song" to null)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        row.forEachIndexed { i, (label, minutes) ->
                            ToggleButton(
                                checked = if (minutes == null) endOfSong else left != null && picked == minutes,
                                onCheckedChange = { on ->
                                    when {
                                        !on -> SleepTimer.cancel()
                                        minutes == null -> SleepTimer.atEndOfSong()
                                        else -> {
                                            picked = minutes
                                            SleepTimer.start(minutes)
                                        }
                                    }
                                },
                                enabled = SleepTimer.available,
                                modifier = Modifier.weight(1f),
                                shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                }
            }
            if (left != null || endOfSong) TextButton(onClick = { SleepTimer.cancel() }, modifier = Modifier.padding(top = 10.dp)) { Text("Turn off") }
        }
    }
}
