@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.ui.glass

import com.rigatoni534.pastaplayer.ui.standsTall
import com.rigatoni534.pastaplayer.ui.drawsIn
import com.rigatoni534.pastaplayer.ui.popWhen
import com.rigatoni534.pastaplayer.ui.springsFromTouch
import com.rigatoni534.pastaplayer.ui.MenuArrival
import com.rigatoni534.pastaplayer.ui.SheetArrival
import com.rigatoni534.pastaplayer.ui.bouncy
import com.rigatoni534.pastaplayer.ui.rounded
import androidx.compose.foundation.layout.WindowInsets
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import com.rigatoni534.pastaplayer.ui.glassOver
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SliderState
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.kyant.backdrop.highlight.Highlight
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.ui.GlassLook
import com.rigatoni534.pastaplayer.ui.LocalGlassBase
import com.rigatoni534.pastaplayer.ui.TitleBar
import androidx.compose.foundation.layout.add
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import kotlin.math.max
import kotlin.math.min
import androidx.compose.material3.AlertDialog as M3AlertDialog
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.Checkbox as M3Checkbox
import androidx.compose.material3.DropdownMenu as M3DropdownMenu
import androidx.compose.material3.FilledIconButton as M3FilledIconButton
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton as M3FilledTonalIconButton
import androidx.compose.material3.FilterChip as M3FilterChip
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar as M3LargeFlexibleTopAppBar
import androidx.compose.material3.ModalBottomSheet as M3ModalBottomSheet
import androidx.compose.material3.OutlinedButton as M3OutlinedButton
import androidx.compose.material3.OutlinedTextField as M3OutlinedTextField
import androidx.compose.material3.RadioButton as M3RadioButton
import androidx.compose.material3.Slider as M3Slider
import androidx.compose.material3.Surface as M3Surface
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.material3.TextField as M3TextField
import androidx.compose.material3.ToggleButton as M3ToggleButton
import androidx.compose.material3.TopAppBar as M3TopAppBar

/*
 * Liquid glass versions of every Material component the app uses. Same names and parameters as
 * Material 3, so screens just import these instead. With liquid glass off, each one is exactly
 * the Material component.
 *
 * Inside dialogs and sheets (their own window, nothing of the app to bend) glass falls back to
 * tinted see-through panes, and the window behind is blurred instead.
 */

/** Set inside dialogs, sheets and menus: glass styling without a backdrop to bend. */
val LocalGlassFallback = compositionLocalOf { false }

/** Liquid glass is on here (with or without a backdrop). */
@Composable
fun glassActive(): Boolean = LocalLiquidGlass.current != null || LocalGlassFallback.current

/**
 * Glass fill in [shape], tinted [tint]. [lift] (0..1) is the press: the glass swells, bends more
 * and catches a little light on its edge.
 */
@Composable
fun Modifier.glassFill(
    shape: Shape,
    tint: Color,
    tintAlpha: Float,
    lift: Float = 0f,
    blur: Dp = 3.dp,
    refraction: Dp = 12.dp,
    semantic: Boolean = true,
): Modifier {
    // Controls (switches, buttons, accents) keep their colour at any clarity; only panes go clear.
    val backdrop = LocalLiquidGlass.current
    val sc = 1f + 0.06f * lift
    if (backdrop == null) {
        val a = (tintAlpha * (if (semantic) 1f else com.rigatoni534.pastaplayer.ui.clarityScale(GlassLook.style.clarity)) + 0.12f).coerceIn(0.08f, 1f)
        return graphicsLayer {
            scaleX = sc
            scaleY = sc
        }.background(tint.copy(alpha = tint.alpha * a), shape)
    }
    return glassOver(
        backdrop, shape, tint, tintAlpha, blur, refraction * (1f + 0.7f * lift),
        highlight = if (lift > 0.02f) Highlight(alpha = 0.45f * lift) else null,
        layerBlock = {
            scaleX = sc
            scaleY = sc
        },
        respectClarity = !semantic,
        sheen = !semantic,
    )
}

@Composable
private fun pressLift(source: MutableInteractionSource, enabled: Boolean = true): Float {
    val pressed by source.collectIsPressedAsState()
    val dragged by source.collectIsDraggedAsState()
    val lift by animateFloatAsState(if (enabled && (pressed || dragged)) 1f else 0f, bouncy(0.45f, 600f), label = "glassLift")
    return lift
}

/** A capsule of glass you can press: the base of every glass button and chip. */
@Composable
private fun GlassButtonBase(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    tint: Color,
    tintAlpha: Float,
    contentColor: Color,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    minWidth: Dp = 58.dp,
    minHeight: Dp = 40.dp,
    shape: Shape = CircleShape,
    role: Role = Role.Button,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val lift = pressLift(source, enabled)
    Row(
        modifier
            .defaultMinSize(minWidth, minHeight)
            .glassFill(shape, tint, if (enabled) tintAlpha else tintAlpha * 0.35f, lift)
            .clip(shape)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = role, onClick = onClick)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) contentColor else contentColor.copy(alpha = 0.38f)) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

// ---- Buttons ----

/**
 * A control's coloured part (switch track, radio, checkbox, slider track): glass normally, but
 * solid in Faithful Liquid Glass, where only the moving knob turns to glass, while you hold it.
 */
@Composable
private fun Modifier.controlFill(shape: Shape, tint: Color, tintAlpha: Float, lift: Float = 0f, refraction: Dp = 8.dp): Modifier =
    if (GlassLook.style.faithful) clip(shape).background(tint.copy(alpha = tint.alpha * tintAlpha.coerceIn(0f, 1f)))
    else glassFill(shape, tint, tintAlpha, lift, refraction = refraction)

/** A knob: solid white at rest in Faithful Liquid Glass, a clear lens while held. */
@Composable
private fun Modifier.knobFill(alpha: Float, lift: Float, refraction: Dp): Modifier =
    if (GlassLook.style.faithful && lift < 0.02f) clip(CircleShape).background(Color.White.copy(alpha = alpha.coerceIn(0f, 1f)))
    else glassFill(CircleShape, Color.White, alpha, lift, blur = 1.dp, refraction = refraction)

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ButtonShapes? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (!glassActive()) {
        // Expressive: the corners morph when pressed.
        M3Button(onClick = onClick, shapes = shapes ?: ButtonDefaults.shapes(), modifier = modifier, enabled = enabled, contentPadding = contentPadding, content = content)
        return
    }
    val c = MaterialTheme.colorScheme
    GlassButtonBase(onClick, modifier, enabled, c.primary, 0.8f, c.onPrimary, contentPadding, content = content)
}

@Composable
fun FilledTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    if (!glassActive()) {
        M3FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier, enabled = enabled, content = content)
        return
    }
    val c = MaterialTheme.colorScheme
    GlassButtonBase(onClick, modifier, enabled, c.secondaryContainer, 0.6f, c.onSecondaryContainer, content = content)
}

@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    if (!glassActive()) {
        M3OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    val c = MaterialTheme.colorScheme
    GlassButtonBase(onClick, modifier, enabled, c.onSurface, 0.1f, c.primary, content = content)
}

@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    if (!glassActive()) {
        M3TextButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    val c = MaterialTheme.colorScheme
    GlassButtonBase(onClick, modifier, enabled, c.primary, 0.12f, c.primary, ButtonDefaults.TextButtonContentPadding, content = content)
}

@Composable
private fun GlassIconButtonBase(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, tint: Color, tintAlpha: Float, contentColor: Color, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val lift = pressLift(source, enabled)
    Box(
        modifier
            .size(40.dp)
            .glassFill(CircleShape, tint, if (enabled) tintAlpha else tintAlpha * 0.35f, lift, refraction = 10.dp)
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) contentColor else contentColor.copy(alpha = 0.38f), content = content)
    }
}

@Composable
fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    if (!glassActive()) {
        M3IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled, content = content)
        return
    }
    GlassIconButtonBase(onClick, modifier, enabled, MaterialTheme.colorScheme.onSurface, 0.1f, LocalContentColor.current, content)
}

@Composable
fun FilledIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    if (!glassActive()) {
        if (shape != null) M3FilledIconButton(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, interactionSource = interactionSource, content = content)
        else M3FilledIconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled, interactionSource = interactionSource, content = content)
        return
    }
    val c = MaterialTheme.colorScheme
    GlassIconButtonBase(onClick, modifier, enabled, c.primary, 0.8f, c.onPrimary, content)
}

@Composable
fun FilledTonalIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null, content: @Composable () -> Unit) {
    if (!glassActive()) {
        val shapes = if (shape == null) IconButtonDefaults.shapes() else IconButtonDefaults.shapes(shape = shape)
        M3FilledTonalIconButton(onClick = onClick, shapes = shapes, modifier = modifier, enabled = enabled, content = content)
        return
    }
    val c = MaterialTheme.colorScheme
    GlassIconButtonBase(onClick, modifier, enabled, c.secondaryContainer, 0.6f, c.onSecondaryContainer, content)
}

@Composable
fun ToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shapes: ToggleButtonShapes? = null,
    colors: androidx.compose.material3.ToggleButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight),
    content: @Composable RowScope.() -> Unit,
) {
    if (!glassActive()) {
        when {
            shapes != null && colors != null -> M3ToggleButton(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled, shapes = shapes, colors = colors, contentPadding = contentPadding, content = content)
            shapes != null -> M3ToggleButton(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled, shapes = shapes, content = content)
            colors != null -> M3ToggleButton(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled, colors = colors, content = content)
            else -> M3ToggleButton(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled, content = content)
        }
        return
    }
    val c = MaterialTheme.colorScheme
    GlassButtonBase(
        { onCheckedChange(!checked) }, modifier, enabled,
        if (checked) c.primary else c.onSurface, if (checked) 0.8f else 0.08f,
        if (checked) c.onPrimary else c.onSurface, contentPadding, role = Role.Checkbox, content = content,
    )
}

@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    // A chip that's picked gives a little, and its tick draws itself in.
    val picked = modifier.popWhen(selected, from = 0.92f)
    val drawn = Modifier.drawsIn(selected)
    val tick: (@Composable () -> Unit)? = leadingIcon?.let { icon -> { Box(drawn) { icon() } } }
    if (!glassActive()) {
        M3FilterChip(selected = selected, onClick = onClick, label = label, modifier = picked, enabled = enabled, leadingIcon = tick)
        return
    }
    val c = MaterialTheme.colorScheme
    GlassButtonBase(
        onClick, picked, enabled,
        if (selected) c.secondaryContainer else c.onSurface, if (selected) 0.75f else 0.08f,
        if (selected) c.onSecondaryContainer else c.onSurfaceVariant,
        PaddingValues(horizontal = 14.dp), minWidth = 0.dp, minHeight = 34.dp, role = Role.Checkbox,
    ) {
        if (tick != null) {
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { tick() }
            Spacer(Modifier.width(6.dp))
        }
        label()
    }
}

// ---- Toggles ----

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val flicked = modifier.popWhen(checked, from = 0.9f)
    if (!glassActive()) {
        // The default disabled "on" knob is the surface colour, which is see-through over a song's backdrop.
        val solid = MaterialTheme.colorScheme.surfaceContainerLowest
        M3Switch(
            checked = checked, onCheckedChange = onCheckedChange, modifier = flicked, thumbContent = thumbContent, enabled = enabled,
            colors = SwitchDefaults.colors(disabledCheckedThumbColor = solid, disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f).compositeOver(solid)),
        )
        return
    }
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val lift = pressLift(source, enabled && onCheckedChange != null)
    val on by animateFloatAsState(if (checked) 1f else 0f, bouncy(0.62f, 520f), label = "switch")
    val dim = if (enabled) 1f else 0.4f
    // Pressed, the knob stretches into a clear lens, like iOS.
    val knobW = 26.dp + 12.dp * lift
    val travel = 58.dp - 6.dp - knobW
    Box(
        flicked
            .size(58.dp, 32.dp)
            .then(
                if (onCheckedChange != null) Modifier.toggleable(checked, source, null, enabled, Role.Switch) { onCheckedChange(it) }
                else Modifier,
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .controlFill(CircleShape, lerp(c.onSurface, c.primary, on), (if (GlassLook.style.faithful) 0.22f + 0.78f * on else 0.14f + 0.7f * on) * dim),
        )
        Box(
            Modifier
                .offset(x = 3.dp + travel * on, y = 3.dp)
                .size(knobW, 26.dp)
                .knobFill((0.92f - 0.6f * lift) * dim, lift, 9.dp),
        )
    }
}

@Composable
fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!glassActive()) {
        M3RadioButton(selected = selected, onClick = onClick, modifier = modifier, enabled = enabled)
        return
    }
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val lift = pressLift(source, enabled && onClick != null)
    val on by animateFloatAsState(if (selected) 1f else 0f, bouncy(0.5f, 600f), label = "radio")
    Box(
        modifier
            .padding(8.dp)
            .size(24.dp)
            .controlFill(CircleShape, lerp(c.onSurface, c.primary, on), 0.14f + 0.7f * on, lift, refraction = 6.dp)
            .then(if (onClick != null) Modifier.selectable(selected, source, null, enabled, Role.RadioButton, onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(10.dp * on).clip(CircleShape).background(c.onPrimary))
    }
}

@Composable
fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!glassActive()) {
        M3Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
        return
    }
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val lift = pressLift(source, enabled && onCheckedChange != null)
    val on by animateFloatAsState(if (checked) 1f else 0f, bouncy(0.5f, 600f), label = "check")
    val shape = rounded(8.dp)
    Box(
        modifier
            .padding(8.dp)
            .size(24.dp)
            .controlFill(shape, lerp(c.onSurface, c.primary, on), 0.14f + 0.7f * on, lift, refraction = 6.dp)
            .then(if (onCheckedChange != null) Modifier.toggleable(checked, source, null, enabled, Role.Checkbox) { onCheckedChange(it) } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ms_check), null, tint = c.onPrimary.copy(alpha = on), modifier = Modifier.size(18.dp).graphicsLayer { scaleX = on; scaleY = on })
    }
}

// ---- Sliders ----

@Composable
private fun GlassThumb(source: MutableInteractionSource, enabled: Boolean) {
    val lift = pressLift(source, enabled)
    Box(
        Modifier
            .size(36.dp + 10.dp * lift, 24.dp + 4.dp * lift)
            .knobFill((0.92f - 0.62f * lift) * (if (enabled) 1f else 0.5f), lift, 10.dp),
    )
}

@Composable
private fun GlassTrack(state: SliderState, enabled: Boolean) {
    val c = MaterialTheme.colorScheme
    val range = state.trackRange
    val f = if (range.endInclusive > range.start) ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(8.dp).controlFill(CircleShape, c.onSurface, 0.14f, refraction = 3.dp)) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(c.primary.copy(alpha = if (enabled) 0.9f else 0.4f)))
    }
}

@Composable
fun Slider(
    state: SliderState,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val held = modifier.standsTall(source)
    if (!glassActive()) {
        M3Slider(state = state, onValueChange = onValueChange, modifier = held, enabled = enabled, onValueChangeFinished = onValueChangeFinished, interactionSource = source)
        return
    }
    M3Slider(
        state = state, onValueChange = onValueChange, modifier = held, enabled = enabled,
        onValueChangeFinished = onValueChangeFinished, interactionSource = source,
        thumb = { GlassThumb(source, enabled) },
        track = { GlassTrack(it, enabled) },
    )
}

@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    if (!glassActive()) {
        val source = remember { MutableInteractionSource() }
        M3Slider(value = value, onValueChange = onValueChange, modifier = modifier.standsTall(source), enabled = enabled, valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished, interactionSource = source)
        return
    }
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    SideEffect { if (state.value != value) state.value = value }
    Slider(state = state, onValueChange = onValueChange, modifier = modifier, enabled = enabled, onValueChangeFinished = onValueChangeFinished)
}

// ---- Surfaces ----

@Composable
fun Surface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    content: @Composable () -> Unit,
) {
    if (!glassActive() || color.alpha < 0.02f || GlassLook.style.faithful) {
        M3Surface(modifier = modifier, shape = shape, color = color, contentColor = contentColor, content = content)
        return
    }
    M3Surface(modifier = modifier.then(com.rigatoni534.pastaplayer.ui.paneTint(color).let { (t, a) -> Modifier.glassFill(shape, t, a, refraction = 22.dp, semantic = false) }), shape = shape, color = Color.Transparent, contentColor = contentColor, content = content)
}

@Composable
fun Surface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    if (!glassActive() || color.alpha < 0.02f || GlassLook.style.faithful) {
        M3Surface(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, color = color, contentColor = contentColor, interactionSource = interactionSource, content = content)
        return
    }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val lift = pressLift(source, enabled) * 0.4f
    M3Surface(
        onClick = onClick, modifier = modifier.then(com.rigatoni534.pastaplayer.ui.paneTint(color).let { (t, a) -> Modifier.glassFill(shape, t, a, lift, refraction = 22.dp, semantic = false) }), enabled = enabled, shape = shape,
        color = Color.Transparent, contentColor = contentColor, interactionSource = source, content = content,
    )
}

// ---- Text fields ----

@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    minLines: Int = 1,
    shape: Shape? = null,
) {
    if (!glassActive() || GlassLook.style.faithful) {
        M3OutlinedTextField(
            value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, readOnly = readOnly,
            textStyle = textStyle, label = label, placeholder = placeholder, leadingIcon = leadingIcon, trailingIcon = trailingIcon,
            supportingText = supportingText, isError = isError, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
            singleLine = singleLine, minLines = minLines, shape = shape ?: androidx.compose.material3.OutlinedTextFieldDefaults.shape,
        )
        return
    }
    val c = MaterialTheme.colorScheme
    val glassShape = rounded(20.dp)
    val clear = Color.Transparent
    // A pane of glass with no outline; the label floats inside it.
    Column(modifier) {
        M3TextField(
            value = value, onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().glassFill(glassShape, if (isError) c.error else c.onSurface, if (isError) 0.18f else 0.1f, refraction = 8.dp),
            enabled = enabled, readOnly = readOnly, textStyle = textStyle, label = label, placeholder = placeholder,
            leadingIcon = leadingIcon, trailingIcon = trailingIcon, isError = isError, keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions, singleLine = singleLine, minLines = minLines, shape = glassShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = clear, unfocusedContainerColor = clear, disabledContainerColor = clear, errorContainerColor = clear,
                focusedIndicatorColor = clear, unfocusedIndicatorColor = clear, disabledIndicatorColor = clear, errorIndicatorColor = clear,
            ),
        )
        if (supportingText != null) {
            Box(Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp)) {
                CompositionLocalProvider(LocalContentColor provides if (isError) c.error else c.onSurfaceVariant) {
                    ProvideTextStyle(MaterialTheme.typography.bodySmall, supportingText)
                }
            }
        }
    }
}

// ---- Bars ----

/** Fades the page out under a bar as content scrolls beneath it (the iOS scroll edge). */
private fun Modifier.scrollEdge(base: Color, fraction: () -> Float): Modifier = drawBehind {
    val f = fraction().coerceIn(0f, 1f)
    if (f < 0.01f) return@drawBehind
    val fade = 28.dp.toPx()
    val solid = size.height
    // Drawn as part of a taller area: on a bar that's scrolled all the way out (0 high), a gradient comes out black.
    inset(0f, 0f, 0f, -fade) {
        drawRect(
            Brush.verticalGradient(
                0f to base.copy(alpha = 0.94f * f),
                solid / size.height to base.copy(alpha = 0.94f * f),
                1f to Color.Transparent,
            ),
        )
    }
}

/** For a title bar without a back button. */
val NoIcon: @Composable () -> Unit = {}

private val NoActions: @Composable RowScope.() -> Unit = {}

@Composable
fun LargeFlexibleTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    navigationIcon: @Composable () -> Unit = NoIcon,
    actions: @Composable RowScope.() -> Unit = NoActions,
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(),
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    // The bar runs the width of the page; its title lines up with what's on the page.
    val sides = LocalPageSides.current
    if (LocalWide.current) {
        // Wide windows are short: one row, with the title as big as ever next to the back button.
        val base = LocalGlassBase.current
        val glass = glassActive()
        M3TopAppBar(
            title = {
                Column(Modifier.padding(start = if (navigationIcon === NoIcon) 0.dp else 8.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.headlineMedium, title)
                    if (subtitle != null) CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium, subtitle)
                    }
                }
            },
            modifier = if (glass) modifier.scrollEdge(base) { scrollBehavior?.state?.let { max(it.collapsedFraction, it.overlappedFraction) } ?: 0f } else modifier,
            navigationIcon = navigationIcon,
            actions = {
                actions()
                // Clear of the window's own buttons, which are in the same corner.
                if (actions !== NoActions) Spacer(Modifier.width((TitleBar.buttons + 20.dp - sides.end).coerceAtLeast(0.dp)))
            },
            expandedHeight = 88.dp, scrollBehavior = scrollBehavior,
            windowInsets = WindowInsets(left = sides.start - 16.dp, right = sides.end - 16.dp),
            colors = if (glass) TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent) else colors,
        )
        return
    }
    // Under the window's buttons, if there are any.
    val insets = TopAppBarDefaults.windowInsets.add(WindowInsets(top = TitleBar.height))
    if (!glassActive()) {
        M3LargeFlexibleTopAppBar(
            title = title, modifier = modifier, windowInsets = insets, subtitle = subtitle, navigationIcon = navigationIcon, actions = actions,
            colors = colors, scrollBehavior = scrollBehavior,
        )
        return
    }
    val base = LocalGlassBase.current
    M3LargeFlexibleTopAppBar(
        title = title,
        modifier = modifier.scrollEdge(base) { scrollBehavior?.state?.let { max(it.collapsedFraction, it.overlappedFraction) } ?: 0f },
        subtitle = subtitle, navigationIcon = navigationIcon, actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
        scrollBehavior = scrollBehavior, windowInsets = insets,
    )
}

@Composable
fun TopAppBar(title: @Composable () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    if (!glassActive()) {
        M3TopAppBar(title = title, modifier = modifier, actions = actions)
        return
    }
    M3TopAppBar(
        title = title, modifier = modifier, actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
    )
}

// ---- Dialogs, sheets and menus ----

/** Enough that nothing behind a popup can be read any more: only its colours are left. */
private val PopupBlur = 40.dp

/** Blurs everything behind this dialog's window (Android 12+, where the phone allows it). */
@Composable
fun BlurBehindWindow(radius: Dp = PopupBlur) {
    val view = LocalView.current
    val density = LocalDensity.current.density
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: (view as? DialogWindowProvider)?.window
        if (window != null && Build.VERSION.SDK_INT >= 31) {
            runCatching {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.also { it.blurBehindRadius = (radius.value * density).toInt() }
            }
        }
        onDispose { }
    }
}

/** Inside a dialog's own window: glass styling, nothing of the app to bend. */
@Composable
fun InDialog(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLiquidGlass provides null, LocalGlassFallback provides true, content = content)
}

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    if (!glassActive() || !GlassLook.style.popups) {
        M3AlertDialog(
            onDismissRequest = onDismissRequest, confirmButton = confirmButton, modifier = modifier.springsFromTouch(),
            dismissButton = dismissButton, icon = icon, title = title, text = text,
        )
        return
    }
    val dismiss by rememberUpdatedState(onDismissRequest)
    val floated = com.rigatoni534.pastaplayer.ui.glassOverlay {
        GlassAlert({ dismiss() }, confirmButton, modifier, dismissButton, icon, title, text)
    }
    if (floated) return
    M3AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            InDialog {
                BlurBehindWindow()
                confirmButton()
            }
        },
        modifier = modifier,
        dismissButton = dismissButton?.let { d -> { InDialog(d) } },
        icon = icon?.let { i -> { InDialog(i) } },
        title = title?.let { t -> { InDialog(t) } },
        text = text?.let { t -> { InDialog(t) } },
        shape = rounded(34.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        tonalElevation = 0.dp,
    )
}

/**
 * An alert as a real pane of liquid glass over the whole app: it blurs and bends whatever is
 * behind it, catches light on its rim, and pops in with a little spring.
 */
@Composable
private fun GlassAlert(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier,
    dismissButton: (@Composable () -> Unit)?,
    icon: (@Composable () -> Unit)?,
    title: (@Composable () -> Unit)?,
    text: (@Composable () -> Unit)?,
) {
    val app = com.rigatoni534.pastaplayer.ui.LocalAppBackdrop.current ?: return
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    // Out of the place that was pressed to bring it.
    val from = remember { com.rigatoni534.pastaplayer.ui.TouchOrigin.at }
    val motion = com.rigatoni534.pastaplayer.ui.LocalMotion.current
    LaunchedEffect(Unit) { appear.animateTo(1f, com.rigatoni534.pastaplayer.ui.springAt(motion, 0.72f, 420f)) }
    androidx.activity.compose.BackHandler(onBack = onDismissRequest)
    val c = MaterialTheme.colorScheme
    val shape = rounded(34.dp)
    Box(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.38f * appear.value.coerceIn(0f, 1f))) }
            .pointerInput(Unit) { detectTapGestures { onDismissRequest() } }
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 28.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier
                .widthIn(min = 280.dp, max = 560.dp)
                .glassOver(
                    app, shape, com.rigatoni534.pastaplayer.ui.LocalGlassBase.current, tintAlpha = 0.58f,
                    blur = PopupBlur, refraction = 26.dp, highlight = com.rigatoni534.pastaplayer.ui.PaneHighlight, popup = true,
                    layerBlock = {
                        val a = appear.value
                        transformOrigin = from
                        val sc = 0.86f + 0.14f * a
                        scaleX = sc
                        scaleY = sc
                        alpha = a.coerceIn(0f, 1f)
                    },
                )
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(24.dp),
        ) {
            InDialog {
                CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                    if (icon != null) {
                        CompositionLocalProvider(LocalContentColor provides c.secondary) {
                            Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), contentAlignment = Alignment.Center) { icon() }
                        }
                    }
                    if (title != null) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                            Box(
                                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                contentAlignment = if (icon != null) Alignment.Center else Alignment.CenterStart,
                            ) { title() }
                        }
                    }
                    if (text != null) {
                        CompositionLocalProvider(LocalContentColor provides c.onSurfaceVariant) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { text() }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}

@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!glassActive() || !GlassLook.style.popups) {
        M3ModalBottomSheet(onDismissRequest = onDismissRequest, modifier = modifier, sheetState = sheetState) { SheetArrival(content) }
        return
    }
    // A real pane of glass over the whole app (it bends and blurs the page behind it), keeping
    // the colours of where it was opened (the player's cover colours, say).
    val dismiss by rememberUpdatedState(onDismissRequest)
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val motion = MaterialTheme.motionScheme
    val floated = com.rigatoni534.pastaplayer.ui.glassOverlay {
        MaterialTheme(colorScheme = scheme, typography = typography, motionScheme = motion) {
            GlassSheet({ dismiss() }, modifier) { SheetArrival(content) }
        }
    }
    if (floated) return
    M3ModalBottomSheet(
        onDismissRequest = onDismissRequest, modifier = modifier, sheetState = sheetState,
        shape = rounded(topStart = 34.dp, topEnd = 34.dp),
        // Nearly solid: the blur behind is off on some phones (and in battery saver), and lists
        // in a sheet mustn't mix with the text underneath.
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.93f),
        tonalElevation = 0.dp,
    ) {
        val scope = this
        InDialog {
            BlurBehindWindow()
            scope.content()
        }
    }
}

/**
 * A bottom sheet made of liquid glass, floated over the whole app: it slides up on a spring,
 * blurs and bends what's behind it, and follows your finger down when you drag it (from its
 * handle, or from the top of its list) to close it.
 */
@Composable
private fun GlassSheet(onDismissRequest: () -> Unit, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val app = com.rigatoni534.pastaplayer.ui.LocalAppBackdrop.current ?: return
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 0 = hidden below the screen, 1 = up. Dragging moves [drag] (in pixels, down is positive).
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    val drag = remember { androidx.compose.animation.core.Animatable(0f) }
    var height by remember { mutableIntStateOf(0) }
    var closing by remember { mutableStateOf(false) }
    val enter = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) { appear.animateTo(1f, enter) }
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            appear.animateTo(0f, tween(220, easing = FastOutLinearInEasing))
            onDismissRequest()
        }
    }
    val back = bouncy<Float>(0.8f, 500f)
    fun settle(velocity: Float) {
        val far = drag.value > height * 0.3f || velocity > with(density) { 900.dp.toPx() }
        if (far) close() else scope.launch { drag.animateTo(0f, back) }
    }
    androidx.activity.compose.BackHandler(onBack = ::close)
    // Pulling down at the top of the sheet's list moves the whole sheet instead.
    val nested = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                // Pushing back up while the sheet is pulled down closes the gap first.
                if (available.y < 0 && drag.value > 0f) {
                    val used = maxOf(available.y, -drag.value)
                    scope.launch { drag.snapTo(drag.value + used) }
                    return Offset(0f, used)
                }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (available.y > 0 && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    scope.launch { drag.snapTo(drag.value + available.y) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (drag.value > 0f) {
                    settle(available.y)
                    return available
                }
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    val shape = rounded(topStart = 34.dp, topEnd = 34.dp)
    // Without the blur (before Android 12) the glass is nearly solid, so lists stay readable.
    val tint = if (android.os.Build.VERSION.SDK_INT >= 31) 0.6f else 0.92f
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val shown = appear.value.coerceIn(0f, 1f) * (1f - (drag.value / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f))
                drawRect(Color.Black.copy(alpha = 0.32f * shown))
            }
            .pointerInput(Unit) { detectTapGestures { close() } },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 48.dp)
                .onSizeChanged { height = it.height }
                .graphicsLayer {
                    translationY = drag.value + (1f - appear.value) * (if (height > 0) height.toFloat() else size.height)
                }
                .glassOver(
                    app, shape, com.rigatoni534.pastaplayer.ui.LocalGlassBase.current.takeIf { it != Color.Transparent } ?: c.surfaceContainerLow,
                    tintAlpha = tint, blur = PopupBlur, refraction = 26.dp, highlight = com.rigatoni534.pastaplayer.ui.PaneHighlight,
                    respectClarity = false, popup = true,
                )
                .pointerInput(Unit) { detectTapGestures { } }
                .nestedScroll(nested),
        ) {
            // The handle: drag it (or anywhere along the top) to move the sheet.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { settle(0f) },
                            onDragCancel = { settle(0f) },
                        ) { change, amount ->
                            change.consume()
                            scope.launch { drag.snapTo((drag.value + amount).coerceAtLeast(0f)) }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(32.dp, 4.dp).clip(CircleShape).background(c.onSurfaceVariant.copy(alpha = 0.5f)))
            }
            InDialog {
                CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                    content()
                }
            }
        }
    }
}

@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (!glassActive() || !GlassLook.style.popups) {
        M3DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier) { MenuArrival(content) }
        return
    }
    M3DropdownMenu(
        expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier,
        shape = rounded(22.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        tonalElevation = 0.dp,
    ) {
        InDialog { MenuArrival(content) }
    }
}

/**
 * A solid color fill that turns to glass in liquid glass mode (icon badges and the like).
 * Use after clipping to [shape].
 */
@Composable
fun Modifier.glassBackground(color: Color, shape: Shape = RectangleShape): Modifier =
    if (glassActive()) glassFill(shape, color, 0.75f, refraction = 8.dp) else background(color)

/** The date picker dialog, as glass. */
@Composable
fun DatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!glassActive() || !GlassLook.style.popups) {
        androidx.compose.material3.DatePickerDialog(onDismissRequest = onDismissRequest, confirmButton = confirmButton, dismissButton = dismissButton, content = content)
        return
    }
    val translucent = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { InDialog { BlurBehindWindow(); confirmButton() } },
        dismissButton = dismissButton?.let { d -> { InDialog(d) } },
        shape = rounded(34.dp),
        tonalElevation = 0.dp,
        colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = translucent),
    ) {
        val scope = this
        InDialog { scope.content() }
    }
}

/** Menu container color and shape for dropdowns that aren't [DropdownMenu]. */
@Composable
fun glassMenuColor(): Color =
    if (glassActive()) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f) else androidx.compose.material3.MenuDefaults.containerColor

@Composable
fun glassMenuShape(): Shape = if (glassActive()) rounded(22.dp) else androidx.compose.material3.MenuDefaults.shape
