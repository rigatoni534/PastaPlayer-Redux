@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.settings

import com.rigatoni534.pastaplayer.ui.popWhen
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.Slider
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.glass.ToggleButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import kotlin.math.roundToInt

/* The kinds of row the phone and the PC draw the settings with. */

@Composable
private fun About(text: String) {
    if (text.isNotEmpty()) SettingSubtitle(text)
}

/** A switch row that can be greyed out while the setting it depends on is off. */
@Composable
internal fun ToggleRow(
    position: GroupPosition,
    enabled: Boolean,
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    confirm: Confirm? = null,
    onChange: (Boolean) -> Unit,
) {
    var ask by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val flip: (Boolean) -> Unit = { on ->
        haptics.tap()
        if (on && confirm != null) ask = true else onChange(on)
    }
    Group(position = position, onClick = if (enabled) ({ flip(!checked) }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).alpha(if (enabled) 1f else 0.5f)) {
                SettingTitle(icon, title)
                About(subtitle)
            }
            Spacer(Modifier.width(12.dp))
            ExpressiveSwitch(checked, flip.takeIf { enabled }, enabled)
        }
    }
    if (ask && confirm != null) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(confirm.title) },
        text = { Text(confirm.text) },
        confirmButton = {
            TextButton(onClick = {
                ask = false
                onChange(true)
            }) { Text(confirm.yes) }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
    )
}

/**
 * A slider row that saves when you let go, with its value shown on the right. It ticks under the
 * finger at each step, and [preview] follows it while it moves.
 */
@Composable
internal fun SliderRow(
    position: GroupPosition,
    enabled: Boolean,
    @DrawableRes icon: Int,
    title: String,
    about: String,
    control: Control.Slide,
    value: Float,
    onStep: ((Float) -> Unit)? = null,
    preview: (@Composable (Float) -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    var live by remember(value) { mutableFloatStateOf(value) }
    var step by remember(value) { mutableFloatStateOf((value / control.step).roundToInt().toFloat()) }
    val haptics = rememberHaptics()
    Group(position = position) {
        Column(Modifier.alpha(if (enabled) 1f else 0.5f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SettingTitle(icon, title) }
                Text(
                    control.says(live), Modifier.popWhen(control.says(live), from = 0.9f),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                )
            }
            About(about)
            preview?.let { Box(Modifier.padding(start = 34.dp, top = 10.dp)) { it(live) } }
            Slider(
                value = live,
                onValueChange = {
                    live = it
                    val now = (it / control.step).roundToInt().toFloat()
                    if (now != step) {
                        step = now
                        onStep?.invoke(it) ?: haptics.tick()
                    }
                },
                onValueChangeFinished = { onChange(live) },
                valueRange = control.range,
                enabled = enabled,
                modifier = Modifier.padding(start = 26.dp),
            )
        }
    }
}

/** One of several: a connected row of buttons for two or three, chips for more. */
@Composable
internal fun ChoiceRow(
    position: GroupPosition,
    enabled: Boolean,
    @DrawableRes icon: Int,
    title: String,
    about: String,
    names: List<String>,
    picked: Int,
    onPick: (Int) -> Unit,
) {
    val haptics = rememberHaptics()
    val pick: (Int) -> Unit = {
        haptics.tap()
        onPick(it)
    }
    Group(position = position) {
        Column(Modifier.alpha(if (enabled) 1f else 0.5f)) {
            SettingTitle(icon, title)
            About(about)
            Spacer(Modifier.height(10.dp))
            if (names.size <= 3) Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                names.forEachIndexed { i, name ->
                    ToggleButton(
                        checked = i == picked,
                        onCheckedChange = { pick(i) },
                        modifier = Modifier.weight(1f),
                        enabled = enabled,
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            names.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) { Text(name, maxLines = 1) }
                }
            } else FlowRow(Modifier.padding(start = 34.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                names.forEachIndexed { i, name ->
                    FilterChip(selected = i == picked, onClick = { pick(i) }, label = { Text(name) }, enabled = enabled)
                }
            }
        }
    }
}

/** Any number of several. */
@Composable
internal fun ManyRow(position: GroupPosition, @DrawableRes icon: Int, title: String, about: String, names: List<String>, has: (Int) -> Boolean, onFlip: (Int) -> Unit) {
    val haptics = rememberHaptics()
    Group(position = position) {
        SettingTitle(icon, title)
        About(about)
        FlowRow(Modifier.padding(start = 34.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, name ->
                FilterChip(
                    selected = has(i),
                    onClick = {
                        haptics.tap()
                        onFlip(i)
                    },
                    label = { Text(name) },
                )
            }
        }
    }
}

/** A color to pick from a few, or the usual one. */
@Composable
internal fun ColourRow(position: GroupPosition, @DrawableRes icon: Int, title: String, swatches: List<Int?>, picked: Int?, onPick: (Int?) -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    Group(position = position) {
        SettingTitle(icon, title)
        FlowRow(
            Modifier.padding(start = 34.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            swatches.forEachIndexed { i, argb ->
                val on = argb == picked
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(argb?.let { Color(it) } ?: c.surfaceContainerHighest)
                        .border(if (on) 3.dp else 1.dp, if (on) c.primary else c.outlineVariant, CircleShape)
                        .clickable(role = Role.RadioButton) {
                            haptics.tap()
                            onPick(argb)
                        }
                        .semantics { contentDescription = if (argb == null) "Usual" else "Color $i" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (argb == null) Icon(painterResource(R.drawable.ms_close), null, Modifier.size(16.dp), tint = c.onSurfaceVariant)
                }
            }
        }
    }
}

/** A row that opens something. */
@Composable
internal fun LinkRow(position: GroupPosition, @DrawableRes icon: Int, title: String, about: String, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Group(position = position, onClick = {
        haptics.tap()
        onClick()
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(icon, title)
                About(about)
            }
            Spacer(Modifier.width(12.dp))
            Icon(painterResource(R.drawable.ms_arrow_forward), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
