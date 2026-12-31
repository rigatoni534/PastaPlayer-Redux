@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.playlists

import com.rigatoni534.pastaplayer.ui.isCalm
import android.content.Context
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.springAt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.rigatoni534.pastaplayer.ui.rounded
import androidx.compose.animation.core.Animatable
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

/** Puts the song that's on among the favorites, or takes it out. True if it's one now. */
internal fun toggleFavorite(context: Context, item: MediaItem): Boolean {
    val on = item.key !in Favorites
    Favorites.set(context, item.key, on)
    return on
}

/** The player's heart: it jumps as it fills, and throws a ring and a few sparks. */
@Composable
fun FavoriteButton(
    item: MediaItem,
    tint: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp,
    width: Dp = 48.dp,
    height: Dp = 40.dp,
    shape: Shape = CircleShape,
    background: Color = Color.Transparent,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val motion = LocalMotion.current
    val songs = Favorites.songs
    val on = remember(item.mediaId, songs) { item.key in Favorites }
    val jump = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    // Only a change to this song's heart moves it, not the song changing.
    val was = remember(item.mediaId) { booleanArrayOf(on) }
    LaunchedEffect(item.mediaId, on) {
        if (was[0] == on) {
            jump.snapTo(1f)
            burst.snapTo(1f)
            return@LaunchedEffect
        }
        was[0] = on
        if (isCalm(motion)) return@LaunchedEffect
        jump.snapTo(if (on) 0.3f else 0.7f)
        if (on) launch {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(520, easing = LinearOutSlowInEasing))
        }
        jump.animateTo(1f, springAt(motion, 0.32f, 420f))
    }
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .size(width, height)
            .drawBehind {
                val t = burst.value
                if (t >= 1f) return@drawBehind
                val r = iconSize.toPx()
                drawCircle(accent.copy(alpha = 1f - t), r * (0.3f + 0.9f * t), style = Stroke(3.dp.toPx() * (1f - t)))
                for (i in 0 until 6) {
                    val a = i * (PI / 3) - PI / 2
                    drawCircle(accent.copy(alpha = 1f - t), 2.dp.toPx() * (1f - t), center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * (0.6f + 0.9f * t)))
                }
            }
            .clip(shape)
            .background(background)
            .clickable(onClickLabel = if (on) "Remove from favorites" else "Add to favorites") {
                haptics.tap()
                toggleFavorite(context, item)
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (on) R.drawable.ms_favorite_fill else R.drawable.ms_favorite),
            if (on) "A favorite" else "Not a favorite",
            Modifier.size(iconSize).graphicsLayer {
                scaleX = jump.value
                scaleY = jump.value
            },
            tint = if (on) accent else tint,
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
