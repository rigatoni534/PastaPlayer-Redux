@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.toPath
import coil3.SingletonImageLoader
import com.rigatoni534.pastaplayer.music.coverPixels
import com.rigatoni534.pastaplayer.sync.RemoteSongs

/**
 * Covers made small and cut to shape before they go to a widget: what a widget is sent has a size
 * limit, and rounded corners on pictures only work from Android 12.
 */
internal object WidgetArt {
    /** Pixels across: the cover that's on, and the little ones in lists and tiles. */
    const val Big = 320
    const val Small = 112

    private val cache = object : LruCache<String, Bitmap>(3 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** The cover at [art], [size] pixels square. Null if there's none. */
    suspend fun cover(context: Context, art: String, size: Int): Bitmap? {
        cache.get("$size:$art")?.let { return it }
        // The app's own loader, should this be the first thing to want one.
        SingletonImageLoader.setSafe { RemoteSongs.images(it) }
        val picture = runCatching { coverPixels(context, Uri.parse(art), size) }.getOrNull() ?: return null
        return square(picture, size).also { cache.put("$size:$art", it) }
    }

    /** The middle of [picture], [size] pixels square. */
    private fun square(picture: Bitmap, size: Int): Bitmap {
        val side = minOf(picture.width, picture.height)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val from = android.graphics.Rect((picture.width - side) / 2, (picture.height - side) / 2, (picture.width + side) / 2, (picture.height + side) / 2)
        Canvas(out).drawBitmap(picture, from, RectF(0f, 0f, size.toFloat(), size.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** [square] with rounded corners. */
    fun rounded(square: Bitmap, corner: Float = 0.14f): Bitmap {
        val size = square.width.toFloat()
        return cut(square, Path().apply { addRoundRect(RectF(0f, 0f, size, size), size * corner, size * corner, Path.Direction.CW) })
    }

    /** The Shape widget's cookie, filled with [square], or plain white (to be tinted) without one. */
    fun cookie(square: Bitmap?, size: Int = Big): Bitmap {
        val path = MaterialShapes.Cookie9Sided.toPath()
        val bounds = RectF().also { @Suppress("DEPRECATION") path.computeBounds(it, true) }
        path.transform(Matrix().apply { setRectToRect(bounds, RectF(0f, 0f, size.toFloat(), size.toFloat()), Matrix.ScaleToFit.CENTER) })
        return cut(square ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }, path)
    }

    private fun cut(square: Bitmap, path: Path): Bitmap {
        val out = Bitmap.createBitmap(square.width, square.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) })
        return out
    }
}
