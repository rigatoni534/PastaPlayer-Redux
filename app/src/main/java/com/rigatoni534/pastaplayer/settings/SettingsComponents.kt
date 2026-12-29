@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.settings

import com.rigatoni534.pastaplayer.ui.glass.glassBackground

import com.rigatoni534.pastaplayer.ui.smartTap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material3.ripple
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.toShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.graphics.shapes.RoundedPolygon
import com.rigatoni534.pastaplayer.ui.theme.LocalUltraExpressive
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import androidx.compose.material3.Icon
import com.rigatoni534.pastaplayer.ui.glass.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.OutlinedTextField
import com.rigatoni534.pastaplayer.ui.glass.RadioButton
import androidx.compose.material3.Scaffold
import com.rigatoni534.pastaplayer.ui.glass.Slider
import androidx.compose.material3.rememberSliderState
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.Switch
import androidx.compose.material3.Text
import com.rigatoni534.pastaplayer.ui.glass.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.ui.MorphShape
import com.rigatoni534.pastaplayer.ui.ThemePresetRow
import com.rigatoni534.pastaplayer.ui.theme.FlexBody
import com.rigatoni534.pastaplayer.ui.theme.FlexName
import com.rigatoni534.pastaplayer.ui.theme.SystemFontFamily
import com.rigatoni534.pastaplayer.ui.theme.SystemFontName
import com.rigatoni534.pastaplayer.ui.theme.rememberGoogleFont
import kotlin.math.roundToInt

/**
 * When a screen opened, so its rows can spring in one after another. Rows that scroll into view
 * later just appear, so scrolling back up doesn't replay the entrance.
 */
internal class Entrance(private val start: Long = android.os.SystemClock.uptimeMillis()) {
    val playing get() = android.os.SystemClock.uptimeMillis() - start < 900
}

@Composable
internal fun rememberEntrance(): Entrance {
    // When the screen was first opened: coming back to it later isn't opening it.
    val start = rememberSaveable { android.os.SystemClock.uptimeMillis() }
    return remember { Entrance(start) }
}

/** Slides and fades a row in, [index] steps after the screen opened (see [Entrance]). */
@Composable
internal fun Modifier.springIn(entrance: Entrance, index: Int): Modifier {
    val appear = remember { Animatable(if (entrance.playing) 0f else 1f) }
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            kotlinx.coroutines.delay(index.coerceAtMost(10) * 40L)
            appear.animateTo(1f, spatial)
        }
    }
    return graphicsLayer {
        val v = appear.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 28.dp.toPx()
        val sc = 0.95f + 0.05f * v
        scaleX = sc
        scaleY = sc
    }
}

/** Android 16-style grouped list: big outer corners, small inner corners. */
internal enum class GroupPosition { First, Middle, Last, Single }

@Composable
internal fun Group(
    position: GroupPosition,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ultra = LocalUltraExpressive.current
    val motion = MaterialTheme.motionScheme
    // Pressing a row rounds its inner corners out and squishes it a little (Expressive shape morph).
    val big = 24.dp
    val small by animateDpAsState(if (pressed) (if (ultra) 24.dp else 18.dp) else 6.dp, motion.fastSpatialSpec(), label = "groupCorner")
    val scale by animateFloatAsState(if (pressed) (if (ultra) 0.95f else 0.98f) else 1f, motion.fastSpatialSpec(), label = "groupScale")
    val shape = when (position) {
        GroupPosition.First -> RoundedCornerShape(big, big, small, small)
        GroupPosition.Middle -> RoundedCornerShape(small)
        GroupPosition.Last -> RoundedCornerShape(small, small, big, big)
        GroupPosition.Single -> RoundedCornerShape(big + (small - 6.dp) / 2)
    }
    Surface(
        shape = shape,
        color = com.rigatoni534.pastaplayer.ui.glassColor(MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(with(com.rigatoni534.pastaplayer.ui.LiquidGlassShapes) { Modifier.glass(shape) })
            .clip(shape)
            .then(if (onClick != null) Modifier.smartTap().clickable(interactionSource = interaction, indication = ripple(), onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), content = content)
    }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
internal fun SettingTitle(@DrawableRes icon: Int, title: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun SettingSubtitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 34.dp, top = 2.dp),
    )
}

/** Expressive connected button group for System / Light / Dark. */
@Composable
internal fun ThemeModeButtons(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val options = listOf(
        Triple(ThemeMode.System, "System", R.drawable.ms_brightness_auto),
        Triple(ThemeMode.Light, "Light", R.drawable.ms_light_mode),
        Triple(ThemeMode.Dark, "Dark", R.drawable.ms_dark_mode),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, (mode, label, icon) ->
            val checked = mode == selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(mode) },
                modifier = Modifier.weight(1f),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                // Unselected options get their own visible container, so it reads as one button group.
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(
                    painterResource(if (checked) iconFilled(icon) else icon),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(label)
            }
        }
    }
}

private fun iconFilled(@DrawableRes icon: Int): Int = when (icon) {
    R.drawable.ms_brightness_auto -> R.drawable.ms_brightness_auto_fill
    R.drawable.ms_light_mode -> R.drawable.ms_light_mode_fill
    R.drawable.ms_dark_mode -> R.drawable.ms_dark_mode_fill
    else -> icon
}

/** Seed color swatches; the selected one springs from a circle into a cookie shape. */
@Composable
internal fun ColorSwatches(selected: Int, onSelect: (Int) -> Unit) {
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val motion = MaterialTheme.motionScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SeedColors.forEach { color ->
            val isSelected = color == selected
            val progress = remember { Animatable(if (isSelected) 1f else 0f) }
            LaunchedEffect(isSelected) { progress.animateTo(if (isSelected) 1f else 0f, motion.defaultSpatialSpec()) }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(MorphShape(morph, progress.value, rotation = progress.value * 40f))
                    .background(Color(color))
                    .clickable(role = Role.RadioButton) { onSelect(color) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        painterResource(R.drawable.ms_check),
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun FontSheet(current: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            item {
                Text(
                    "Font",
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
                )
            }
            item { FontRow(FlexName, FlexBody, current == null) { onPick(null) } }
            item { FontRow(SystemFontName, SystemFontFamily ?: FontFamily.Default, current == SystemFontName) { onPick(SystemFontName) } }
            items(SuggestedFonts) { name ->
                FontRow(name, rememberGoogleFont(name), current == name) { onPick(name) }
            }
            item {
                var custom by rememberSaveable { mutableStateOf("") }
                Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Text(
                        "Any other Google Font",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = custom,
                            onValueChange = { custom = it },
                            placeholder = { Text("e.g. Playfair Display") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { onPick(custom.trim()) },
                            enabled = custom.isNotBlank(),
                        ) { Text("Use") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FontRow(name: String, family: FontFamily, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name, style = MaterialTheme.typography.titleMedium.copy(fontFamily = family))
            Text(
                "The quick brown fox jumps over the lazy dog",
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = family),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun LabeledValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(start = 34.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun SwitchRow(
    position: GroupPosition,
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Group(position = position, onClick = { onCheckedChange(!checked) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(icon, title)
                SettingSubtitle(subtitle)
            }
            Spacer(Modifier.width(12.dp))
            ExpressiveSwitch(checked, onCheckedChange)
        }
    }
}

/** M3 switch with a check / close icon in the thumb. */
@Composable
internal fun ExpressiveSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = {
            Icon(
                painterResource(if (checked) R.drawable.ms_check else R.drawable.ms_close),
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

/**
 * A settings category: icon in an Expressive shape (it spins a little when pressed, and wobbles in
 * Ultra Expressive), title and summary.
 */
@Composable
internal fun CategoryRow(
    position: GroupPosition,
    @DrawableRes icon: Int,
    shape: RoundedPolygon,
    title: String,
    summary: String,
    /** Rows spring in one after another, in this order. */
    index: Int = 0,
    /** Open right next to it (in a wide window). */
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val ultra = LocalUltraExpressive.current
    val entrance = rememberEntrance()
    val appear = remember { Animatable(if (entrance.playing) 0f else 1f) }
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            kotlinx.coroutines.delay(index * 45L)
            appear.animateTo(1f, spatial)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val spin by animateFloatAsState(
        if (pressed) (if (ultra) 45f else 20f) else 0f,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "categorySpin",
    )
    val shapeScale by animateFloatAsState(if (pressed) 0.88f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "categoryScale")
    val colors = MaterialTheme.colorScheme
    val containerShape = when (position) {
        GroupPosition.First -> RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp)
        GroupPosition.Middle -> RoundedCornerShape(6.dp)
        GroupPosition.Last -> RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp)
        GroupPosition.Single -> RoundedCornerShape(24.dp)
    }
    val innerCorner by animateDpAsState(if (pressed) 20.dp else 6.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "categoryCorner")
    val pressedShape = when (position) {
        GroupPosition.First -> RoundedCornerShape(24.dp, 24.dp, innerCorner, innerCorner)
        GroupPosition.Middle -> RoundedCornerShape(innerCorner)
        GroupPosition.Last -> RoundedCornerShape(innerCorner, innerCorner, 24.dp, 24.dp)
        GroupPosition.Single -> containerShape
    }
    Surface(
        onClick = onClick,
        shape = pressedShape,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().smartTap().graphicsLayer {
            val v = appear.value
            alpha = v.coerceIn(0f, 1f)
            translationY = (1f - v) * 32.dp.toPx()
            scaleX = 0.94f + 0.06f * v
            scaleY = 0.94f + 0.06f * v
        },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        rotationZ = spin
                        scaleX = shapeScale
                        scaleY = shapeScale
                    }
                    .clip(shape.toShape())
                    .glassBackground(colors.primaryContainer, shape.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(icon),
                    null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = -spin },
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2)
            }
            Icon(painterResource(R.drawable.ms_arrow_forward), null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}
