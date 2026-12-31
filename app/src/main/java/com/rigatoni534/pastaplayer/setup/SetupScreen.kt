@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.setup

import android.content.Intent
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.toPath
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.home.BouncingShapes
import com.rigatoni534.pastaplayer.home.ExpressiveConfig
import com.rigatoni534.pastaplayer.home.ShapesShove
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.MusicSource
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import com.rigatoni534.pastaplayer.ui.TitleBar
import com.rigatoni534.pastaplayer.ui.WindowButtons
import com.rigatoni534.pastaplayer.ui.movesWindow
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import kotlin.math.hypot

/**
 * The app, with the first-time setup over it while it's needed. Until the setup's last moment the
 * app isn't there at all, so nothing in it can be reached; when shown again from Settings it stays
 * underneath, as it was left.
 */
@Composable
internal fun SetupGate(settings: AppSettings, change: SettingsChange, app: @Composable () -> Unit) {
    val show = SetupFlow.shows(Device.isTv, settings.setupDone, SetupRequests.asked)
    var revealing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        if (settings.setupDone || revealing || Device.isTv) app()
        if (show) Setup(settings, change, onReveal = { revealing = true })
    }
    LaunchedEffect(show) { if (!show) revealing = false }
}

/** What the music permission is up to. */
internal class MusicAsk(val refused: Boolean, val forGood: Boolean, val ask: () -> Unit)

@Composable
private fun rememberMusicAsk(): MusicAsk {
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    var forGood by rememberSaveable { mutableStateOf(false) }
    val asked = remember { longArrayOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) MusicLibrary.refresh(context) else {
            refused = true
            // A "no" that comes back at once means Android didn't even ask: it won't any more.
            forGood = System.nanoTime() - asked[0] < 400_000_000L
        }
    }
    return MusicAsk(refused, forGood) {
        if (forGood) context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) else {
            asked[0] = System.nanoTime()
            launcher.launch(MusicSource.permission)
        }
    }
}

@Composable
private fun Setup(settings: AppSettings, change: SettingsChange, onReveal: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(SetupStep.Welcome) }
    var restoring by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val steps = SetupFlow.steps(Device.isTv, restoring)
    val library = rememberLibrary()
    val music = rememberMusicAsk()
    val haptics = rememberHaptics()
    val calm = LocalMotion.current == 0f
    val asked = SetupRequests.asked
    val focus = remember { FocusRequester() }
    val reveal = remember { Animatable(0f) }

    /** Shoves the shapes along the way we're going. */
    fun go(to: SetupStep) {
        if (to == step) return
        val forward = to.ordinal > step.ordinal
        ShapesShove.push(dx = if (forward) -420f else 420f, dy = -60f, spin = if (forward) -90f else 90f)
        step = to
    }

    /** Leaving Restore without having paired goes the long way after all. */
    fun onward(skipped: Boolean) {
        // Starting from the top again is the long way until "used before" is tapped.
        if (step == SetupStep.Welcome) restoring = false
        if (step == SetupStep.Restore) restoring = !skipped && Sync.on && Sync.node.peers.value.isNotEmpty()
        val now = SetupFlow.steps(Device.isTv, restoring)
        val from = if (step in now) now else SetupStep.entries
        go(
            when {
                step == SetupStep.Restore && !restoring -> SetupStep.Music
                skipped -> SetupFlow.skip(from, step)
                else -> SetupFlow.next(from, step)
            },
        )
    }

    val needsMusic = step == SetupStep.Music && library == LibraryState.NeedsPermission
    val primary = when {
        needsMusic && music.forGood -> "Open settings"
        needsMusic && music.refused -> "Try again"
        needsMusic -> "Allow access"
        step == SetupStep.Welcome -> "Get started"
        step == SetupStep.Done -> "Open PastaPlayer"
        else -> "Continue"
    }
    fun act() {
        haptics.tap()
        when {
            needsMusic -> music.ask()
            step == SetupStep.Done -> leaving = true
            else -> onward(skipped = false)
        }
    }
    fun back() {
        // Shown again from Settings, Back on the first screen closes it.
        SetupFlow.back(steps, step)?.let(::go) ?: SetupRequests.over()
    }

    BackHandler(enabled = !leaving && (step != SetupStep.Welcome || asked), onBack = ::back)
    LaunchedEffect(step) { runCatching { focus.requestFocus() } }
    // The celebration moves on by itself.
    LaunchedEffect(step) {
        if (step == SetupStep.Done) {
            kotlinx.coroutines.delay(3_200)
            leaving = true
        }
    }
    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        onReveal()
        // A couple of frames for Home to be there underneath.
        repeat(3) { withFrameNanos { } }
        ShapesShove.push(dx = 0f, dy = -520f, spin = 180f)
        reveal.animateTo(1f, tween(if (calm) 250 else 900, easing = FastOutSlowInEasing))
        change { it.withSetupDone() }
        SetupRequests.over()
    }

    val solid = LocalSolidSurface.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.surface
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = if (reveal.value > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                if (calm) alpha = 1f - reveal.value
            }
            .drawWithContent {
                drawContent()
                val p = reveal.value
                if (p > 0f && !calm) {
                    // A cookie grows out of the middle, and Home is what's inside it.
                    val size = hypot(this.size.width, this.size.height) * 1.5f * p
                    val path = MaterialShapes.Cookie9Sided.toPath()
                    path.transform(
                        Matrix().apply {
                            setScale(size, size)
                            postTranslate(-size / 2, -size / 2)
                            postRotate(p * 120f)
                            postTranslate(this@drawWithContent.size.width / 2, this@drawWithContent.size.height / 2)
                        },
                    )
                    drawPath(path.asComposePath(), Color.Black, blendMode = BlendMode.Clear)
                }
            }
            .background(solid)
            // Nothing underneath gets the touches.
            .pointerInput(Unit) {}
            .focusRequester(focus)
            .onKeyEvent {
                if (it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter) && !leaving) {
                    act()
                    true
                } else false
            }
            .focusable()
            .movesWindow(),
    ) {
        val quiet by animateFloatAsState(
            when (step) {
                SetupStep.Welcome -> 1f
                SetupStep.Done -> 0.85f
                else -> 0.22f
            },
            label = "shapes",
        )
        BouncingShapes(
            Modifier.fillMaxSize().graphicsLayer { alpha = quiet },
            interactive = true,
            onPoke = haptics::tap,
            // Calm: they're there, but they hold still.
            config = if (calm) ExpressiveConfig.Home.copy(speed = 0f) else ExpressiveConfig.Home,
        )
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(top = TitleBar.height)) {
            val wide = maxWidth > maxHeight && maxWidth >= 640.dp
            Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 40.dp else 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp)) {
                        if (step != SetupStep.Welcome) IconButton(onClick = ::back, enabled = !leaving) {
                            Icon(painterResource(R.drawable.ms_arrow_back), "Back")
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (step != SetupStep.Welcome) SetupProgress(steps - SetupStep.Welcome, step)
                    }
                    Spacer(Modifier.size(48.dp))
                }
                val motion = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = step,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        val way = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        if (calm) fadeIn() togetherWith fadeOut()
                        else (slideInHorizontally(motion.slowSpatialSpec()) { way * it / 3 } + fadeIn(motion.defaultEffectsSpec()) +
                            scaleIn(motion.slowSpatialSpec(), initialScale = 0.9f)) togetherWith
                            (slideOutHorizontally(motion.defaultSpatialSpec()) { -way * it / 4 } + fadeOut(motion.fastEffectsSpec()) +
                                scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f))
                    },
                    label = "setupStep",
                ) { s ->
                    when (s) {
                        SetupStep.Welcome -> WelcomeStep(
                            wide,
                            onRestore = {
                                restoring = true
                                go(SetupStep.Restore)
                            },
                            onCode = { code = true },
                        )
                        SetupStep.Restore -> RestoreStep(wide, onCode = { code = true })
                        SetupStep.Music -> MusicStep(wide, library, music)
                        SetupStep.Look -> LookStep(wide, settings, change, onCode = { code = true })
                        SetupStep.Layout -> LayoutStep(wide, settings, change)
                        SetupStep.Lyrics -> LyricsStep(wide, settings, change)
                        SetupStep.Devices -> DevicesStep(wide)
                        SetupStep.Done -> DoneStep(wide)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (step != SetupStep.Done) TextButton(onClick = { onward(skipped = true) }) {
                        Text(if (step == SetupStep.Welcome) "Skip setup" else "Skip")
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        Button(
                            onClick = ::act,
                            enabled = !leaving,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.heightIn(min = 64.dp).widthIn(min = 180.dp),
                        ) {
                            Text(primary, style = MaterialTheme.typography.titleMediumEmphasized)
                            Spacer(Modifier.size(10.dp))
                            Icon(painterResource(if (step == SetupStep.Done) R.drawable.ms_check else R.drawable.ms_arrow_forward), null, Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
        WindowButtons(Modifier.align(Alignment.TopCenter))
    }
    if (code) PresetCodeDialog(change) { code = false }
}
