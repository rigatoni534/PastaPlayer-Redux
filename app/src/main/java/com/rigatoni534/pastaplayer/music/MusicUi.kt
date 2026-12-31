@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.music

import androidx.compose.animation.core.animateDpAsState
import com.rigatoni534.pastaplayer.ui.popWhen
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.LocalWide
import androidx.compose.ui.graphics.FilterQuality
import com.rigatoni534.pastaplayer.ui.rememberSpin
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.graphicsLayer
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialShapes
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.rigatoni534.pastaplayer.ui.PlayingBars
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.pressedCorner
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.library.LocalLibrary
import com.rigatoni534.pastaplayer.library.SwipeSong
import com.rigatoni534.pastaplayer.library.playKey
import com.rigatoni534.pastaplayer.settings.LibraryDensity
import com.rigatoni534.pastaplayer.settings.RowPart
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.AddToPlaylist
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.ui.glass.Button
import com.rigatoni534.pastaplayer.ui.glass.DropdownMenu
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.Surface
import androidx.compose.foundation.layout.RowScope
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glass.glassFill
import com.rigatoni534.pastaplayer.ui.glassColor
import com.rigatoni534.pastaplayer.ui.glassPane
import com.rigatoni534.pastaplayer.ui.groupedShape
import com.rigatoni534.pastaplayer.ui.smartTap

/** The library as it is now, for a screen to show. */
@Composable
fun rememberLibrary(): LibraryState = MusicLibrary.state.collectAsStateWithLifecycle().value

/** An album cover, or a music note on a tinted square when there isn't one. */
@Composable
fun AlbumArt(
    uri: Uri?,
    modifier: Modifier = Modifier,
    shape: Shape = rounded(12.dp),
    iconSize: Dp = 24.dp,
    /** The same cover at its best, shown over the quick one as soon as it's there. */
    full: FullCover? = null,
) {
    // In glass mode a missing cover is a tinted lens instead of a flat square. Not while there's a cover
    // over it, though: bending what's behind takes work, and nobody would see it.
    var missing by remember(uri) { mutableStateOf(uri == null) }
    val fill = if (missing && glassActive() && !com.rigatoni534.pastaplayer.ui.GlassLook.style.faithful) {
        Modifier.glassFill(shape, MaterialTheme.colorScheme.secondaryContainer, 0.6f, refraction = 10.dp).clip(shape)
    } else {
        Modifier.clip(shape).background(MaterialTheme.colorScheme.secondaryContainer)
    }
    Box(modifier.then(fill), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.ms_music_note),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(iconSize),
        )
        if (uri != null) {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { missing = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (full != null) {
            val context = LocalContext.current
            AsyncImage(
                model = remember(full) { full.request(context) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * A song in a list: cover (or track number), title, artist and length, with a menu for
 * Play next and Add to queue. The song that's on is drawn in the accent colour.
 * In glass mode it's a pane of glass, grouped with its neighbours ([index] of [count]).
 * What else it shows, how tightly it's packed and what swiping it does are picked in the library's view options.
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showArt: Boolean = true,
    /** Shown before the length (the artist, by default); null for just the length. */
    subtitle: String? = song.artistText,
    index: Int = 0,
    count: Int = 1,
    /** On a playlist's page: takes the song out of it. */
    onRemove: (() -> Unit)? = null,
    /** After everything else (a playlist's handle, for moving the song). */
    end: @Composable () -> Unit = {},
) {
    val playing = PlayerController.currentSongId == song.id
    val accent = MaterialTheme.colorScheme.primary
    val host = LocalLibrary.current
    val shows = host.settings.rowShows
    val density = host.settings.libraryDensity
    val cover = when (density) {
        LibraryDensity.Compact -> 40.dp
        LibraryDensity.Normal -> 48.dp
        LibraryDensity.Roomy -> 56.dp
    }
    // Room for the album too in a wide window (unless it's that album's page, or already there).
    val column = showArt && LocalWide.current && RowPart.AlbumColumn in shows && subtitle != song.album
    val details = listOfNotNull(
        subtitle?.takeIf { it != song.artistText || RowPart.Artist in shows },
        song.album.takeIf { RowPart.Album in shows && subtitle != song.album && !column },
        formatDuration(song.durationMs).takeIf { RowPart.Length in shows },
        if (RowPart.Plays in shows) (host.plays[playKey(song.title, song.artist)] ?: 0).let { if (it == 1) "1 play" else "$it plays" } else null,
    ).joinToString(" · ")
    SwipeSong(song, modifier) { swiped ->
        ListRow(onClick, swiped, index, count, rowPadding(density)) {
            if (showArt && RowPart.Cover in shows) {
                Box(contentAlignment = Alignment.Center) {
                    AlbumArt(song.artUri, Modifier.size(cover))
                    // The song that's on gets little dancing bars over its cover.
                    if (playing) {
                        Box(Modifier.size(cover).clip(rounded(12.dp)).background(Color.Black.copy(alpha = 0.38f)), contentAlignment = Alignment.Center) {
                            PlayingBars(PlayerController.isPlaying, Color.White, Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
            } else if (!showArt || playing) {
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    if (playing) {
                        PlayingBars(PlayerController.isPlaying, accent, Modifier.size(18.dp))
                    } else {
                        Text(
                            if (song.track > 0) song.track.toString() else "–",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
            } else {
                Spacer(Modifier.width(4.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (playing) FontWeight.SemiBold else null,
                    color = if (playing) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (details.isNotEmpty()) Text(
                    details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (column) {
                Text(
                    song.album,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.7f).padding(horizontal = 16.dp),
                )
            }
            if (RowPart.Favorite in shows) RowHeart(song)
            SongMenu(song, onRemove)
            end()
        }
    }
}

/** How much room a row has above and below what's in it. */
internal fun rowPadding(density: LibraryDensity): Dp = when (density) {
    LibraryDensity.Compact -> 3.dp
    LibraryDensity.Normal -> 8.dp
    LibraryDensity.Roomy -> 13.dp
}

/** The favorite button in a song's row. */
@Composable
private fun RowHeart(song: Song) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val favorite = remember(song.id, Favorites.songs) { song.key in Favorites }
    IconButton(onClick = {
        haptics.tap()
        Favorites.set(context, song.key, !favorite)
    }) {
        Icon(
            painterResource(if (favorite) R.drawable.ms_favorite_fill else R.drawable.ms_favorite),
            contentDescription = if (favorite) "Remove ${song.title} from favorites" else "Add ${song.title} to favorites",
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp).popWhen(favorite, pops = favorite),
        )
    }
}

/**
 * A tappable row in a list. Plain normally; in glass mode each row is a pane of glass, with big
 * corners at the ends of its group and small ones between rows.
 */
@Composable
fun ListRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    /** Room above and below, see [rowPadding]. */
    padding: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val glass = glassActive()
    val press = remember { MutableInteractionSource() }
    val room by animateDpAsState(padding, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "rowRoom")
    // Expressive: a pressed row squishes a little and its corners round off.
    // Grouped like Settings (and Pastaboard): big corners at the ends of a list, small where rows meet.
    val shape = groupedShape(index, count, small = pressedCorner(press, 6.dp, 20.dp))
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .pressSquish(press, 0.97f)
            .then(if (glass) Modifier.glassPane(shape) else Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainer))
            .clip(shape)
            .smartTap(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = room.coerceAtLeast(0.dp)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun SongMenu(song: Song, onRemove: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ms_more_vert), contentDescription = "More for ${song.title}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Play next") },
                leadingIcon = { Icon(painterResource(R.drawable.ms_queue_play_next), null) },
                onClick = {
                    PlayerController.playNext(song)
                    open = false
                },
            )
            DropdownMenuItem(
                text = { Text("Add to queue") },
                leadingIcon = { Icon(painterResource(R.drawable.ms_queue_music), null) },
                onClick = {
                    PlayerController.addToQueue(song)
                    open = false
                },
            )
            DropdownMenuItem(
                text = { Text("Add to playlist") },
                leadingIcon = { Icon(painterResource(R.drawable.ms_playlist_add), null) },
                onClick = {
                    adding = true
                    open = false
                },
            )
            val favorite = open && song.key in Favorites
            DropdownMenuItem(
                text = { Text(if (favorite) "Remove from favorites" else "Add to favorites") },
                leadingIcon = { Icon(painterResource(if (favorite) R.drawable.ms_favorite_fill else R.drawable.ms_favorite), null) },
                onClick = {
                    Favorites.set(context, song.key, !favorite)
                    open = false
                },
            )
            if (onRemove != null) DropdownMenuItem(
                text = { Text("Remove from playlist") },
                leadingIcon = { Icon(painterResource(R.drawable.ms_close), null) },
                onClick = {
                    open = false
                    onRemove()
                },
            )
        }
    }
    if (adding) AddToPlaylist(song, onDismiss = { adding = false })
}

/**
 * A card for messages in place of a list (no permission, no music): a big, slowly turning
 * Material shape with an [icon] in it, then the title, the message and an optional action.
 */
@Composable
fun MessageCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ms_library_music,
    shape: RoundedPolygon = MaterialShapes.Cookie9Sided,
    action: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val spin = rememberSpin(true, periodMillis = 30_000)
    Surface(
        modifier = modifier.fillMaxWidth().glassPane(rounded(32.dp)),
        shape = rounded(32.dp),
        color = glassColor(c.surfaceContainer),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(112.dp)
                        .graphicsLayer { rotationZ = spin.value }
                        .clip(shape.toShape())
                        .background(c.primaryContainer),
                )
                Icon(painterResource(icon), null, tint = c.onPrimaryContainer, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
            if (action != null) {
                Spacer(Modifier.height(20.dp))
                action()
            }
        }
    }
}

/** Asks to read music. If Android won't ask again, sends the user to the app's settings instead. */
@Composable
fun PermissionCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) MusicLibrary.refresh(context) else refused = true
    }
    MessageCard(
        icon = R.drawable.ms_lock,
        shape = MaterialShapes.Sunny,
        title = "Find your music",
        body = if (refused) {
            "PastaPlayer needs to see the music on your phone. Allow \"Music and audio\" in the app's settings, then come back."
        } else {
            "PastaPlayer plays the music saved on your phone. Allow it to see your music to fill your library."
        },
        modifier = modifier,
    ) {
        Button(modifier = Modifier.height(52.dp), onClick = {
            if (refused) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } else {
                ask.launch(MusicSource.permission)
            }
        }) {
            Text(if (refused) "Open settings" else "Allow access")
        }
    }
}

/** The spinner shown while the library is being read, with a word about what's happening. */
@Composable
fun LoadingMusic() {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.LoadingIndicator(Modifier.size(56.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            "Finding your music…",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
