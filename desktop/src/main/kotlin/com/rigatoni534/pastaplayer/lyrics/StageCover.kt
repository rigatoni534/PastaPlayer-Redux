package com.rigatoni534.pastaplayer.lyrics

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface
import com.rigatoni534.pastaplayer.music.FullCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image

/** The handwriting the artists' names are signed in: one the computer comes with. */
internal val signatureFont: FontFamily by lazy {
    listOf("Segoe Script", "Snell Roundhand", "Dancing Script", "URW Chancery L", "Z003")
        .firstNotNullOfOrNull { FontMgr.default.matchFamilyStyle(it, FontStyle.BOLD) }
        ?.let { FontFamily(Typeface(it)) } ?: FontFamily.Cursive
}

/** A song's cover for the stage to draw with, no more than about [size] pixels across. */
internal suspend fun stageCover(context: Context, songId: Long?, album: Uri?, size: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    val bytes = songId?.let { runCatching { FullCover(it, album).bytes(context) }.getOrNull() }
    val image = bytes?.let { runCatching { Image.makeFromEncoded(it) }.getOrNull() } ?: return@withContext null
    val by = minOf(1f, size.toFloat() / maxOf(image.width, image.height))
    Bitmap.scaled(image, (image.width * by).toInt().coerceAtLeast(1), (image.height * by).toInt().coerceAtLeast(1)).asImageBitmap()
}
