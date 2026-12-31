package com.rigatoni534.pastaplayer.lyrics

/*
 * How the full screen lyrics are filmed: how the camera moves while a line is on, how one line gives
 * way to the next, and where the song holds back or lets go. Every song has a direction of its own,
 * the same every time it's played.
 */

/** How the camera moves over a line while it's on. */
internal enum class Camera { PushIn, PullOut, PanLeft, PanRight, TiltLeft, TiltRight, Crane, Still }

internal class Shot(
    val camera: Camera,
    /** The line before is swept off sideways, and this one comes in after it. */
    val whip: Boolean,
    /** The song has just let go: this line explodes onto the screen. */
    val drop: Boolean,
    /** The song has gone quiet: nearly nothing moves. */
    val breakdown: Boolean,
)

/**
 * The shot for line [index]. [heat] is how wild the line is, [energy] how loud the song is there and
 * [before] how loud it was just before (each 0..1, a half if it's not known).
 */
internal fun shotOf(seed: Int, index: Int, heat: Float, energy: Float, before: Float): Shot {
    val breakdown = energy < 0.24f && heat < 0.45f
    val drop = !breakdown && energy > 0.62f && energy - before > 0.24f
    val calm = listOf(Camera.PushIn, Camera.PanLeft, Camera.PullOut, Camera.PanRight, Camera.Crane)
    val wild = listOf(Camera.PushIn, Camera.TiltLeft, Camera.PullOut, Camera.TiltRight, Camera.PanLeft, Camera.Crane, Camera.PanRight)
    val choices = if (heat < 0.45f) calm else wild
    // A step that shares nothing with how many there are goes through them all, never one twice running.
    val step = 1 + Math.floorMod(seed / 7, choices.size - 1)
    val camera = choices[Math.floorMod(seed + index.toLong() * (if (choices.size % step == 0) 1 else step), choices.size.toLong()).toInt()]
    val whip = !breakdown && !drop && heat > 0.4f && chance(seed + index * 31) > 0.68f
    return Shot(if (breakdown) Camera.Still else camera, whip, drop, breakdown)
}

/** Where the camera is, [t] (0..1) of the way through a line. [x] and [y] are in screens. */
internal class View {
    var x = 0f
    var y = 0f
    var scale = 1f
    var turn = 0f

    fun at(camera: Camera, t: Float, heat: Float) {
        x = 0f
        y = 0f
        scale = 1f
        turn = 0f
        val e = Pose.ease(t)
        // From one side of rest to the other. The words keep a margin, so none of this takes them off the screen.
        val across = e * 2 - 1
        val much = 0.6f + 0.4f * heat
        when (camera) {
            Camera.PushIn -> scale = 1f + (0.085f * e - 0.045f) * much
            Camera.PullOut -> scale = 1f + (0.045f - 0.085f * e) * much
            Camera.PanLeft -> x = -0.022f * across * much
            Camera.PanRight -> x = 0.022f * across * much
            Camera.TiltLeft -> { turn = -1.8f * across * much; scale = 0.975f + 0.03f * e }
            Camera.TiltRight -> { turn = 1.8f * across * much; scale = 0.975f + 0.03f * e }
            Camera.Crane -> { y = -0.028f * across * much; scale = 0.98f + 0.025f * e }
            Camera.Still -> scale = 1f + 0.012f * e
        }
    }
}
