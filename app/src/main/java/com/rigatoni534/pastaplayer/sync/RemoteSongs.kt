package com.rigatoni534.pastaplayer.sync

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.playback.PlayerController
import okio.Buffer
import okio.FileSystem
import java.io.IOException

/**
 * Songs that stay on another device: the TV has none of its own, so it plays them, and gets their
 * covers and lyrics, from the device they're on. Their addresses are pastaplayer://device/song/number.
 * The PC version has its own (it only plays what it has).
 */
object RemoteSongs {
    private const val Scheme = "pastaplayer"

    private fun uri(peer: Peer, kind: String, id: Long): Uri = Uri.parse("$Scheme://${peer.id}/$kind/$id")

    /** [song], played from [peer]; null anywhere but on the TV (unless [stream]), or if that device doesn't have it itself. */
    fun item(peer: Peer, song: QueuedSong, stream: Boolean = false): MediaItem? {
        if (!(Device.isTv || stream) || song.id < 0) return null
        val key = song.key
        val at = uri(peer, "song", song.id)
        return MediaItem.Builder()
            .setMediaId("${peer.id}/${song.id}")
            .setUri(at)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(at).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(key.title)
                    .setArtist(ArtistNames.display(key.artist))
                    .setAlbumTitle(key.album)
                    .setArtworkUri(uri(peer, "cover", song.id))
                    .setDurationMs(key.durationMs.takeIf { it > 0 })
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setExtras(Bundle().apply { putString(PlayerController.ArtistTagKey, key.artist) })
                    .build(),
            )
            .build()
    }

    private class Place(val peer: Peer, val kind: String, val id: Long)

    private fun placeOf(uri: Uri?): Place? {
        if (uri?.scheme != Scheme) return null
        val (kind, id) = uri.pathSegments.takeIf { it.size == 2 } ?: return null
        return Place(Sync.node.peer(uri.host ?: return null) ?: return null, kind, id.toLongOrNull() ?: return null)
    }

    /** Its lyrics, if [item] is on another device. */
    suspend fun lyrics(item: MediaItem): String? = placeOf(item.requestMetadata.mediaUri)?.let { Sync.node.lyrics(it.peer, it.id) }

    /** Opens these addresses, and everything the player usually can. */
    @OptIn(UnstableApi::class)
    fun sources(context: Context): DataSource.Factory {
        val usual = DefaultDataSource.Factory(context)
        return DataSource.Factory { Source(usual.createDataSource()) }
    }

    @OptIn(UnstableApi::class)
    private class Source(private val usual: DataSource) : DataSource {
        private var answer: HttpAnswer? = null
        private var at: Uri? = null
        private var left = 0L
        private var elsewhere = false

        override fun addTransferListener(transferListener: TransferListener) = usual.addTransferListener(transferListener)

        override fun open(spec: DataSpec): Long {
            at = spec.uri
            elsewhere = spec.uri.scheme == Scheme
            if (!elsewhere) return usual.open(spec)
            val place = placeOf(spec.uri) ?: throw IOException("That device isn't paired any more")
            val a = Sync.node.file(place.peer, place.kind, place.id, spec.position)
            if (a.status !in 200..206) {
                a.close()
                throw IOException("${place.peer.name} said ${a.status}")
            }
            answer = a
            left = if (spec.length == C.LENGTH_UNSET.toLong()) a.length else minOf(spec.length, a.length)
            return left
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (!elsewhere) return usual.read(buffer, offset, length)
            if (length == 0) return 0
            if (left == 0L) return C.RESULT_END_OF_INPUT
            val n = answer!!.body.read(buffer, offset, minOf(length.toLong(), left).toInt())
            // Cut off halfway: the player asks again from here.
            if (n < 0) throw IOException("Cut off")
            left -= n
            return n
        }

        override fun getUri(): Uri? = if (elsewhere) at else usual.uri

        override fun close() {
            if (!elsewhere) return usual.close()
            answer?.close()
            answer = null
        }
    }

    /** An image loader that can open covers on other devices too. */
    fun images(context: PlatformContext): ImageLoader = ImageLoader.Builder(context).components {
        add(Fetcher.Factory<coil3.Uri> { uri, _, _ ->
            if (uri.scheme != Scheme) null else Fetcher {
                val place = placeOf(Uri.parse(uri.toString())) ?: return@Fetcher null
                val bytes = Sync.node.file(place.peer, place.kind, place.id).use { if (it.status == 200) it.bytes() else null } ?: throw IOException("No cover")
                SourceFetchResult(ImageSource(Buffer().apply { write(bytes) }, FileSystem.SYSTEM), null, coil3.decode.DataSource.NETWORK)
            }
        })
    }.build()
}
