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
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.highlight.Highlight
import org.jetbrains.skia.CubicResampler
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * A page's background, for the glass on it to bend. The usual way draws everything behind a pane
 * again for each one, and passes that from effect to effect: a dozen trips to the graphics card
 * for each pane, and Home has twenty. Here the background is painted once, small (which blurs it),
 * and every pane is drawn from that with a single effect that does it all.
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
            // The more blur, the smaller.
            val blur = 3f * density.density * GlassLook.style.blur
            val scale = if (blur < 1f) 0.5f else if (blur < 9f) 0.25f else 0.125f
            SmallPicture(px, scale, density, draw).also {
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

private class SmallPicture(size: IntSize, scale: Float, density: Density, draw: DrawScope.() -> Unit) {
    private val bitmap = picture(density, size, scale, draw).asSkiaBitmap()
    private val image = Image.makeFromBitmap(bitmap)

    /** In the page's own pixels, softly: this is the glass's blur. */
    val shader: Shader = image.makeShader(
        FilterTileMode.CLAMP, FilterTileMode.CLAMP, CubicResampler(1f, 0f),
        Matrix33.makeScale(size.width / bitmap.width.toFloat(), size.height / bitmap.height.toFloat()),
    )

    /** Another has taken its place. What's still being drawn with it holds on to what it needs. */
    fun done() {
        shader.close()
        image.close()
        bitmap.close()
    }
}

/** A pane of glass over [backdrop], if there's a quicker way to draw it than the usual. */
internal fun Modifier.quickGlass(
    backdrop: Backdrop, shape: Shape, tint: Color, refraction: Dp, look: GlassStyle, highlight: Highlight?, layerBlock: (GraphicsLayerScope.() -> Unit)?,
): Modifier? = if (backdrop !is SoftBackdrop) null
else (if (layerBlock != null) graphicsLayer(layerBlock) else this).then(PaneElement(backdrop, shape, tint, refraction * look.bend, look.rainbow, highlight?.width?.value ?: 0f, highlight?.alpha ?: 0f))

private data class PaneElement(
    val backdrop: SoftBackdrop, val shape: Shape, val tint: Color, val bend: Dp, val rainbow: Boolean, val rim: Float, val shine: Float,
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
    private val paint = Paint()

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val page = look.backdrop.at?.takeIf { it.isAttached } ?: return
        if (!coordinates.isAttached) return
        val now = page.localPositionOf(coordinates, Offset.Zero)
        if (now != at) {
            at = now
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val behind = look.backdrop.picture
        if (behind != null && size.width > 0f && size.height > 0f) {
            val outline = look.shape.createOutline(size, layoutDirection, this)
            val round: RoundRect? = when (outline) {
                is Outline.Rounded -> outline.roundRect
                is Outline.Rectangle -> RoundRect(outline.rect)
                is Outline.Generic -> null
            }
            // Only rounded rectangles have an edge to bend along that can be worked out.
            val bend = if (look.shape is CornerBasedShape) look.bend.toPx() else 0f
            RuntimeShaderBuilder(Pane).use { b ->
                b.child("page", behind.shader)
                b.uniform("at", at.x, at.y)
                b.uniform("size", size.width, size.height)
                if (round != null) b.uniform("corners", round.topLeftCornerRadius.x, round.topRightCornerRadius.x, round.bottomRightCornerRadius.x, round.bottomLeftCornerRadius.x)
                b.uniform("edged", if (round != null) 1f else 0f)
                b.uniform("bend", bend.coerceAtLeast(0f))
                b.uniform("rainbow", if (look.rainbow) 1f else 0f)
                b.uniform("tint", look.tint.red, look.tint.green, look.tint.blue, look.tint.alpha)
                b.uniform("rim", if (look.rim > 0f) ceil(look.rim * density) else 0f)
                b.uniform("shine", look.shine * 0.5f)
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
        }
        drawContent()
    }
}

/** What the glass library's blur, vibrancy, lens, tint and highlight do, in one. */
private val Pane: RuntimeEffect by lazy {
    RuntimeEffect.makeForShader(
        """
        uniform shader page;
        uniform float2 at;
        uniform float2 size;
        uniform float4 corners;
        uniform float edged;
        uniform float bend;
        uniform float rainbow;
        uniform float4 tint;
        uniform float rim;
        uniform float shine;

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
                shift = out_ * (1.0 - sqrt(max(1.0 - x * x, 0.0))) * bend * 2.0;
            }
            float2 from = at + p + shift;
            float3 color = page.eval(from).rgb;
            if (rainbow > 0.0) {
                float2 apart = shift * (q.x * q.y) / (middle.x * middle.y) * 0.75;
                color.r = page.eval(from + apart).r;
                color.b = page.eval(from - apart).b;
            }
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
}
