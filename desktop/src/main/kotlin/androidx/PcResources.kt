package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import com.rigatoni534.pastaplayer.R
import org.xml.sax.InputSource
import java.util.concurrent.ConcurrentHashMap

private val drawings = ConcurrentHashMap<Int, ImageVector>()
private val pictures = ConcurrentHashMap<Int, Painter>()

/** The same drawings as in the phone app, straight from its files. */
@Composable
fun painterResource(id: Int): Painter {
    val density = LocalDensity.current
    val name = R.drawables[id - 1]
    fun open() = checkNotNull(R::class.java.getResourceAsStream("/drawable/$name")) { "No $name" }
    if (!name.endsWith(".xml")) return pictures.getOrPut(id) { BitmapPainter(open().use { it.readBytes() }.decodeToImageBitmap()) }
    return rememberVectorPainter(drawings.getOrPut(id) { open().use { loadXmlImageVector(InputSource(it), density) } })
}
