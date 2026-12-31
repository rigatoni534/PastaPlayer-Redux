package com.rigatoni534.pastaplayer.lyrics

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import com.rigatoni534.pastaplayer.music.FullCover
import com.rigatoni534.pastaplayer.music.coverPixels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The handwriting the artists' names are signed in. */
internal val signatureFont: FontFamily = FontFamily.Cursive

/** A song's cover for the stage to draw with, no more than about [size] pixels across. */
internal suspend fun stageCover(context: Context, songId: Long?, album: Uri?, size: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    // The picture in the file is the sharpest there is.
    val bytes = songId?.let { runCatching { FullCover(it, album).bytes(context) }.getOrNull() }
    val whole = bytes?.let {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(it, 0, it.size, options)
        var step = 1
        while (maxOf(options.outWidth, options.outHeight) / (step * 2) >= size) step *= 2
        BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = step })
    }
    // A song from another device only has an address for it.
    whole?.asImageBitmap() ?: album?.let { runCatching { coverPixels(context, it, size)?.asImageBitmap() }.getOrNull() }
}
