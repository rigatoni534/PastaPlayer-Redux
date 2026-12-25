package androidx.graphics.shapes

import android.graphics.Path

private fun List<Cubic>.path() = Path().apply {
    forEachIndexed { i, c ->
        if (i == 0) compose.moveTo(c.anchor0X, c.anchor0Y)
        compose.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    if (isNotEmpty()) compose.close()
}

fun RoundedPolygon.toPath(): Path = cubics.path()

fun Morph.toPath(progress: Float): Path = asCubics(progress).path()
