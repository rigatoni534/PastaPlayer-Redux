package com.rigatoni534.pastaplayer.ui

import android.os.SystemClock
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import kotlin.math.abs

/** How far along its way a cover is pulled by a back swipe that hasn't been let go yet. */
private const val PulledBy = 0.4f

/**
 * A cover's trip between the tile that was tapped and the page it opened. It's drawn over
 * everything by [CoverFlightOverlay], so no list cuts it off, and both ends of the trip stay
 * hidden until it lands.
 */
object CoverFlights {
    /** Somewhere a cover is shown: a page's header, or a tile that leads to the page. */
    internal class Place(val key: String, val header: Boolean) {
        var at: LayoutCoordinates? = null
        var art: (@Composable (Modifier) -> Unit)? = null

        /** Where it is now, or null if it isn't on the screen. Only its height counts: pages slide sideways. */
        fun rect(window: Rect?): Rect? {
            val here = at?.takeIf { it.isAttached } ?: return null
            val r = Rect(here.positionInRoot(), here.size.toSize())
            return r.takeIf { it.width > 0f && (window == null || (r.bottom > window.top && r.top < window.bottom)) }
        }
    }

    internal class Flight(val key: String, val art: @Composable (Modifier) -> Unit, val from: Rect, val back: Boolean) {
        var progress by mutableFloatStateOf(0f)

        /** Where it's going, 1 for all the way and 0 for back where it started. Null while a swipe holds it. */
        var goal by mutableStateOf<Float?>(null)
    }

    private val places = ArrayList<Place>()
    internal var flight by mutableStateOf<Flight?>(null)
        private set
    internal var window: Rect? = null

    private var leftKey: String? = null
    private var leftFrom = Rect.Zero
    private var leftAt = 0L

    internal fun add(place: Place) { places.add(place) }

    internal fun remove(place: Place) { places.remove(place) }

    /** The cover of [key] is being left from [from], at [now]. */
    fun leave(key: String, from: Rect, now: Long) {
        leftKey = key
        leftFrom = from
        leftAt = now
    }

    private fun fresh(key: String, now: Long) = key == leftKey && now - leftAt <= 600 && leftFrom.width > 0f

    /** Where the cover of [key] was, if it has only just been left. It's handed out once. */
    fun take(key: String, now: Long): Rect? {
        if (!fresh(key, now)) return null
        leftKey = null
        return leftFrom
    }

    private fun header(key: String) = places.lastOrNull { it.header && it.key == key && it.art != null && it.rect(window) != null }

    /** Whether a cover is about to travel as the page [from] is changed for [to], so they'd better just fade. */
    fun expects(from: String?, to: String?): Boolean =
        (to != null && fresh(to, SystemClock.uptimeMillis())) || (from != null && header(from) != null)

    internal fun arrive(key: String, art: @Composable (Modifier) -> Unit) {
        val from = take(key, SystemClock.uptimeMillis()) ?: return
        flight = Flight(key, art, from, back = false).also { it.goal = 1f }
    }

    /** Starts the cover of [key] on its way home, held until [finishBack] or [cancelBack]. */
    internal fun beginBack(key: String): Boolean {
        val top = header(key) ?: return false
        flight = Flight(key, top.art ?: return false, top.rect(window) ?: return false, back = true)
        return true
    }

    /** A back swipe is [gesture] of the way. */
    internal fun pullBack(gesture: Float) {
        flight?.takeIf { it.back && it.goal == null }?.progress = gesture * PulledBy
    }

    internal fun finishBack() {
        flight?.takeIf { it.back }?.goal = 1f
    }

    internal fun cancelBack() {
        flight?.takeIf { it.back }?.goal = 0f
    }

    internal fun landed(done: Flight) {
        if (flight === done) flight = null
    }

    /** Where [going] is headed: the page's header, or the nearest tile to where it was first tapped. */
    internal fun target(going: Flight): Rect? {
        if (!going.back) return header(going.key)?.rect(null)
        val near = leftFrom.center
        return places.filter { !it.header && it.key == going.key }.mapNotNull { it.rect(window) }
            .minByOrNull { abs(it.center.x - near.x) + abs(it.center.y - near.y) }
    }

    internal fun hides(key: String): Boolean = flight?.key == key
}

/** Where a flight is [t] of the way from [from] to [to]. */
fun flightRect(from: Rect, to: Rect, t: Float): Rect = Rect(
    from.left + (to.left - from.left) * t,
    from.top + (to.top - from.top) * t,
    from.right + (to.right - from.right) * t,
    from.bottom + (to.bottom - from.bottom) * t,
)

/** Where a cover with nowhere to land shrinks to: three fifths of its size, about its middle. */
fun goneRect(from: Rect): Rect = Rect(
    Offset(from.left + from.width * 0.2f, from.top + from.height * 0.2f),
    Size(from.width * 0.6f, from.height * 0.6f),
)

/** A tile's cover, as somewhere a flight can leave from and come home to. */
class CoverSource internal constructor(internal val place: CoverFlights.Place) {
    /** Call as the page is opened. */
    fun go() {
        val here = place.rect(null) ?: return
        CoverFlights.leave(place.key, here, SystemClock.uptimeMillis())
    }
}

@Composable
fun rememberCoverSource(key: String): CoverSource {
    val source = remember(key) { CoverSource(CoverFlights.Place(key, header = false)) }
    DisposableEffect(source) {
        CoverFlights.add(source.place)
        onDispose { CoverFlights.remove(source.place) }
    }
    return source
}

private fun Modifier.landsAt(place: CoverFlights.Place): Modifier =
    onGloballyPositioned { place.at = it }.graphicsLayer { alpha = if (CoverFlights.hides(place.key)) 0f else 1f }

/** Marks the cover a flight leaves from. */
fun Modifier.coverSource(source: CoverSource): Modifier = landsAt(source.place)

/** A page's cover: it travels here from the tile that was tapped, and back when the page is closed. */
@Composable
fun Modifier.coverHeader(key: String, art: @Composable (Modifier) -> Unit): Modifier {
    val calm = isCalm(LocalMotion.current)
    val place = remember(key) { CoverFlights.Place(key, header = true) }
    place.art = art
    DisposableEffect(place) {
        CoverFlights.add(place)
        if (!calm) CoverFlights.arrive(key, art)
        onDispose { CoverFlights.remove(place) }
    }
    return landsAt(place)
}

/** Draws the cover that's on its way, over everything. Put it at the top of the app, after all the rest. */
@Composable
fun CoverFlightOverlay() {
    val motion = LocalMotion.current
    val here = remember { arrayOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            here[0] = it.positionInRoot()
            CoverFlights.window = Rect(here[0], it.size.toSize())
        },
    ) {
        val going = CoverFlights.flight ?: return@Box
        key(going) {
            LaunchedEffect(going.goal) {
                val goal = going.goal ?: return@LaunchedEffect
                animate(going.progress, goal, animationSpec = springAt(motion, 0.82f, 320f, 0.001f)) { value, _ -> going.progress = value }
                CoverFlights.landed(going)
            }
            val size = with(LocalDensity.current) { androidx.compose.ui.unit.DpSize(going.from.width.toDp(), going.from.height.toDp()) }
            going.art(
                Modifier.size(size).graphicsLayer {
                    val t = going.progress
                    val to = CoverFlights.target(going)
                    val now = flightRect(going.from, to ?: goneRect(going.from), t)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = now.width / going.from.width
                    scaleY = now.height / going.from.height
                    translationX = now.left - here[0].x
                    translationY = now.top - here[0].y
                    // With nowhere to land, it fades as it goes.
                    alpha = if (to == null) (1f - t).coerceIn(0f, 1f) else 1f
                },
            )
        }
    }
}
