@file:Suppress("UNUSED_PARAMETER", "unused")

package android.graphics

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaPath
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A picture whose pixels can be read and written, as ARGB numbers. */
class Bitmap(val width: Int, val height: Int, private val pixels: IntArray) {
    enum class Config { ARGB_8888 }

    fun copy(config: Config, mutable: Boolean) = Bitmap(width, height, pixels.copyOf())

    fun getPixels(out: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        for (row in 0 until h) pixels.copyInto(out, offset + row * stride, (y + row) * width + x, (y + row) * width + x + w)
    }

    fun setPixels(from: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        for (row in 0 until h) from.copyInto(pixels, (y + row) * width + x, offset + row * stride, offset + row * stride + w)
        image = null
    }

    private var image: ImageBitmap? = null

    /** For drawing with Compose. Made again only after the pixels have changed. */
    fun toCompose(): ImageBitmap = image ?: skia().asComposeImageBitmap().also { image = it }

    fun skia(): org.jetbrains.skia.Bitmap {
        val bytes = ByteBuffer.allocate(pixels.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asIntBuffer().put(pixels) }.array()
        return org.jetbrains.skia.Bitmap().apply {
            allocPixels(ImageInfo(this@Bitmap.width, this@Bitmap.height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
            installPixels(bytes)
            setImmutable()
        }
    }

    companion object {
        fun createBitmap(w: Int, h: Int, config: Config) = Bitmap(w, h, IntArray(w * h))
        fun createBitmap(pixels: IntArray, w: Int, h: Int, config: Config) = Bitmap(w, h, pixels.copyOf())
        fun createScaledBitmap(from: Bitmap, w: Int, h: Int, smooth: Boolean): Bitmap = scaled(Image.makeFromBitmap(from.skia()), w, h)

        /** [image], shrunk (or grown) to [w] × [h]. */
        fun scaled(image: Image, w: Int, h: Int): Bitmap {
            val out = org.jetbrains.skia.Bitmap().apply { allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL)) }
            org.jetbrains.skia.Canvas(out).drawImageRect(
                image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()),
                FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true,
            )
            val bytes = out.readPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), w * 4, 0, 0)!!
            val px = IntArray(w * h).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(it) }
            return Bitmap(w, h, px)
        }
    }
}

object Color {
    fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

    fun colorToHSV(color: Int, hsv: FloatArray) {
        java.awt.Color.RGBtoHSB((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF, hsv)
        hsv[0] *= 360f
    }

    fun HSVToColor(hsv: FloatArray): Int = java.awt.Color.HSBtoRGB(hsv[0] / 360f, hsv[1], hsv[2])
}

class Matrix {
    internal var m = org.jetbrains.skia.Matrix33.IDENTITY
    private fun after(next: org.jetbrains.skia.Matrix33) { m = next.makeConcat(m) }
    fun setScale(x: Float, y: Float) { m = org.jetbrains.skia.Matrix33.makeScale(x, y) }
    fun postScale(x: Float, y: Float): Boolean { after(org.jetbrains.skia.Matrix33.makeScale(x, y)); return true }
    fun postTranslate(x: Float, y: Float): Boolean { after(org.jetbrains.skia.Matrix33.makeTranslate(x, y)); return true }
    fun postRotate(degrees: Float, x: Float, y: Float): Boolean { after(org.jetbrains.skia.Matrix33.makeRotate(degrees, x, y)); return true }
    fun postRotate(degrees: Float): Boolean = postRotate(degrees, 0f, 0f)
}

/** An outline that can be moved about before Compose draws it. */
class Path(internal val compose: androidx.compose.ui.graphics.Path = androidx.compose.ui.graphics.Path()) {
    fun transform(by: Matrix) {
        val v = by.m.mat
        compose.transform(
            androidx.compose.ui.graphics.Matrix().apply {
                this[0, 0] = v[0]; this[1, 0] = v[1]; this[3, 0] = v[2]
                this[0, 1] = v[3]; this[1, 1] = v[4]; this[3, 1] = v[5]
            },
        )
    }

    fun toCompose() = compose
}

class PathMeasure(path: Path, closed: Boolean) {
    private val measure = org.jetbrains.skia.PathMeasure(path.compose.asSkiaPath(), closed)
    val length: Float get() = measure.length
    fun nextContour() = measure.nextContour()

    fun getPosTan(distance: Float, pos: FloatArray?, tan: FloatArray?): Boolean {
        val p = measure.getPosition(distance.coerceIn(0f, length)) ?: return false
        pos?.let { it[0] = p.x; it[1] = p.y }
        return true
    }
}
