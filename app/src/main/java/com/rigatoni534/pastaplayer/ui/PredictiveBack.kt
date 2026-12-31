package com.rigatoni534.pastaplayer.ui

import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Shows [content] for [current] and handles back to [backTarget]. While you swipe back, the screen
 * you'd land on is drawn underneath and the current one shrinks and slides away from the edge
 * you're swiping from, so you can see where back goes. Let go to finish the slide; swipe back
 * the other way to cancel. A plain back press (3-button navigation) uses [transitionSpec].
 *
 * A screen that's left for another keeps what's on it (how far it's scrolled, what's typed, which
 * rows have already sprung in) until you come back. The one you swipe back to is the same one you
 * saw while swiping, not a new one. With [forget], a screen you go back from starts over next time.
 */
@Composable
fun <T> PredictiveBackHost(
    current: T,
    backTarget: T,
    enabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "predictiveBack",
    forget: Boolean = true,
    /** The cover screen [T] is about, if it has one: it flies to and from the tile that opens it (see [CoverFlights]). */
    flightKey: (T) -> String? = { null },
    transitionSpec: AnimatedContentTransitionScope<T>.() -> ContentTransform,
    content: @Composable (T) -> Unit,
) {
    val motion = LocalMotion.current
    val calm = isCalm(motion)
    val latestKey by rememberUpdatedState(flightKey)
    val latestCurrent by rememberUpdatedState(current)
    var progress by remember { mutableFloatStateOf(0f) }
    var fromLeft by remember { mutableStateOf(true) }
    var gesturing by remember { mutableStateOf(false) }
    // After a finished swipe the new screen is already on show, so skip the usual transition.
    var skipTransition by remember { mutableStateOf(false) }
    val exit = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latestOnBack by rememberUpdatedState(onBack)
    val latestContent by rememberUpdatedState(content)
    val kept = rememberSaveableStateHolder()
    // Each screen as something that can move, state and all, from under the swipe to the front.
    val screens = remember { HashMap<T, @Composable () -> Unit>() }
    fun screen(of: T) = screens.getOrPut(of) { movableContentOf { kept.SaveableStateProvider(of.toString()) { latestContent(of) } } }
    val shown = updateTransition(current, label)
    // What was in front last, and where back went from there.
    val last = remember { arrayOf<Any?>(current, backTarget) }
    SideEffect {
        // Gone back with a button rather than a swipe: the cover sets off home.
        if (!calm && current != last[0] && current == last[1] && !skipTransition) {
            @Suppress("UNCHECKED_CAST")
            flightKey(last[0] as T)?.let { if (CoverFlights.beginBack(it)) CoverFlights.finishBack() }
        }
        if (forget && current != last[0] && current == last[1]) kept.removeState(last[0].toString())
        last[0] = current
        last[1] = backTarget
    }

    PredictiveBackHandler(enabled) { events ->
        try {
            events.collect { e ->
                if (!gesturing && !calm) latestKey(latestCurrent)?.let { CoverFlights.beginBack(it) }
                gesturing = true
                progress = e.progress
                fromLeft = e.swipeEdge == BackEventCompat.EDGE_LEFT
                CoverFlights.pullBack(e.progress)
            }
            if (gesturing) {
                CoverFlights.finishBack()
                exit.animateTo(1f, tween(170, easing = FastOutLinearInEasing))
            }
            skipTransition = gesturing
            latestOnBack()
        } catch (e: kotlinx.coroutines.CancellationException) {
            CoverFlights.cancelBack()
            throw e
        } finally {
            gesturing = false
            progress = 0f
            scope.launch { exit.snapTo(0f) }
        }
    }
    LaunchedEffect(current) { skipTransition = false }

    // Not while screens are still sliding: the one underneath may be one of them.
    val revealing = gesturing && enabled && shown.currentState == shown.targetState && current != backTarget
    Box(modifier) {
        if (revealing) {
            // Where you'll go: slightly zoomed out and dimmed, coming forward as you swipe.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val reveal = maxOf(progress, exit.value)
                        val s = 1f - 0.06f * (1f - reveal) * travelAt(motion)
                        scaleX = s
                        scaleY = s
                    }
                    .pageFloor(),
            ) { screen(backTarget)() }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - maxOf(progress, exit.value) }
                    .background(Color.Black.copy(alpha = 0.3f)),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!revealing) return@graphicsLayer
                    val p = progress
                    val e = exit.value
                    // Calm, the page stays put and fades with the swipe.
                    if (calm) {
                        alpha = (1f - 0.5f * p) * (1f - e)
                        return@graphicsLayer
                    }
                    val s = 1f - 0.12f * p
                    scaleX = s
                    scaleY = s
                    val dir = if (fromLeft) 1f else -1f
                    translationX = dir * (size.width * 0.05f * p + size.width * 0.9f * e)
                    alpha = 1f - e
                    shape = rounded((32 * p).dp)
                    clip = true
                    shadowElevation = 16.dp.toPx() * p
                }
                .then(if (revealing) Modifier.pageFloor() else Modifier),
        ) {
            shown.AnimatedContent(
                transitionSpec = {
                    // With a cover on its way the pages only fade, so it has somewhere still to go.
                    val goingBack = targetState == last[1]
                    val flying = !calm && CoverFlights.expects(
                        from = if (goingBack) flightKey(initialState) else null,
                        to = if (goingBack) null else flightKey(targetState),
                    )
                    when {
                        skipTransition -> EnterTransition.None togetherWith ExitTransition.None
                        flying -> fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                        else -> transitionSpec()
                    }
                },
            ) { screen(it)() }
        }
    }
}

/**
 * A full-screen page that follows the predictive back gesture: while you swipe back it shrinks and
 * slides away from the edge (showing what's underneath), and letting go finishes with [onBack].
 * A plain back press slides it away too.
 */
@Composable
fun PredictiveBackPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    var progress by remember { mutableFloatStateOf(0f) }
    var fromLeft by remember { mutableStateOf(true) }
    val exit = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latestOnBack by rememberUpdatedState(onBack)
    val calm = isCalm(LocalMotion.current)

    PredictiveBackHandler(enabled) { events ->
        try {
            events.collect { e ->
                progress = e.progress
                fromLeft = e.swipeEdge == BackEventCompat.EDGE_LEFT
            }
            exit.animateTo(1f, tween(170, easing = FastOutLinearInEasing))
            latestOnBack()
            // If this page is still around afterwards (back only changed what's on it), bring it back.
            scope.launch {
                kotlinx.coroutines.delay(450)
                progress = 0f
                exit.snapTo(0f)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Swiped back the other way: put the page back.
            progress = 0f
            scope.launch { exit.snapTo(0f) }
            throw e
        }
    }

    // Glass mode (and the song backdrop) make the theme's surface see-through; a page on top
    // still needs a solid floor, with the backdrop and wallpaper lined up with the app's own.
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress
                val e = exit.value
                if (p == 0f && e == 0f) return@graphicsLayer
                if (calm) {
                    alpha = (1f - 0.5f * p) * (1f - e)
                    return@graphicsLayer
                }
                val s = 1f - 0.12f * p - 0.06f * e
                scaleX = s
                scaleY = s
                val dir = if (fromLeft) 1f else -1f
                translationX = dir * (size.width * 0.05f * p + size.width * 0.6f * e)
                alpha = 1f - e
                shape = rounded((32 * maxOf(p, e)).dp)
                clip = true
                shadowElevation = 16.dp.toPx() * p
            }
            .pageFloor(),
    ) { content() }
}
