package com.rigatoni534.pastaplayer.music

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import org.jetbrains.skia.Image

private fun ByteArray.fetched(): FetchResult = SourceFetchResult(ImageSource(Buffer().apply { write(this@fetched) }, FileSystem.SYSTEM), null, DataSource.DISK)

/** Teaches the image loader to open the app's cover addresses. */
fun setUpCovers() = SingletonImageLoader.setSafe { context ->
    ImageLoader.Builder(context).components {
        add(Fetcher.Factory<Uri> { uri, _, _ -> Fetcher { checkNotNull(MusicSource.picture(uri)) { "No cover" }.fetched() } })
        add(Keyer<Uri> { uri, _ -> uri.toString() })
    }.build()
}

suspend fun coverPixels(@Suppress("UNUSED_PARAMETER") context: Context, cover: Uri, size: Int): Bitmap? = withContext(Dispatchers.IO) {
    val image = MusicSource.picture(cover)?.let { runCatching { Image.makeFromEncoded(it) }.getOrNull() } ?: return@withContext null
    val by = size.toFloat() / minOf(image.width, image.height)
    Bitmap.scaled(image, (image.width * by).toInt().coerceAtLeast(1), (image.height * by).toInt().coerceAtLeast(1))
}

/** A song's own cover, in full. */
class FullCover(val songId: Long, val album: Uri?) {
    private val key = "full-cover:${album ?: songId}"

    fun request(@Suppress("UNUSED_PARAMETER") context: Context): ImageRequest = ImageRequest.Builder(PlatformContext.INSTANCE)
        .data(this)
        .fetcherFactory(Factory, FullCover::class)
        .memoryCacheKey(key)
        .size(2_160)
        .precision(Precision.INEXACT)
        .build()

    fun load(context: Context) {
        SingletonImageLoader.get(PlatformContext.INSTANCE).enqueue(request(context))
    }

    private object Factory : Fetcher.Factory<FullCover> {
        override fun create(data: FullCover, options: Options, imageLoader: ImageLoader) = Fetcher { data.read()?.fetched() }
    }

    private fun read(): ByteArray? =
        MusicSource.file(Uri.parse("content://media/external/audio/media/$songId"))?.let(MusicSource::inside) ?: album?.let(MusicSource::picture)
}
