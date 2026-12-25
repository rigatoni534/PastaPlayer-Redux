package com.rigatoni534.pastaplayer.music

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap

/** A small copy of [cover] (about [size] pixels across) whose colours can be read, or null if there's none. */
suspend fun coverPixels(context: Context, cover: Uri, size: Int): Bitmap? {
    val request = ImageRequest.Builder(context).data(cover).size(size).allowHardware(false).build()
    return (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()
}
