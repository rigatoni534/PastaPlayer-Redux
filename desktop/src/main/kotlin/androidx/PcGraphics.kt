package androidx.compose.ui.graphics

fun android.graphics.Path.asComposePath(): Path = toCompose()

fun android.graphics.Bitmap.asImageBitmap(): ImageBitmap = toCompose()

fun ImageBitmap.asAndroidBitmap(): android.graphics.Bitmap =
    IntArray(width * height).let { readPixels(it); android.graphics.Bitmap(width, height, it) }
