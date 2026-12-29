package com.rigatoni534.pastaplayer.integrations

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.title
import com.rigatoni534.pastaplayer.settings.Group
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.settings.SectionHeader
import com.rigatoni534.pastaplayer.settings.SettingSubtitle
import com.rigatoni534.pastaplayer.settings.SettingTitle
import com.rigatoni534.pastaplayer.settings.SwitchRow

internal val hasDiscordPage: Boolean get() = Discord.available

/** Settings → Discord. */
internal fun LazyListScope.discordPage() {
    item { SectionHeader("On your profile") }
    item {
        SwitchRow(GroupPosition.First, R.drawable.ms_headphones, "Show what I'm listening to",
            "Your Discord profile says which song is on, who it's by, and how far along it is. Pausing takes it off again.",
            Discord.on, Discord::turn)
    }
    item {
        SwitchRow(GroupPosition.Middle, R.drawable.ms_album, "Album covers",
            DiscordDoor.CoversAbout, Discord.covers, Discord::turnCovers)
    }
    item {
        SwitchRow(GroupPosition.Middle, R.drawable.ms_album, "PastaPlayer badge",
            "Show the PastaPlayer icon in the corner of the album cover on your profile.",
            Discord.badge, Discord::turnBadge)
    }
    item {
        SwitchRow(GroupPosition.Middle, R.drawable.ms_graphic_eq, "Progress bar", "How far along the song is.", Discord.progress, Discord::turnProgress)
    }
    item {
        SwitchRow(GroupPosition.Middle, R.drawable.ms_album, "Album name", "Shows when the cover is pointed at.", Discord.showAlbum, Discord::turnAlbum)
    }
    item {
        Group(GroupPosition.Middle) {
            SettingTitle(R.drawable.ms_headphones, "Friends list says")
            SettingSubtitle("What follows “Listening to”.")
            FlowRow(Modifier.padding(start = 34.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Discord.SaysSong to "The song", Discord.SaysArtist to "The artist", Discord.SaysApp to "PastaPlayer").forEach { (what, label) ->
                    FilterChip(selected = Discord.says == what, onClick = { Discord.say(what) }, label = { Text(label) })
                }
            }
        }
    }
    item {
        val (title, about) = when (Discord.state) {
            Discord.State.Off -> "Not connected" to "Turn it on to connect to Discord"
            Discord.State.Looking -> "Looking for Discord" to DiscordDoor.Closed
            Discord.State.Connected -> "Connected to Discord" to DiscordDoor.Hidden
            Discord.State.Refused -> "Discord said no" to "Something's wrong on PastaPlayer's side. It'll keep trying"
        }
        Group(GroupPosition.Last) {
            SettingTitle(if (Discord.state == Discord.State.Connected) R.drawable.ms_check else R.drawable.ms_sync, title)
            SettingSubtitle(about)
        }
    }
    val song = PlayerController.current
    if (Discord.on && song != null && PlayerController.isPlaying) {
        item { SectionHeader("What your friends see") }
        item {
            Group(GroupPosition.Single) {
                Text("Listening to PastaPlayer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(68.dp)) {
                        if (Discord.showsCover(song)) {
                            AlbumArt(song.cover, Modifier.size(64.dp), RoundedCornerShape(10.dp))
                            if (Discord.badge) AppIcon(Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape))
                        } else AppIcon(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (song.artist.isNotBlank()) Text(
                            ArtistNames.display(song.artist), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(modifier: Modifier) = Box(modifier) {
    // The launcher's icon has room around it for Android to cut off.
    for (layer in listOf(R.mipmap.ic_launcher_background, R.mipmap.ic_launcher_foreground)) {
        Image(painterResource(layer), null, Modifier.fillMaxSize().scale(1.5f))
    }
}
