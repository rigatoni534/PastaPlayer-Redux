@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.playlists

import com.rigatoni534.pastaplayer.ui.rounded
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.library.countText
import com.rigatoni534.pastaplayer.music.ListRow
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.expressiveItem
import kotlinx.coroutines.launch

/** What the song that's on is known by, the same as in the library. */
private val MediaItem.key: SongKey
    get() = SongKey(
        mediaMetadata.title?.toString().orEmpty(), PlayerController.artistTag(this),
        mediaMetadata.albumTitle?.toString().orEmpty(), mediaMetadata.durationMs ?: 0L,
    )

/** The player's heart: it jumps as it fills. */
@Composable
fun FavoriteButton(item: MediaItem, tint: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val songs = Favorites.songs
    val on = remember(item.mediaId, songs) { item.key in Favorites }
    val jump = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .clip(CircleShape)
            .clickable(onClickLabel = if (on) "Remove from favorites" else "Add to favorites") {
                Favorites.set(context, item.key, !on)
                if (!on) scope.launch {
                    jump.snapTo(0.6f)
                    jump.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f))
                }
            }
            .size(48.dp, 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (on) R.drawable.ms_favorite_fill else R.drawable.ms_favorite),
            if (on) "A favorite" else "Not a favorite",
            Modifier.size(18.dp).graphicsLayer {
                scaleX = jump.value
                scaleY = jump.value
            },
            tint = if (on) MaterialTheme.colorScheme.primary else tint,
        )
    }
}

/** A heart where a playlist's cover would be. */
@Composable
internal fun FavoritesArt(modifier: Modifier, shape: Shape, iconSize: Dp = 24.dp) {
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ms_favorite_fill), null, Modifier.size(iconSize), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** Favorites, above the playlists. */
internal fun androidx.compose.foundation.lazy.LazyListScope.favoritesRow(open: () -> Unit) {
    item(key = "favorites") {
        ListRow(onClick = open, modifier = expressiveItem()) {
            FavoritesArt(Modifier.size(54.dp), rounded(14.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Favorites", style = MaterialTheme.typography.bodyLarge)
                Text(countText(Favorites.songs.size, "song"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Favorites above a grid of playlists. */
@Composable
internal fun FavoritesCard(open: () -> Unit) {
    ListRow(onClick = open) {
        FavoritesArt(Modifier.size(54.dp), rounded(14.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Favorites", style = MaterialTheme.typography.bodyLarge)
            Text(countText(Favorites.songs.size, "song"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
