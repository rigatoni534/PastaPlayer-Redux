package com.rigatoni534.pastaplayer.music

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.size.Precision
import okio.Buffer
import okio.FileSystem

/**
 * A song's cover as it is in the file, in full. Android's own album covers ([album]) are scaled
 * down to about half the screen's width, so they're only for when the file has none.
 */
class FullCover(val songId: Long, val album: Uri?) {
    /** Songs of an album nearly always carry the same picture, so it's only read once. */
    private val key = "full-cover:${album ?: songId}"

    fun request(context: Context): ImageRequest = ImageRequest.Builder(context)
        .data(this)
        .fetcherFactory(Factory, FullCover::class)
        .memoryCacheKey(key)
        // As big as any phone's screen is wide; smaller covers stay as they are.
        .size(2_160)
        .precision(Precision.INEXACT)
        .build()

    /** Gets it ready, so it's there when it's shown. */
    fun load(context: Context) {
        SingletonImageLoader.get(context).enqueue(request(context))
    }

    private object Factory : Fetcher.Factory<FullCover> {
        override fun create(data: FullCover, options: Options, imageLoader: ImageLoader) = Fetcher { data.read(options.context) }
    }

    private fun read(context: Context): FetchResult? {
        val song = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
        val retriever = MediaMetadataRetriever()
        val inside = try {
            retriever.setDataSource(context, song)
            retriever.embeddedPicture
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
        val bytes = inside ?: album?.let { context.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } } ?: return null
        return SourceFetchResult(ImageSource(Buffer().apply { write(bytes) }, FileSystem.SYSTEM), null, DataSource.DISK)
    }
}
