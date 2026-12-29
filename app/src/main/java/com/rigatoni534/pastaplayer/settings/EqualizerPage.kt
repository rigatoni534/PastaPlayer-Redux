@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.playback.Equalizer
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Settings → Equalizer. [onPhones] opens the one the phone itself has, where there is one. */
internal fun LazyListScope.equalizerPage(settings: AppSettings, onChange: SettingsChange, onPhones: (() -> Unit)?) {
    item {
        SwitchRow(GroupPosition.First, R.drawable.ms_equalizer, "Equalizer", "Shapes the sound of everything PastaPlayer plays on this device",
            settings.equalizer) { v -> onChange { it.copy(equalizer = v) } }
    }
    item {
        Group(GroupPosition.Middle) {
            EqualizerBoard(settings.equalizer, settings.eqGains) { gains ->
                // Moving something means wanting to hear it.
                onChange { it.copy(equalizer = true, eqGains = gains, eqOwn = if (Equalizer.Presets.any { p -> p.gains == gains }) it.eqOwn else gains) }
            }
        }
    }
    item {
        Group(GroupPosition.Last) {
            SettingTitle(R.drawable.ms_auto_awesome, "Presets")
            FlowRow(Modifier.padding(start = 34.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (settings.eqOwn?.let { listOf("Yours" to it) }.orEmpty() + Equalizer.Presets.map { it.name to it.gains }).forEach { (name, gains) ->
                    FilterChip(
                        selected = settings.equalizer && settings.eqGains == gains,
                        onClick = { onChange { it.copy(equalizer = true, eqGains = gains) } },
                        label = { Text(name) },
                    )
                }
            }
        }
    }
    if (onPhones != null) {
        item { SectionHeader("Something else") }
        item {
            Group(GroupPosition.Single, onClick = onPhones) {
                SettingTitle(R.drawable.ms_graphic_eq, "Your phone's equalizer")
                SettingSubtitle("Opens the one that came with your phone, if it has one. With both on, both change the sound.")
            }
        }
    }
}

/** The ten bands to drag up and down, in front of the curve they make together. */
@Composable
private fun EqualizerBoard(on: Boolean, gains: List<Float>, onGains: (List<Float>) -> Unit) {
    var live by remember(gains) { mutableStateOf(gains) }
    var held by remember { mutableIntStateOf(-1) }
    val c = MaterialTheme.colorScheme
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val shown: List<State<Float>> = List(Equalizer.Bands.size) { i ->
        animateFloatAsState(live[i], if (held == i) snap() else spring, label = "band$i")
    }
    val strength by animateFloatAsState(if (on) 1f else 0.38f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "eqOn")
    val done by rememberUpdatedState(onGains)

    fun move(band: Int, to: Float) {
        // Halves of a dB, and zero is easy to find.
        val step = ((to * 2).roundToInt() / 2f).coerceIn(-Equalizer.Most, Equalizer.Most).let { if (abs(it) < 0.6f) 0f else it }
        if (live[band] == step) return
        live = live.toMutableList().also { it[band] = step }
        Equalizer.use(true, live)
    }

    Box(Modifier.fillMaxWidth().height(248.dp)) {
        Canvas(Modifier.matchParentSize().padding(top = Labels, bottom = Labels)) {
            val pad = Handle.toPx()
            val column = size.width / Equalizer.Bands.size
            fun y(db: Float) = pad + (size.height - 2 * pad) * (Equalizer.Most - db) / (2 * Equalizer.Most)
            // The curve: from half an octave under the first band to half above the last.
            val all = shown.map { it.value }
            val curve = Path()
            val steps = 240
            for (i in 0..steps) {
                val x = size.width * i / steps
                val hz = 31.25f * 2f.pow(x / column - 0.5f)
                // Above 21 kHz there's nothing left to hear or to show.
                val at = y(Equalizer.response(all, hz.coerceAtMost(21_000f)).coerceIn(-Equalizer.Most, Equalizer.Most))
                if (i == 0) curve.moveTo(x, at) else curve.lineTo(x, at)
            }
            val under = Path().apply {
                addPath(curve)
                lineTo(size.width, y(0f))
                lineTo(0f, y(0f))
                close()
            }
            drawPath(under, c.primary.copy(alpha = 0.16f * strength))
            drawPath(curve, c.primary.copy(alpha = 0.55f * strength), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            all.forEachIndexed { i, db ->
                val x = column * (i + 0.5f)
                val thick = 8.dp.toPx()
                val round = CornerRadius(thick / 2)
                val zero = y(0f)
                val here = y(db)
                drawRoundRect(c.onSurface.copy(alpha = 0.1f), Offset(x - thick / 2, 0f), Size(thick, size.height), round)
                if (abs(here - zero) > 1f) drawRoundRect(c.primary.copy(alpha = strength), Offset(x - thick / 2, minOf(here, zero)), Size(thick, abs(here - zero)), round)
                // Material's handle, lying down; thinner while it's held.
                val tall = (if (held == i) 3.dp else 5.dp).toPx()
                val wide = minOf(24.dp.toPx(), column * 0.8f)
                drawRoundRect(if (on) c.primary else c.onSurfaceVariant.copy(alpha = 0.6f), Offset(x - wide / 2, here - tall / 2), Size(wide, tall), CornerRadius(tall / 2))
            }
        }
        Row(Modifier.matchParentSize()) {
            Equalizer.Bands.forEachIndexed { i, hz ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .semantics {
                            contentDescription = if (hz < 1_000) "$hz hertz" else "${hz / 1_000} kilohertz"
                            stateDescription = "${words(live[i])} decibels"
                            progressBarRangeInfo = ProgressBarRangeInfo(live[i], -Equalizer.Most..Equalizer.Most, (Equalizer.Most * 4).toInt() - 1)
                            setProgress { to -> move(i, to); done(live); true }
                        }
                        .pointerInput(i) {
                            // As tall as what's drawn: the labels are above and below it.
                            fun db(y: Float): Float {
                                val top = (Labels + Handle).toPx()
                                return Equalizer.Most - (y - top) / (size.height - 2 * top) * 2 * Equalizer.Most
                            }
                            detectTapGestures { at -> move(i, db(at.y)); done(live) }
                        }
                        .pointerInput(i) {
                            val scale = 2 * Equalizer.Most / (size.height - 2 * (Labels + Handle).toPx())
                            var at = 0f
                            detectVerticalDragGestures(
                                onDragStart = { at = live[i]; held = i },
                                onDragEnd = { held = -1; done(live) },
                                onDragCancel = { held = -1; done(live) },
                            ) { change, by ->
                                change.consume()
                                at = (at - by * scale).coerceIn(-Equalizer.Most, Equalizer.Most)
                                move(i, at)
                            }
                        },
                ) {
                    Text(words(live[i]), Modifier.align(Alignment.TopCenter), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                        color = if (on && live[i] != 0f) c.primary else c.onSurfaceVariant)
                    Text(if (hz < 1_000) "$hz" else "${hz / 1_000}k", Modifier.align(Alignment.BottomCenter), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        softWrap = false, color = c.onSurfaceVariant)
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("Boosting some of it turns the rest down, so nothing distorts", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall,
        color = c.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** Room for a line of text above and below the bands. */
private val Labels = 24.dp
private val Handle = 6.dp

private fun words(db: Float): String {
    val n = abs(db).let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
    return if (db > 0) "+$n" else if (db < 0) "−$n" else "0"
}
