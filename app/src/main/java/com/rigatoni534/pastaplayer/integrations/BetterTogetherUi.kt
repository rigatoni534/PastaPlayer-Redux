@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.integrations

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.rememberCoverScheme
import com.rigatoni534.pastaplayer.settings.Group
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** How many songs PastaPlayer and an allowed Pastaboard have played together. */
object Together {
    var songs by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("together", Context.MODE_PRIVATE)

    fun load(context: Context) {
        songs = prefs(context).getInt("songs", 0)
    }

    fun add(context: Context) {
        val n = prefs(context).getInt("songs", 0) + 1
        prefs(context).edit().putInt("songs", n).apply()
        songs = n
    }
}

/** Seconds since this showed, counting only while [running]. */
@Composable
private fun rememberClock(running: Boolean): () -> Float {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        var last = 0L
        while (running) withFrameMillis { t ->
            if (last != 0L) time += (t - last).coerceAtMost(50) / 1000f
            last = t
        }
    }
    return { time }
}

/**
 * The two apps, joined by a noodle. While they're connected and a song plays, the noodle ripples
 * and notes ride along it from PastaPlayer to the keyboard; when they aren't, it hangs in two.
 */
@Composable
internal fun TogetherHero(enabled: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Together.load(context) }
    val c = MaterialTheme.colorScheme
    val linked = enabled && CoolIntegrations.hosts.any { it.allowed }
    val waiting = CoolIntegrations.needsAllowing.takeIf { enabled }
    val playing = PlayerController.isPlaying
    val join by animateFloatAsState(if (linked) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 60f), label = "join")
    val clock = rememberClock(playing || linked)
    val note = painterResource(R.drawable.ms_music_note_fill)
    Group(GroupPosition.Single) {
        Box(
            Modifier.fillMaxWidth().height(132.dp).drawBehind {
                val t = clock()
                val y = size.height / 2
                val from = 62.dp.toPx()
                val to = size.width - 62.dp.toPx()
                val lively = if (linked && playing) 1f else 0.35f
                val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                // How far off the middle the noodle is, [f] of the way along: still at both ends.
                fun sag(f: Float): Float {
                    val wave = sin((f * 3.2f - t * 0.45f) * 2 * PI.toFloat()) * 9.dp.toPx() * lively
                    return wave * sin(f * PI.toFloat())
                }
                // Apart, each half droops toward the bottom.
                fun droop(f: Float): Float {
                    val k = if (f < 0.5f) f * 2 else (1 - f) * 2
                    return (1f - join) * k * k * 34.dp.toPx()
                }
                val gap = 0.09f * (1f - join).coerceIn(0f, 1f)
                fun piece(a: Float, b: Float) {
                    val path = Path()
                    val steps = 40
                    for (i in 0..steps) {
                        val f = a + (b - a) * i / steps
                        val x = from + (to - from) * f
                        if (i == 0) path.moveTo(x, y + sag(f) + droop(f)) else path.lineTo(x, y + sag(f) + droop(f))
                    }
                    drawPath(path, lerp(c.outlineVariant, c.primary, join.coerceIn(0f, 1f)), style = stroke)
                }
                if (gap < 0.004f) piece(0f, 1f) else {
                    piece(0f, 0.5f - gap)
                    piece(0.5f + gap, 1f)
                }
                if (linked && playing) for (i in 0 until 3) {
                    val f = (t * 0.16f + i / 3f) % 1f
                    val s = 22.dp.toPx() * sin(f * PI.toFloat()).coerceIn(0f, 1f)
                    if (s < 1f) continue
                    val x = from + (to - from) * f
                    drawContext.canvas.save()
                    drawContext.transform.translate(x - s / 2, y + sag(f) - s - 8.dp.toPx())
                    with(note) { draw(androidx.compose.ui.geometry.Size(s, s), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(c.tertiary)) }
                    drawContext.canvas.restore()
                }
            },
        ) {
            Friend(R.drawable.ms_music_note_fill, "PastaPlayer", MaterialShapes.Cookie9Sided, c.primary, c.onPrimary, clock, playing, Modifier.align(Alignment.CenterStart))
            Friend(
                R.drawable.ms_keyboard, "Pastaboard", MaterialShapes.Clover4Leaf,
                if (linked) c.tertiary else c.surfaceContainerHighest, if (linked) c.onTertiary else c.onSurfaceVariant,
                clock, playing && linked, Modifier.align(Alignment.CenterEnd),
            )
        }
        Text(
            when {
                linked -> "Better together"
                waiting != null -> "Almost there"
                !enabled -> "Playing solo"
                else -> "Missing its other half"
            },
            style = MaterialTheme.typography.headlineSmallEmphasized,
        )
        Text(
            when {
                linked && Together.songs > 1 -> "${Together.songs} songs played with your keyboard so far."
                linked -> "Play something, then open your keyboard anywhere."
                waiting != null -> "Pastaboard is waiting for you to allow PastaPlayer."
                !enabled -> "Turn on Play together and your keyboard joins in with your music."
                CoolIntegrations.hosts.isEmpty() -> "Get Pastaboard Experimental, PastaPlayer's sister keyboard, and it joins in with your music."
                else -> "Pastaboard isn't using PastaPlayer right now. See Connection below."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
        )
        if (waiting != null) {
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = { CoolIntegrations.manage(context, waiting.host) }) { Text("Allow in Pastaboard") }
        }
    }
}

@Composable
private fun Friend(@DrawableRes icon: Int, name: String, shape: RoundedPolygon, color: Color, on: Color, clock: () -> Float, dancing: Boolean, modifier: Modifier) {
    val dance by animateFloatAsState(if (dancing) 1f else 0f, spring(stiffness = 40f), label = "dance")
    val hop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val cut = shape.toShape()
    Column(
        modifier.pointerInput(Unit) {
            detectTapGestures {
                scope.launch {
                    hop.snapTo(1f)
                    hop.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = 220f))
                }
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .graphicsLayer {
                    val t = clock()
                    rotationZ = sin(t * 2.4f) * 9f * dance + hop.value * 40f
                    val s = 1f + 0.05f * dance * sin(t * 4.8f) - 0.2f * hop.value
                    scaleX = s
                    scaleY = s
                }
                .clip(cut)
                .background(color),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(34.dp), tint = on) }
        Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
    }
}

private val Rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

/**
 * A little Pastaboard wearing the song's colours, as the real one does with Song colors on. It types
 * out what its Share Song button would, ripples while music plays, and its keys can be pressed.
 */
@Composable
internal fun KeyboardPreview(enabled: Boolean) {
    val item = PlayerController.current
    val playing = PlayerController.isPlaying
    val cover = item?.mediaMetadata?.artworkUri.takeIf { enabled }
    val song = item?.let { m ->
        val title = m.mediaMetadata.title?.toString().orEmpty()
        val artist = m.mediaMetadata.artist?.toString().orEmpty()
        if (artist.isBlank()) "♪ $title" else "♪ $title by $artist"
    }
    // What's in the message box: the song, typed out a letter at a time, or whatever's tapped.
    var typed by remember { mutableStateOf("") }
    var mine by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf<Char?>(null) }
    LaunchedEffect(song, enabled) {
        mine = false
        typed = ""
        val text = if (!enabled) "just a keyboard" else song ?: "play something!"
        for (ch in text) {
            if (mine) break
            typed += ch
            pressed = ch.lowercaseChar()
            delay(70)
            pressed = null
            delay(25)
        }
    }
    val clock = rememberClock(playing && enabled)
    val live by animateFloatAsState(if (playing && enabled) 1f else 0f, spring(stiffness = 40f), label = "keysLive")
    MaterialTheme(colorScheme = rememberCoverScheme(cover), typography = MaterialTheme.typography, motionScheme = MaterialTheme.motionScheme, shapes = MaterialTheme.shapes) {
        val c = MaterialTheme.colorScheme
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.primaryContainer).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(c.surfaceContainerLowest.copy(alpha = 1f)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(typed, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(18.dp), tint = c.primary)
            }
            Rows.forEachIndexed { r, row ->
                Row(Modifier.padding(horizontal = (r * 12).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEachIndexed { i, ch ->
                        val down = pressed == ch
                        val push by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.4f, stiffness = 700f), label = "key")
                        Box(
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .graphicsLayer {
                                    // A wave runs through the keys, from one corner to the other.
                                    val wave = sin(clock() * 3.4f - (i + r * 1.6f) * 0.6f) * live
                                    translationY = -wave * 2.dp.toPx()
                                    scaleX = 1f + 0.2f * push
                                    scaleY = 1f + 0.2f * push
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .drawBehind {
                                    val wave = (sin(clock() * 3.4f - (i + r * 1.6f) * 0.6f) * 0.5f + 0.5f) * live
                                    drawRect(lerp(lerp(c.surfaceContainerLowest.copy(alpha = 1f), c.secondaryContainer, 0.35f + 0.65f * wave), c.primary, push.coerceIn(0f, 1f)))
                                }
                                .pointerInput(ch) {
                                    detectTapGestures(onPress = {
                                        if (!mine) typed = ""
                                        mine = true
                                        typed += ch
                                        pressed = ch
                                        tryAwaitRelease()
                                        pressed = null
                                    })
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text("$ch", style = MaterialTheme.typography.titleMedium, color = if (down) c.onPrimary else c.onSurface) }
                    }
                }
            }
        }
    }
}

/** What the pair can do, each with whether Pastaboard has it on for PastaPlayer. */
@Composable
internal fun TogetherPerks(enabled: Boolean) {
    val host = CoolIntegrations.hosts.firstOrNull { it.allowed }?.takeIf { enabled }
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Perk(GroupPosition.Middle, R.drawable.ms_palette, MaterialShapes.Sunny, "Song colors", "The keys take on the colors of the song that's playing.", host?.songColors)
        Perk(GroupPosition.Middle, R.drawable.ms_chat_bubble, MaterialShapes.Pentagon, "Share Song", "One button types the song into a message, and can send the file too.", host?.shareSong)
        Perk(GroupPosition.Last, R.drawable.ms_lock, MaterialShapes.Cookie6Sided, "Just between them", "It all stays on your phone. Pause for good and the keyboard forgets the song.", null)
    }
}

@Composable
private fun Perk(position: GroupPosition, @DrawableRes icon: Int, shape: RoundedPolygon, title: String, body: String, on: Boolean?) {
    val c = MaterialTheme.colorScheme
    Group(position) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(shape.toShape()).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(22.dp), tint = c.onPrimaryContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            if (on != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    if (on) "On" else "Off",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) c.onPrimary else c.onSurfaceVariant,
                    modifier = Modifier.clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
