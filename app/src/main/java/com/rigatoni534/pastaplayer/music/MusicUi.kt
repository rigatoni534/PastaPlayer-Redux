package com.rigatoni534.pastaplayer.music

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.rigatoni534.pastaplayer.playback.PlayerController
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
    shape: Shape = RoundedCornerShape(12.dp),
    iconSize: Dp = 24.dp,
) {
    // In glass mode a missing cover is a tinted lens instead of a flat square.
    val fill = if (glassActive()) {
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
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * A song in a list: cover (or track number), title, artist and length, with a menu for
 * Play next and Add to queue. The song that's on is drawn in the accent colour.
 * In glass mode it's a pane of glass, grouped with its neighbours ([index] of [count]).
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showArt: Boolean = true,
    subtitle: String = song.artist,
    index: Int = 0,
    count: Int = 1,
) {
    val playing = PlayerController.currentSongId == song.id
    val accent = MaterialTheme.colorScheme.primary
    ListRow(onClick, modifier, index, count) {
        if (showArt) {
            AlbumArt(song.artUri, Modifier.size(48.dp))
        } else {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                if (playing) {
                    Icon(painterResource(R.drawable.ms_music_note_fill), null, tint = accent, modifier = Modifier.size(20.dp))
                } else {
                    Text(
                        if (song.track > 0) song.track.toString() else "–",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (playing) FontWeight.SemiBold else null,
                color = if (playing) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$subtitle · ${formatDuration(song.durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SongMenu(song)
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
    content: @Composable RowScope.() -> Unit,
) {
    val glass = glassActive()
    val press = remember { MutableInteractionSource() }
    // Expressive: a pressed row squishes a little and its corners round off.
    val shape = if (glass) groupedShape(index, count, small = pressedCorner(press, 6.dp, 20.dp)) else RoundedCornerShape(pressedCorner(press, 16.dp, 28.dp))
    Row(
        modifier
            .fillMaxWidth()
            .then(if (glass) Modifier.padding(vertical = 1.dp) else Modifier)
            .pressSquish(press, 0.97f)
            .glassPane(shape)
            .clip(shape)
            .smartTap(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = if (glass) 12.dp else 8.dp, vertical = if (glass) 8.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun SongMenu(song: Song) {
    var open by remember { mutableStateOf(false) }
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
                leadingIcon = { Icon(painterResource(R.drawable.ms_playlist_add), null) },
                onClick = {
                    PlayerController.addToQueue(song)
                    open = false
                },
            )
        }
    }
}

/** A rounded card for messages in place of a list (no permission, no music, nothing found). */
@Composable
fun MessageCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth().glassPane(RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        color = glassColor(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null) {
                Spacer(Modifier.height(4.dp))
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
        title = "Find your music",
        body = if (refused) {
            "PastaPlayer needs to see the music on your phone. Allow \"Music and audio\" in the app's settings, then come back."
        } else {
            "PastaPlayer plays the music saved on your phone. Allow it to see your music to fill your library."
        },
        modifier = modifier,
    ) {
        Button(onClick = {
            if (refused) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } else {
                ask.launch(MusicLibrary.permission)
            }
        }) {
            Text(if (refused) "Open settings" else "Allow access")
        }
    }
}
