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
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playback.PlayerController
import okio.Buffer
import okio.FileSystem
import java.io.File
import java.io.IOException

/**
 * Songs that stay on another device: the TV has none of its own, so it plays them, and gets their
 * covers and lyrics, from the device they're on. Their addresses are pastaplayer://device/song/number.
 * The PC version has its own (it only plays what it has).
 */
object RemoteSongs {
    private const val Scheme = "pastaplayer"

    private const val SavedMark = "saved"

    /** What's saved on this TV; null anywhere else. */
    var saved: SavedStore? = null
        private set
    private var covers: Covers? = null

    /** Gets ready what the TV keeps: the saved songs and the covers. */
    @Synchronized
    fun keep(context: Context) {
        if (!Device.isTv || saved != null) return
        val app = context.applicationContext
        // Never part of a backup: the songs are on the other devices anyway.
        saved = SavedStore(File(app.noBackupFilesDir, "saved"))
        covers = Covers(CoverCache(File(app.cacheDir, "covers")))
    }

    /** A device's answering again: its covers needn't wait any longer. */
    fun answering(device: String) {
        covers?.gate?.worked(device)
    }

    /** A song that's saved (or about to be) says so in its address, to be played from here. */
    private fun uri(device: String, kind: String, id: Long, key: SongKey): Uri {
        val n = saved?.match(key)?.n
        return Uri.parse("$Scheme://$device/$kind/$id" + if (n == null) "" else "?$SavedMark=$n")
    }

    /** The saved song an address names, if all of it is here. */
    private fun savedAt(uri: Uri?): Long? {
        if (uri?.scheme != Scheme) return null
        val n = uri.getQueryParameter(SavedMark)?.toLongOrNull() ?: return null
        return n.takeIf { saved?.get(it)?.done == true }
    }

    /** Whether [item] plays from this TV's own storage. */
    fun isSaved(item: MediaItem): Boolean = savedAt(item.requestMetadata.mediaUri) != null

    /** [song], played from [peer]; null anywhere but on the TV (unless [stream]), or if that device doesn't have it itself. */
    fun item(peer: Peer, song: QueuedSong, stream: Boolean = false): MediaItem? {
        if (!(Device.isTv || stream) || song.id < 0) return null
        return build(peer.id, song.id, song.key)
    }

    /** The song at [from] ("device/number"), whether or not that device is still around. */
    fun itemAt(from: String, key: SongKey): MediaItem? = from.substringAfter('/').toLongOrNull()?.let { build(from.substringBefore('/'), it, key) }

    /** Its cover's address. */
    fun coverAt(from: String, key: SongKey): Uri? = from.substringAfter('/').toLongOrNull()?.let { uri(from.substringBefore('/'), "cover", it, key) }

    private fun build(device: String, id: Long, key: SongKey): MediaItem {
        val at = uri(device, "song", id, key)
        return MediaItem.Builder()
            .setMediaId("$device/$id")
            .setUri(at)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(at).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(key.title)
                    .setArtist(ArtistNames.display(key.artist))
                    .setAlbumTitle(key.album)
                    .setArtworkUri(uri(device, "cover", id, key))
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
    suspend fun lyrics(item: MediaItem): String? {
        val at = item.requestMetadata.mediaUri
        savedAt(at)?.let { n -> return saved?.lyrics(n)?.takeIf { it.isFile }?.readText() }
        return placeOf(at)?.let { Sync.node.lyrics(it.peer, it.id) }
    }

    /** Opens these addresses, and everything the player usually can. */
    @OptIn(UnstableApi::class)
    fun sources(context: Context): DataSource.Factory {
        keep(context)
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
            // Saved here: from the file, whoever's around.
            val file = savedAt(spec.uri)?.let { saved?.song(it) }
            if (file != null) {
                elsewhere = false
                return usual.open(spec.withUri(Uri.fromFile(file)))
            }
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

    /** Songs to be saved, from the devices they're on. Works with older versions of those too. */
    val saving = object : SaveSource {
        private fun place(from: String, kind: String): Place =
            placeOf(Uri.parse("$Scheme://${from.substringBefore('/')}/$kind/${from.substringAfter('/')}")) ?: throw NotThere()

        override fun open(from: String, at: Long): SavePart {
            val place = place(from, "song")
            val a = Sync.node.file(place.peer, place.kind, place.id, at)
            val total = when (a.status) {
                200 -> a.length
                206 -> a.headers["content-range"]?.substringAfterLast('/')?.toLongOrNull() ?: 0L
                else -> {
                    a.close()
                    if (a.status == 404) throw NotThere()
                    if (a.status == 416) throw FileChanged()
                    throw IOException("${place.peer.name} said ${a.status}")
                }
            }
            return SavePart(total, if (a.status == 206) at else 0L, a.body, a::close)
        }

        override fun cover(from: String): ByteArray? {
            val place = place(from, "cover")
            return Sync.node.file(place.peer, place.kind, place.id).use {
                if (it.status == 200) it.bytes() else if (it.status == 404) null else throw IOException("${place.peer.name} said ${it.status}")
            }
        }

        override suspend fun lyrics(from: String): String? = place(from, "song").let { Sync.node.lyrics(it.peer, it.id) }
    }

    /** An image loader that can open covers on other devices too. */
    fun images(context: PlatformContext): ImageLoader = ImageLoader.Builder(context).components {
        add(Fetcher.Factory<coil3.Uri> { uri, _, _ ->
            if (uri.scheme != Scheme) null else Fetcher {
                val at = Uri.parse(uri.toString())
                val n = savedAt(at)
                val bytes = if (n != null) {
                    saved?.cover(n)?.takeIf { it.isFile }?.readBytes() ?: throw NoCover()
                } else {
                    val place = placeOf(at) ?: return@Fetcher null
                    fun ask() = Sync.node.file(place.peer, place.kind, place.id).use { if (it.status == 200) it.bytes() else null }
                    covers?.get(place.peer.id, "${place.peer.id}-${place.id}", ::ask) ?: ask() ?: throw NoCover()
                }
                SourceFetchResult(ImageSource(Buffer().apply { write(bytes) }, FileSystem.SYSTEM), null, coil3.decode.DataSource.NETWORK)
            }
        })
    }.build()
}
