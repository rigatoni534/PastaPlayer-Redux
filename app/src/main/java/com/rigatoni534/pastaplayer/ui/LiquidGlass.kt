package com.rigatoni534.pastaplayer.ui

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.geometry.Offset
import androidx.graphics.shapes.toPath
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import com.kyant.backdrop.highlight.Highlight
import androidx.compose.ui.draw.drawBehind
import com.rigatoni534.pastaplayer.ui.glass.glassFill
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.max

/*
 * Liquid glass mode, built on Kyant's Backdrop library (github.com/Kyant0/AndroidLiquidGlass,
 * Apache 2.0). A colorful layer sits at the back; glass surfaces bend, blur and brighten
 * whatever part of it is behind them. Lens bending needs Android 13, blur Android 12; older
 * phones get tinted see-through glass.
 */

/** What glass surfaces refract, when liquid glass is on. */
val LocalLiquidGlass = compositionLocalOf<Backdrop?> { null }

/** Soft blobs of the theme's colors: something for the glass to bend. */
@Composable
fun LiquidGlassBackground(colors: ColorScheme, modifier: Modifier = Modifier, base: Color = colors.surface) {
    Canvas(modifier) {
        drawRect(base)
        val m = max(size.width, size.height)
        val blobs = listOf(
            Triple(Offset(0.12f, 0.10f), 0.55f, colors.primaryContainer),
            Triple(Offset(0.92f, 0.28f), 0.48f, colors.tertiaryContainer),
            Triple(Offset(0.18f, 0.60f), 0.55f, colors.secondaryContainer),
            Triple(Offset(0.88f, 0.82f), 0.50f, colors.primary.copy(alpha = 0.55f)),
            Triple(Offset(0.40f, 0.98f), 0.40f, colors.tertiary.copy(alpha = 0.45f)),
            Triple(Offset(0.60f, 0.45f), 0.25f, colors.inversePrimary.copy(alpha = 0.5f)),
        )
        for ((at, r, c) in blobs) {
            val center = Offset(at.x * size.width, at.y * size.height)
            val radius = r * m
            drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center, radius), radius, center)
        }
    }
}

/** How the glass looks: set from settings, read by every glass surface. */
data class GlassStyle(
    /** 0 = frosted and tinted, 1 = nearly clear. */
    val clarity: Float = 0.5f,
    /** Blur multiplier. */
    val blur: Float = 1f,
    /** How much the edges bend (multiplier). */
    val bend: Float = 1f,
    /** Rainbow fringes where the glass bends. */
    val rainbow: Boolean = false,
    /** Apple's rules: glass only for navigation and controls; content (cards, lists, fields) stays solid. */
    val faithful: Boolean = false,
    /** The scatter of shapes behind the glass; off leaves a plain background. */
    val shapes: Boolean = true,
    /** Dialogs, sheets and menus as glass. */
    val popups: Boolean = true,
    /** The thin shine along glass edges. Off, only the tab bar and mini player keep it. */
    val highlights: Boolean = true,
    /** Material 3 Expressive matte frosted glass instead of bendy liquid glass. */
    val frosted: Boolean = false,
    /** High-quality un-capped blur (heavier on GPU/battery). */
    val hqBlur: Boolean = false,
)

/** True while a page (the full player) covers the tabs, so hidden animations can pause. */
val LocalTabsCovered = compositionLocalOf { false }

/** When true, the bouncing Expressive shapes run behind every page instead of only Home. */
val LocalLiveBackground = compositionLocalOf { false }

/**
 * Part of the app with liquid glass turned off (Liquid glass → Where): the usual solid Material 3
 * look, no glass and no shapes behind it, while the rest of the app stays glass.
 */
@Composable
fun PlainInGlass(plain: Boolean, floor: Boolean = false, content: @Composable () -> Unit) {
    if (!plain || LocalLiquidGlass.current == null) {
        content()
        return
    }
    val base = LocalGlassBase.current
    // Over a song's backdrop the page stays see-through (as it is with glass off), so the cover shows.
    val song = LocalSongBackdrop.current?.showing == true
    val page = if (song) Color.Transparent else base
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(surface = page, background = page),
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
    ) {
        CompositionLocalProvider(
            LocalLiquidGlass provides null,
            com.rigatoni534.pastaplayer.ui.glass.LocalGlassFallback provides false,
            LocalGlassBase provides Color.Transparent,
        ) {
            // A solid floor (with the song's backdrop, if one is showing), so the glass wallpaper
            // and anything else behind can't show through.
            if (floor) androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.fillMaxSize().pageFloor(),
            ) { content() } else content()
        }
    }
}

object GlassLook {
    var style by mutableStateOf(GlassStyle())
}

/** Room the floating glass tab bar takes at the bottom, for lists to scroll clear of it. */
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

/** The app's own background color under the glass (surfaces are see-through in glass mode). */
val LocalGlassBase = compositionLocalOf { Color.Transparent }

/**
 * The app with liquid glass: its usual solid background recorded for the glass to read, the app
 * on top with see-through backgrounds, and [LocalLiquidGlass] set so cards and bars turn to glass.
 */
@Composable
fun LiquidGlassRoot(enabled: Boolean, inside: @Composable () -> Unit) {
    // Turning glass on or off moves the app in or out of the glass; it stays on the page it was on.
    val latest by androidx.compose.runtime.rememberUpdatedState(inside)
    val content = remember { androidx.compose.runtime.movableContentOf { latest() } }
    if (!enabled) {
        content()
        return
    }
    val scheme = MaterialTheme.colorScheme
    val liveBg = LocalLiveBackground.current
    val liveShapes = remember { Look() }
    val songShowing = LocalSongBackdrop.current?.showing == true
    val song = songBackdropLook()
    val spots = if (liveBg) null else glassWallpaperLook()
    val backdrop = rememberPageBackdrop {
        drawRect(scheme.surface)
        song?.invoke(this)
        if (liveBg) liveShapes.draw(this) else spots?.invoke(this)
    }
    // Everything on screen, for popups to bend: they float over the whole app.
    val appLayer = rememberLayerBackdrop()
    val overlays = remember { GlassOverlayHost() }
    Box(Modifier.fillMaxSize()) {
        // Copying the whole app every frame is costly, so it's only recorded while a popup needs it.
        val recordApp = overlays.entries.isNotEmpty()
        Box(Modifier.fillMaxSize().then(if (recordApp) Modifier.layerBackdrop(appLayer) else Modifier)) {
            Box(Modifier.fillMaxSize().pageBackdrop(backdrop).background(scheme.surface).songBackdrop().then(if (liveBg) Modifier else Modifier.glassWallpaper())) {
                if (liveBg) {
                    com.rigatoni534.pastaplayer.home.BouncingShapes(
                        Modifier.fillMaxSize(),
                        config = com.rigatoni534.pastaplayer.home.ExpressiveConfig.Home.copy(opacity = if (songShowing) 0.7f else 1.45f),
                        running = !LocalTabsCovered.current,
                        look = liveShapes,
                    )
                }
            }
            MaterialTheme(
                colorScheme = scheme.copy(background = Color.Transparent, surface = Color.Transparent),
                motionScheme = MaterialTheme.motionScheme,
                shapes = MaterialTheme.shapes,
                typography = MaterialTheme.typography,
            ) {
                CompositionLocalProvider(
                    LocalLiquidGlass provides backdrop,
                    LocalGlassBase provides scheme.surface,
                    LocalGlassOverlay provides overlays,
                    content = content,
                )
            }
        }
        CompositionLocalProvider(LocalGlassBase provides scheme.surface, LocalAppBackdrop provides appLayer) {
            for (entry in overlays.entries) androidx.compose.runtime.key(entry) { entry.content() }
        }
    }
}

/** Popups shown over the whole app in glass mode, so their glass can bend everything behind. */
class GlassOverlayHost {
    val entries = androidx.compose.runtime.mutableStateListOf<GlassOverlayEntry>()
}

class GlassOverlayEntry {
    var content: @Composable () -> Unit by mutableStateOf({})
}

val LocalGlassOverlay = compositionLocalOf<GlassOverlayHost?> { null }

/** The whole app, recorded for popups (set only inside popups). */
val LocalAppBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Shows [content] over the whole app while this is in composition (glass mode only). Returns
 * false when there's no glass app to float over, so the caller falls back to a real dialog.
 */
@Composable
fun glassOverlay(content: @Composable () -> Unit): Boolean {
    val host = LocalGlassOverlay.current ?: return false
    if (LocalLiquidGlass.current == null || !GlassLook.style.popups) return false
    val entry = remember { GlassOverlayEntry() }
    val latest by androidx.compose.runtime.rememberUpdatedState(content)
    androidx.compose.runtime.SideEffect { entry.content = { latest() } }
    androidx.compose.runtime.DisposableEffect(host) {
        host.entries += entry
        onDispose { host.entries -= entry }
    }
    return true
}

/**
 * A still scatter of Material shapes, painted behind every page in glass mode so the glass always
 * has something to bend. The same spots every time, so every copy lines up.
 */
@Composable
fun Modifier.glassWallpaper(): Modifier = glassWallpaperLook()?.let { drawBehind(it) } ?: this

@Composable
fun glassWallpaperLook(): (DrawScope.() -> Unit)? {
    // Hidden in settings: the page stays plain and the glass only bends what's on it.
    // Apple's apps keep their own plain backgrounds; and the shapes can be turned off.
    if (LocalLiveBackground.current || GlassLook.style.faithful || !GlassLook.style.shapes) return null
    val c = MaterialTheme.colorScheme
    val palette = listOf(c.primaryContainer, c.tertiaryContainer, c.secondaryContainer, c.primary, c.tertiary)
    // Over a song's backdrop the shapes step back, so the cover shows through.
    val song = LocalSongBackdrop.current?.showing == true
    val strength by animateFloatAsState(if (song) 0.22f else 0.8f, MaterialTheme.motionScheme.slowEffectsSpec(), label = "wallpaper")
    val still = remember { Still() }
    val cut = remember { WallpaperPaths() }
    return {
        val u = minOf(size.width, size.height)
        fun DrawScope.spots() {
            val paths = cut.at(u)
            WallpaperSpots.forEachIndexed { i, spot ->
                val px = spot.size * u
                translate(spot.x * size.width - px / 2, spot.y * size.height - px / 2) {
                    rotate(spot.rot, pivot = Offset(px / 2, px / 2)) {
                        drawPath(paths[i], palette[spot.color].copy(alpha = strength))
                    }
                }
            }
        }
        // Not worth keeping while it's still fading.
        if (strength == 0.22f || strength == 0.8f) still.draw(this, palette to strength) { spots() } else spots()
    }
}

/** The spots' outlines, for the last size of screen they were wanted at. */
private class WallpaperPaths {
    private var unit = 0f
    private var paths = emptyList<androidx.compose.ui.graphics.Path>()

    fun at(u: Float): List<androidx.compose.ui.graphics.Path> {
        if (u != unit) {
            unit = u
            paths = WallpaperSpots.map { spot ->
                val px = spot.size * u
                Polygons[spot.shape].toPath().apply {
                    transform(android.graphics.Matrix().apply { setScale(px, px) })
                }.asComposePath()
            }
        }
        return paths
    }
}

private class WallpaperSpot(val x: Float, val y: Float, val size: Float, val rot: Float, val shape: Int, val color: Int)

private val WallpaperSpots = listOf(
    WallpaperSpot(0.06f, 0.07f, 0.42f, 15f, 0, 0),
    WallpaperSpot(0.86f, 0.15f, 0.30f, -20f, 2, 3),
    WallpaperSpot(0.50f, 0.22f, 0.22f, 30f, 8, 4),
    WallpaperSpot(0.20f, 0.33f, 0.36f, 40f, 4, 1),
    WallpaperSpot(0.92f, 0.42f, 0.40f, 10f, 1, 2),
    WallpaperSpot(0.10f, 0.56f, 0.34f, -30f, 5, 4),
    WallpaperSpot(0.60f, 0.60f, 0.28f, 25f, 9, 0),
    WallpaperSpot(0.88f, 0.74f, 0.38f, -10f, 3, 1),
    WallpaperSpot(0.25f, 0.81f, 0.40f, 60f, 6, 3),
    WallpaperSpot(0.70f, 0.94f, 0.34f, 5f, 10, 2),
    WallpaperSpot(0.04f, 0.97f, 0.30f, -45f, 7, 0),
)

/** True when surfaces should be glass instead of solid. */
val liquidGlassOn: Boolean @Composable get() = LocalLiquidGlass.current != null

/** A surface's color in liquid glass mode: clear, since [liquidGlass] paints it. */
@Composable
fun glassColor(color: Color): Color = if (com.rigatoni534.pastaplayer.ui.glass.glassActive() && !GlassLook.style.faithful) Color.Transparent else color

/** The light catching a pane's rim from the top left, like iOS glass: specular, not an outline. */
val PaneHighlight = Highlight(width = 1.dp, alpha = 0.6f)

/**
 * The tint a pane of glass uses for [color]: the app's plain container greys and browns become a
 * thin neutral smoke (so the glass reads as clear, not dirty), while real accent colours stay.
 */
@Composable
fun paneTint(color: Color): Pair<Color, Float> {
    val c = MaterialTheme.colorScheme
    val plain = color == c.surface || color == c.background || color == c.surfaceVariant ||
        color == c.surfaceContainerLowest || color == c.surfaceContainerLow || color == c.surfaceContainer ||
        color == c.surfaceContainerHigh || color == c.surfaceContainerHighest || color == c.surfaceBright || color == c.surfaceDim
    return if (plain) LocalGlassBase.current.takeIf { it != Color.Transparent }.let { (it ?: c.surface) to 0.28f }
    else color to 0.5f
}

/** How much of a tint survives at a given clarity: 1.35 at Frosted down to 0.65 at Crystal. */
fun clarityScale(clarity: Float): Float = 1.35f - 0.7f * clarity

/**
 * Glass over [backdrop] in [shape], following the user's [GlassLook]: blurred, bent at the
 * edges and tinted with [tint]. No outline unless [highlight] is given.
 */
fun Modifier.glassOver(
    backdrop: Backdrop,
    shape: Shape,
    tint: Color,
    tintAlpha: Float = 0.38f,
    blur: Dp = 3.dp,
    refraction: Dp = 14.dp,
    highlight: Highlight? = null,
    layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)? = null,
    respectClarity: Boolean = true,
    sheen: Boolean = false,
    /** Keeps the edge shine even with Edge highlights off (the tab bar and mini player). */
    keepHighlight: Boolean = false,
    /** A popup has words over other words: it stays blurred and tinted enough to read, however clear the glass is. */
    popup: Boolean = false,
): Modifier {
    val look = GlassLook.style.let { if (popup) it.copy(blur = it.blur.coerceAtLeast(0.75f)) else it }
    // The lens only knows rounded rectangles; other shapes (a cookie key, say) skip the bend.
    val bends = !look.frosted && shape is CornerBasedShape && look.bend > 0.01f
    val effectiveBlur = if (look.frosted) maxOf(blur, 22.dp) else blur
    val rawBlur = effectiveBlur.value * look.blur
    val scaledBlur = (if (look.hqBlur) rawBlur * 1.3f else rawBlur.coerceAtMost(32f)).dp
    val alpha = (tintAlpha * (if (respectClarity) clarityScale(look.clarity) else 1f)).coerceIn(if (popup) 0.5f else 0f, 1f)
    val shine = if (look.frosted) null else (highlight ?: if (sheen || look.faithful) PaneHighlight else null)?.takeIf { look.highlights || keepHighlight }
    quickGlass(backdrop, shape, tint.copy(alpha = tint.alpha * alpha), effectiveBlur, if (look.frosted) 0.dp else refraction, look, shine, layerBlock)?.let {
        return if (look.frosted) it.frostFinish(shape) else it
    }
    val drawn = drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            val b = scaledBlur.toPx()
            if (b > 0.1f) blur(b)
            if (bends) lens(refraction.toPx() * look.bend, refraction.toPx() * 2f * look.bend, chromaticAberration = look.rainbow)
        },
        highlight = shine?.let { h -> { h } },
        shadow = null,
        layerBlock = layerBlock,
        onDrawSurface = {
            if (alpha > 0f) drawRect(tint.copy(alpha = tint.alpha * alpha))
        },
    )
    return if (look.frosted) drawn.frostFinish(shape) else drawn
}

/** Liquid glass in [shape] over the app's backdrop. Does nothing when it's off. */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    tint: Color = MaterialTheme.colorScheme.surfaceContainer,
    tintAlpha: Float = 0.38f,
    blur: Dp = 3.dp,
    refraction: Dp = 14.dp,
): Modifier {
    val backdrop = LocalLiquidGlass.current ?: return this
    return glassOver(backdrop, shape, tint, tintAlpha, blur, refraction)
}

/** Shorthands for the common glass pieces. */
object LiquidGlassShapes {
    /** A card or grouped row. */
    @Composable
    fun Modifier.glass(shape: Shape): Modifier =
        if (com.rigatoni534.pastaplayer.ui.glass.glassActive() && !GlassLook.style.faithful) {
            paneTint(MaterialTheme.colorScheme.surfaceContainer).let { (t, a) -> glassFill(shape, t, a, refraction = 22.dp, semantic = false) }
        } else this
}

/**
 * A floating glass tab bar, like iOS 26: a capsule of glass over the page, with a smaller
 * glass pill on the picked tab. The pill stretches like a drop of liquid as it moves, and you
 * can grab it and slide it along: it lifts and magnifies under your finger, then settles on
 * the nearest tab. [backdrop] is the page under the bar.
 */
@Composable
fun GlassTabBar(
    backdrop: Backdrop,
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Down the side instead of along the bottom (a wide window). */
    vertical: Boolean = false,
    item: @Composable (index: Int, selected: Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    // Where the pill is, in tabs (0 = first tab). Fractions while it slides.
    val pos = remember { Animatable(selected.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    // Calm, the pill is just there.
    val calm = isCalm(LocalMotion.current)
    val settle: AnimationSpec<Float> = if (calm) snap() else bouncy(0.6f, 360f)
    val caught: AnimationSpec<Float> = if (calm) snap() else bouncy(0.7f, 900f)
    LaunchedEffect(selected) { if (!dragging) pos.animateTo(selected.toFloat(), settle) }
    // Held: the pill swells up and bends more, like a lens lifted off the bar.
    val lift by animateFloatAsState(if (dragging) 1f else 0f, bouncy(0.5f, 500f), label = "pillLift")
    val shown = pos.value.roundToInt().coerceIn(0, count - 1)
    Box(if (vertical) modifier else modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp)) {
        BoxWithConstraints(
            Modifier
                .then(if (vertical) Modifier.width(76.dp).height(74.dp * count) else Modifier.fillMaxWidth().height(64.dp))
                .glassOver(backdrop, CircleShape, colors.surfaceContainer, tintAlpha = 0.5f, blur = 8.dp, refraction = 20.dp, highlight = Highlight(alpha = 0.3f), keepHighlight = true)
                .pointerInput(count, vertical) {
                    val tabPx = (if (vertical) size.height else size.width) / count.toFloat()
                    fun release() {
                        val t = pos.value.roundToInt().coerceIn(0, count - 1)
                        dragging = false
                        scope.launch { pos.animateTo(t.toFloat(), settle) }
                        if (t != selected) onSelect(t)
                    }
                    fun grab(at: Float) {
                        dragging = true
                        // The pill jumps to your finger.
                        scope.launch { pos.animateTo((at / tabPx - 0.5f).coerceIn(0f, count - 1f), caught) }
                    }
                    fun slide(by: Float) {
                        scope.launch { pos.snapTo((pos.value + by / tabPx).coerceIn(-0.25f, count - 0.75f)) }
                    }
                    if (vertical) detectVerticalDragGestures({ grab(it.y) }, ::release, ::release) { change, dy ->
                        change.consume()
                        slide(dy)
                    } else detectHorizontalDragGestures({ grab(it.x) }, ::release, ::release) { change, dx ->
                        change.consume()
                        slide(dx)
                    }
                },
        ) {
            val w = if (vertical) maxWidth else maxWidth / count
            val h = if (vertical) maxHeight / count else maxHeight
            // Stretch along the way it's going, faster = longer and thinner, like a drop of liquid.
            val stretch = (kotlin.math.abs(pos.velocity) * 0.07f).coerceAtMost(0.5f)
            val along = 1f + stretch + lift * 0.16f
            val across = 1f - stretch * 0.28f + lift * 0.16f
            val sx = if (vertical) across else along
            val sy = if (vertical) along else across
            Box(
                Modifier
                    .offset(x = if (vertical) 0.dp else w * pos.value, y = if (vertical) h * pos.value else 0.dp)
                    .size(w, h)
                    .padding(5.dp)
                    .glassOver(
                        // Tinted with primary container, so the picked tab (in primary) always stands out.
                        backdrop, CircleShape, colors.primaryContainer,
                        tintAlpha = 0.88f * (1f - lift * 0.5f), blur = 2.dp * (1f - lift), refraction = 12.dp + 10.dp * lift,
                        highlight = if (lift > 0.05f) Highlight(alpha = 0.5f * lift) else null,
                        keepHighlight = true,
                        layerBlock = {
                            scaleX = sx
                            scaleY = sy
                        },
                    ),
            )
            if (vertical) Column(Modifier.fillMaxSize()) {
                repeat(count) { i ->
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { item(i, i == shown) }
                }
            } else Row(Modifier.fillMaxSize()) {
                repeat(count) { i ->
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { item(i, i == shown) }
                }
            }
        }
    }
}
