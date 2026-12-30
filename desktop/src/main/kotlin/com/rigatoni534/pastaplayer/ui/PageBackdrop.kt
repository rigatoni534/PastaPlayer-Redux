package com.rigatoni534.pastaplayer.ui

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.highlight.Highlight
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * A page's background, for the glass on it to bend. The usual way draws everything behind a pane
 * again for each one, and passes that from effect to effect: a dozen trips to the graphics card
 * for each pane, and Home has twenty. Here the background is painted once, small (which blurs it),
 * and every pane is drawn from that with a single effect that does it all. Glass over what's on a
 * page (the mini player) has that drawn again and blurred, and then the same effect.
 *
 * Every kind of effect also takes the graphics card's driver a while to prepare, the first time
 * it's drawn, with the window standing still. So as few kinds as possible, and simple ones.
 */

/** The background that [draw] paints. It's painted again when something it read has changed. */
@Composable
fun rememberPageBackdrop(draw: DrawScope.() -> Unit): Backdrop {
    val density = LocalDensity.current
    return remember { SoftBackdrop() }.also { b ->
        SideEffect {
            b.draw = draw
            b.density = density
        }
    }
}

/** Whether [this] only knows the background itself, and not what's on it (a cover, words). */
val Backdrop.isSoft: Boolean get() = this is SoftBackdrop

/** This is where [backdrop] is on screen. */
fun Modifier.pageBackdrop(backdrop: Backdrop): Modifier = if (backdrop is SoftBackdrop) onGloballyPositioned(backdrop::place) else this

private class SoftBackdrop : Backdrop {
    var draw by mutableStateOf<DrawScope.() -> Unit>({})
    var density by mutableStateOf(Density(1f))
    var size by mutableStateOf(IntSize.Zero)
        private set
    var at: LayoutCoordinates? = null
        private set

    private var last: SmallPicture? = null

    /** The background as it is now. */
    val picture: SmallPicture? by derivedStateOf {
        val px = size
        if (px.width <= 0 || px.height <= 0) null else {
            // The more blur, the smaller. Cap offscreen size on high-DPI displays so CPU
            // rasterization and GPU uploads stay fast without changing the glass look.
            val style = GlassLook.style
            val hq = style.hqBlur
            val baseBlur = if (style.frosted) 22f else 6f
            val rawBlurPx = baseBlur * density.density * style.blur
            val blurPx = if (hq) rawBlurPx * 1.3f else rawBlurPx.coerceAtMost(36f * density.density)
            val rawScale = if (hq) {
                if (blurPx < 4f) 0.75f else if (blurPx < 16f) 0.5f else 0.35f
            } else {
                if (blurPx < 4f) 0.5f else if (blurPx < 16f) 0.25f else 0.14f
            }
            val maxSide = if (hq) 720f else if (blurPx < 12f) 360f else 220f
            val capScale = maxSide / maxOf(px.width, px.height).toFloat()
            val scale = minOf(rawScale, capScale).coerceAtLeast(0.05f)
            SmallPicture(px, scale, density, blurPx, draw).also {
                last?.done()
                last = it
            }
        }
    }

    fun place(c: LayoutCoordinates) {
        at = c
        size = c.size
    }

    override val isCoordinatesDependent get() = true

    override fun DrawScope.drawBackdrop(density: Density, coordinates: LayoutCoordinates?, layerBlock: (GraphicsLayerScope.() -> Unit)?) {
        // Every pane over this is drawn by [quickGlass].
    }
}

private class SmallPicture(size: IntSize, scale: Float, density: Density, blurPx: Float, draw: DrawScope.() -> Unit) {
    private val bitmap = picture(density, size, scale, draw).asSkiaBitmap()
    private val image: Image = run {
        val raw = Image.makeFromBitmap(bitmap)
        val filter = cachedBlur(blurPx * scale)
        if (filter == null) raw else {
            val surface = Surface.makeRasterN32Premul(bitmap.width, bitmap.height)
            Paint().use { p ->
                p.imageFilter = filter
                surface.canvas.drawImage(raw, 0f, 0f, p)
            }
            raw.close()
            surface.makeImageSnapshot().also { surface.close() }
        }
    }

    val shader: Shader = image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR)

    /** How big one of its pixels is on the page. */
    val cell = Offset(size.width / bitmap.width.toFloat(), size.height / bitmap.height.toFloat())

    /** Another has taken its place. What's still being drawn with it holds on to what it needs. */
    fun done() {
        shader.close()
        image.close()
        bitmap.close()
    }
}

/** A pane of glass over [backdrop], if there's a quicker way to draw it than the usual. */
internal fun Modifier.quickGlass(
    backdrop: Backdrop, shape: Shape, tint: Color, blur: Dp, refraction: Dp, look: GlassStyle, highlight: Highlight?, layerBlock: (GraphicsLayerScope.() -> Unit)?,
): Modifier? = (if (layerBlock != null) graphicsLayer(layerBlock) else this).then(
    PaneElement(backdrop, shape, tint, blur * look.blur, refraction * look.bend, look.rainbow, highlight?.width?.value ?: 0f, highlight?.alpha ?: 0f),
)

private data class PaneElement(
    val backdrop: Backdrop, val shape: Shape, val tint: Color, val blur: Dp, val bend: Dp, val rainbow: Boolean, val rim: Float, val shine: Float,
) : ModifierNodeElement<PaneNode>() {
    override fun create() = PaneNode(this)

    override fun update(node: PaneNode) {
        node.look = this
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "quickGlass"
    }
}

private class PaneNode(var look: PaneElement) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var at = Offset.Zero
    private var here: LayoutCoordinates? = null
    private val paint = Paint()
    private var cachedOutline: Outline? = null
    private var cachedOutlineSize = androidx.compose.ui.geometry.Size.Zero
    private var cachedOutlineDir: androidx.compose.ui.unit.LayoutDirection? = null
    private var cachedOutlineShape: Shape? = null
    private var cachedEffect: RuntimeEffect? = null
    private var cachedBuilder: RuntimeShaderBuilder? = null

    override fun onDetach() {
        cachedBuilder?.close()
        cachedBuilder = null
        cachedEffect = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        here = coordinates
        val soft = look.backdrop as? SoftBackdrop
        val now = if (soft == null) coordinates.positionInRoot() else soft.at?.takeIf { it.isAttached }?.localPositionOf(coordinates, Offset.Zero) ?: return
        if (now != at) {
            at = now
            invalidateDraw()
        }
    }

    private fun DrawScope.outlineForCurrent(): Outline {
        val current = cachedOutline
        if (current != null && cachedOutlineSize == size && cachedOutlineDir == layoutDirection && cachedOutlineShape == look.shape) {
            return current
        }
        return look.shape.createOutline(size, layoutDirection, this).also {
            cachedOutline = it
            cachedOutlineSize = size
            cachedOutlineDir = layoutDirection
            cachedOutlineShape = look.shape
        }
    }

    override fun ContentDrawScope.draw() {
        if (size.width > 0f && size.height > 0f) {
            val soft = look.backdrop as? SoftBackdrop
            if (soft == null) overPage() else soft.picture?.let { overPicture(it) }
        }
        drawContent()
    }

    /** From the small picture. */
    private fun DrawScope.overPicture(behind: SmallPicture) {
        val outline = outlineForCurrent()
        val b = effect(if (look.rainbow) SoftRainbowPane else SoftPane, outline)
        b.child("page", behind.shader)
        b.uniform("at", at.x, at.y)
        b.uniform("cell", behind.cell.x, behind.cell.y)
        b.makeShader().use { shader ->
            paint.shader = shader
            drawIntoCanvas { canvas ->
                if (outline is Outline.Generic) canvas.nativeCanvas.drawPath(outline.path.asSkiaPath(), paint)
                // The effect smooths the corners itself.
                else canvas.nativeCanvas.drawRect(Rect.makeWH(size.width, size.height), paint)
            }
            paint.shader = null
        }
    }

    /** From what's on the page, drawn here again. */
    private fun DrawScope.overPage() {
        val outline = outlineForCurrent()
        val hq = GlassLook.style.hqBlur
        val blur = when {
            look.blur < 3.dp -> 0f
            // Fast mode quantizes and caps blur so Skia reuses cached ImageFilters and stays smooth.
            !hq && look.blur < 6.dp -> 3.dp.toPx()
            !hq && look.blur < 14.dp -> 10.dp.toPx()
            !hq -> (look.blur.value.coerceAtMost(28f)).dp.toPx()
            else -> look.blur.toPx() * 1.3f
        }
        val b = effect(if (look.rainbow) RainbowPane else PlainPane, outline)
        // The same strength as Compose makes of a blur that wide, cached by quantized sigma.
        val soft = cachedBlur(blur)
        ImageFilter.makeRuntimeShader(b, "page", soft).use { filter ->
            drawIntoCanvas { canvas ->
                val c = canvas.nativeCanvas
                val box = Rect.makeWH(size.width, size.height)
                val layerBounds = if (blur > 0f) box.inflate(blur * 1.5f) else box
                c.save()
                if (outline is Outline.Generic) c.clipPath(outline.path.asSkiaPath(), true) else c.clipRect(box)
                paint.imageFilter = filter
                c.saveLayer(layerBounds, paint)
                paint.imageFilter = null
                with(look.backdrop) { drawBackdrop(this@overPage, here?.takeIf { it.isAttached }, null) }
                c.restore()
                c.restore()
            }
        }
    }

    private fun DrawScope.effect(pane: RuntimeEffect, outline: Outline): RuntimeShaderBuilder {
        val round: RoundRect? = when (outline) {
            is Outline.Rounded -> outline.roundRect
            is Outline.Rectangle -> RoundRect(outline.rect)
            is Outline.Generic -> null
        }
        // Only rounded rectangles have an edge to bend along that can be worked out.
        val bend = if (look.shape is CornerBasedShape) look.bend.toPx() else 0f
        val b = if (cachedEffect === pane && cachedBuilder != null) {
            cachedBuilder!!
        } else {
            cachedBuilder?.close()
            RuntimeShaderBuilder(pane).also {
                cachedEffect = pane
                cachedBuilder = it
            }
        }
        b.uniform("size", size.width, size.height)
        if (round != null) b.uniform("corners", round.topLeftCornerRadius.x, round.topRightCornerRadius.x, round.bottomRightCornerRadius.x, round.bottomLeftCornerRadius.x)
        b.uniform("edged", if (round != null) 1f else 0f)
        b.uniform("bend", bend.coerceAtLeast(0f))
        b.uniform("tint", look.tint.red, look.tint.green, look.tint.blue, look.tint.alpha)
        b.uniform("rim", if (look.rim > 0f) ceil(look.rim * density) else 0f)
        b.uniform("shine", look.shine * 0.5f)
        return b
    }
}

private val BlurFilterCache = HashMap<Int, ImageFilter>()

private fun cachedBlur(blur: Float): ImageFilter? {
    if (blur <= 0f) return null
    val sigma = blur * 0.57735f + 0.5f
    val key = (sigma * 2f).roundToInt()
    return synchronized(BlurFilterCache) {
        BlurFilterCache.getOrPut(key) {
            ImageFilter.makeBlur(key / 2f, key / 2f, FilterTileMode.CLAMP)
        }
    }
}

private val SoftPane by lazy { pane(soft = true, rainbow = false) }
private val SoftRainbowPane by lazy { pane(soft = true, rainbow = true) }
private val PlainPane by lazy { pane(soft = false, rainbow = false) }
private val RainbowPane by lazy { pane(soft = false, rainbow = true) }

/** What the glass library's blur, vibrancy, lens, tint and highlight do, in one. */
private fun pane(soft: Boolean, rainbow: Boolean): RuntimeEffect =
    RuntimeEffect.makeForShader(
        """
        uniform shader page;
        uniform float2 size;
        uniform float4 corners;
        uniform float edged;
        uniform float bend;
        uniform float4 tint;
        uniform float rim;
        uniform float shine;

        ${if (soft) Softly else // (Past the window's edges there's nothing, which would darken what's blurred there.)
        "float3 pageAt(float2 p) { half4 c = page.eval(p); return float3(c.rgb / max(c.a, 0.004)); }"}

        // How far outside the edge a point is (inside is less than 0).
        float beyond(float2 p, float2 half_, float r) {
            float2 c = abs(p) - (half_ - float2(r));
            return length(max(c, 0.0)) - r + min(max(c.x, c.y), 0.0);
        }

        // The way out from there.
        float2 outward(float2 p, float2 half_, float r) {
            float2 c = abs(p) - (half_ - float2(r));
            if (c.x >= 0.0 || c.y >= 0.0) return sign(p) * normalize(max(c, 0.0) + float2(1e-5));
            float x = step(c.y, c.x);
            return sign(p) * float2(x, 1.0 - x);
        }

        half4 main(float2 p) {
            float2 middle = size * 0.5;
            float2 q = p - middle;
            float r = q.x >= 0.0 ? (q.y <= 0.0 ? corners.y : corners.z) : (q.y <= 0.0 ? corners.x : corners.w);
            float d = beyond(q, middle, r);
            float2 out_ = outward(q, middle, min(r * 1.5, min(middle.x, middle.y)));
            float2 shift = float2(0.0);
            if (bend > 0.0 && -d < bend) {
                float x = 1.0 + min(d, 0.0) / bend;
                shift = -out_ * (1.0 - sqrt(max(1.0 - x * x, 0.0))) * bend * 2.0;
            }
            float2 from = p + shift;
            float3 color = pageAt(from);
            ${if (rainbow) Rainbow else ""}
            color = clamp(mix(float3(dot(color, float3(0.213, 0.715, 0.072))), color, 1.5), 0.0, 1.0);
            color = mix(color, tint.rgb, tint.a);
            if (rim > 0.0 && edged > 0.0) {
                float lit = abs(dot(out_, float2(0.70711)));
                color = min(color + shine * lit * (1.0 - smoothstep(rim * 0.5, rim * 1.5, -d)), 1.0);
            }
            float cover = edged > 0.0 ? clamp(0.5 - d, 0.0, 1.0) : 1.0;
            return half4(half3(color) * cover, cover);
        }
        """.trimIndent(),
    )

/** The small picture, back at its own size without its pixels showing (B-splines, of four samples). */
private const val Softly = """
        uniform float2 at;
        uniform float2 cell;
        float3 pageAt(float2 p) {
            float2 s = (at + p) / cell - 0.5;
            float2 f = fract(s);
            float2 i = s - f;
            float2 e = 1.0 - f;
            float2 w1 = (4.0 - 3.0 * f * f * (2.0 - f)) / 6.0;
            float2 w3 = f * f * f / 6.0;
            float2 g0 = e * e * e / 6.0 + w1;
            float2 a = i - 0.5 + w1 / g0;
            float2 b = i + 1.5 + w3 / (1.0 - g0);
            float3 top = mix(page.eval(b).rgb, page.eval(float2(a.x, b.y)).rgb, g0.x);
            float3 low = mix(page.eval(float2(b.x, a.y)).rgb, page.eval(a).rgb, g0.x);
            return mix(top, low, g0.y);
        }
"""

private const val Rainbow = """
            float2 apart = shift * (q.x * q.y) / (middle.x * middle.y) * 0.75;
            color.r = pageAt(from + apart).r;
            color.b = pageAt(from - apart).b;
"""
