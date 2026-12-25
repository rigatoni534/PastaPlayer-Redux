package com.rigatoni534.pastaplayer

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.playback.Volume
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.Slider
import kotlin.math.roundToInt

/**
 * How loud PastaPlayer is: drag it, scroll over it, or click the speaker to mute. [small] is for the
 * mini player.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun VolumeBar(modifier: Modifier = Modifier, small: Boolean = false) {
    val level = Volume.level
    val c = MaterialTheme.colorScheme
    Row(
        modifier.onPointerEvent(PointerEventType.Scroll) { e ->
            val by = e.changes.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
            if (by != 0f) Volume.set(Volume.level - 0.04f * by.coerceIn(-2f, 2f))
            e.changes.forEach { it.consume() }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = Volume::toggleMute, modifier = Modifier.size(if (small) 40.dp else 44.dp)) {
            Icon(
                painterResource(if (level <= 0f) R.drawable.ms_volume_off else if (level < 0.5f) R.drawable.ms_volume_down else R.drawable.ms_volume_up),
                if (level <= 0f) "Unmute" else "Mute",
            )
        }
        Slider(
            value = level, onValueChange = { Volume.set(it, keep = false) }, onValueChangeFinished = Volume::keep,
            modifier = (if (small) Modifier.width(116.dp) else Modifier.weight(1f)).semantics { contentDescription = "Volume" },
        )
        if (!small) Text(
            "${(level * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant,
            textAlign = TextAlign.End, modifier = Modifier.width(44.dp),
        )
    }
}
