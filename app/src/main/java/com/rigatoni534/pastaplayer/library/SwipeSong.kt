package com.rigatoni534.pastaplayer.library

import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.travelAt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.AddToPlaylist
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.settings.SwipeAction
import com.rigatoni534.pastaplayer.ui.bouncy
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** A word about what a swipe just did, with a way to take it back. */
object SwipeNotice {
    class Note(val text: String, val undo: (() -> Unit)?)

    var now by mutableStateOf<Note?>(null)
        private set

    fun say(text: String, undo: (() -> Unit)? = null) { now = Note(text, undo) }

    fun clear() { now = null }
}

/** Where [SwipeNotice]s show: put it at the bottom of the app. */
@Composable
fun SwipeNoticeHost(modifier: Modifier = Modifier) {
    val note = SwipeNotice.now
    LaunchedEffect(note) {
        if (note != null) {
            delay(4_000)
            if (SwipeNotice.now === note) SwipeNotice.clear()
        }
    }
    // Kept while it slides away.
    val last = remember { arrayOfNulls<SwipeNotice.Note>(1) }
    note?.let { last[0] = it }
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        note != null,
        modifier,
        enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()),
    ) {
        val shown = last[0] ?: return@AnimatedVisibility
        val c = MaterialTheme.colorScheme
        Surface(shape = rounded(28.dp), color = c.inverseSurface, contentColor = c.inverseOnSurface, shadowElevation = 6.dp) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shown.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).padding(vertical = 10.dp, horizontal = 0.dp))
                val undo = shown.undo
                if (undo != null) TextButton(onClick = {
                    SwipeNotice.clear()
                    undo()
                }) { Text("Undo", color = c.inversePrimary) }
                else Box(Modifier.size(width = 12.dp, height = 40.dp))
            }
        }
    }
}

private fun SwipeAction.icon(favorite: Boolean): Int = when (this) {
    SwipeAction.Queue -> R.drawable.ms_queue_music
    SwipeAction.PlayNext -> R.drawable.ms_queue_play_next
    SwipeAction.Favorite -> if (favorite) R.drawable.ms_favorite else R.drawable.ms_favorite_fill
    SwipeAction.Playlist -> R.drawable.ms_playlist_add
    SwipeAction.Delete -> R.drawable.ms_delete
    SwipeAction.None -> R.drawable.ms_close
}

/** Takes the copy of [song] that was just put in the queue out again. */
private fun unqueue(song: Song, next: Boolean) {
    val id = song.id.toString()
    val queue = PlayerController.queue
    val at = if (next) {
        val now = queue.indexOfFirst { it.index == PlayerController.currentIndex }
        queue.drop(now + 1).firstOrNull { it.item.mediaId == id }?.index
    } else {
        queue.filter { it.item.mediaId == id }.maxOfOrNull { it.index }
    }
    if (at != null) PlayerController.remove(at)
}

/**
 * A song row that can be swiped, if Settings gives left or right something to do: the row follows the
 * finger and uncovers the action's colour and icon, which pops (with a tick you can feel) once letting go
 * would do it. Only clearly sideways drags count, so scrolling is left alone, and ones from the very edge
 * of the screen are left to the system.
 */
@Composable
internal fun SwipeSong(song: Song, modifier: Modifier, content: @Composable (Modifier) -> Unit) {
    val host = LocalLibrary.current
    val right = host.settings.swipeRight
    val left = host.settings.swipeLeft
    if (right == SwipeAction.None && left == SwipeAction.None) return content(modifier)

    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val settle = bouncy<Float>(0.65f, 500f)
    val latestSettle by rememberUpdatedState(settle)
    // How far the finger has gone, and where the row is for it.
    var dragged by remember(song.id) { mutableStateOf(0f) }
    val shift = remember(song.id) { Animatable(0f) }
    var trigger by remember { mutableStateOf(0f) }
    var adding by remember(song.id) { mutableStateOf(false) }
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat()
    val latestWidth by rememberUpdatedState(windowWidth)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val act by rememberUpdatedState<(SwipeAction) -> Unit> { action ->
        when (action) {
            SwipeAction.Queue -> {
                PlayerController.addToQueue(song)
                SwipeNotice.say("Added to queue") { unqueue(song, next = false) }
            }
            SwipeAction.PlayNext -> {
                PlayerController.playNext(song)
                SwipeNotice.say("Playing next") { unqueue(song, next = true) }
            }
            SwipeAction.Favorite -> {
                val on = song.key !in Favorites
                Favorites.set(context, song.key, on)
                SwipeNotice.say(if (on) "Added to favorites" else "Removed from favorites") { Favorites.set(context, song.key, !on) }
            }
            SwipeAction.Playlist -> adding = true
            SwipeAction.Delete -> host.delete(song)
            SwipeAction.None -> Unit
        }
    }

    Box(
        modifier
            .onGloballyPositioned { place[0] = it }
            .pointerInput(song.id, right, left) {
                val edge = 32.dp.toPx()
                val most = 112.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val coords = place[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                    if (atScreenEdge(coords.localToWindow(down.position).x, latestWidth, edge)) return@awaitEachGesture
                    var total = 0f
                    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        if (over > 0 && right != SwipeAction.None || over < 0 && left != SwipeAction.None) {
                            change.consume()
                            total = over
                        }
                    } ?: return@awaitEachGesture
                    trigger = swipeTrigger(size.width.toFloat(), most)
                    var armed = false
                    fun move() {
                        dragged = total
                        val at = swipeOffset(total, trigger, right != SwipeAction.None, left != SwipeAction.None)
                        scope.launch { shift.snapTo(at) }
                        val now = swipeArmed(total, trigger, right != SwipeAction.None, left != SwipeAction.None)
                        if (now != armed) haptics.tick()
                        armed = now
                    }
                    move()
                    val finished = horizontalDrag(start.id) { change ->
                        total += change.positionChange().x
                        change.consume()
                        move()
                    }
                    if (finished && armed) act(if (total > 0) right else left)
                    dragged = 0f
                    scope.launch { shift.animateTo(0f, latestSettle) }
                }
            },
    ) {
        val side by remember(song.id) { derivedStateOf { if (shift.value > 0.5f) 1 else if (shift.value < -0.5f) -1 else 0 } }
        if (side != 0) {
            val action = if (side > 0) right else left
            val armed = swipeArmed(dragged, trigger, right != SwipeAction.None, left != SwipeAction.None)
            val c = MaterialTheme.colorScheme
            val fill = when (action) {
                SwipeAction.Delete -> c.errorContainer
                SwipeAction.Favorite -> c.tertiaryContainer
                SwipeAction.Playlist -> c.secondaryContainer
                else -> c.primaryContainer
            }
            val ink = when (action) {
                SwipeAction.Delete -> c.onErrorContainer
                SwipeAction.Favorite -> c.onTertiaryContainer
                SwipeAction.Playlist -> c.onSecondaryContainer
                else -> c.onPrimaryContainer
            }
            val favorite = action == SwipeAction.Favorite && remember(song.id, Favorites.songs) { song.key in Favorites }
            val pop by animateFloatAsState(if (armed) 1.25f else 0.85f, bouncy(0.45f, 600f), label = "swipeIcon")
            val motion = LocalMotion.current
            // Only as wide as what's uncovered, so a see-through row stays see-through.
            Box(
                Modifier.matchParentSize().layout { measurable, constraints ->
                    val uncovered = abs(shift.value).roundToInt().coerceIn(0, constraints.maxWidth)
                    val placeable = measurable.measure(Constraints.fixed(uncovered, constraints.maxHeight))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(if (side > 0) 0 else constraints.maxWidth - uncovered, 0) }
                },
            ) {
                Box(
                    Modifier.matchParentSize().padding(vertical = 1.dp, horizontal = 2.dp).clip(rounded(24.dp))
                        .background(fill.copy(alpha = if (armed) 1f else 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(action.icon(favorite)), action.label, tint = ink,
                        modifier = Modifier.size(24.dp).graphicsLayer {
                            scaleX = pop
                            scaleY = pop
                            // It tips into place as the swipe gets far enough.
                            rotationZ = (pop - 1.25f) * 50f * side * travelAt(motion)
                        },
                    )
                }
            }
        }
        content(Modifier.offset { IntOffset(shift.value.roundToInt(), 0) })
    }
    if (adding) AddToPlaylist(song, onDismiss = { adding = false })
}
