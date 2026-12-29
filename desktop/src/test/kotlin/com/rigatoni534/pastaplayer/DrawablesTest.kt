package com.rigatoni534.pastaplayer

import androidx.compose.ui.res.loadXmlImageVector
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Test
import org.xml.sax.InputSource

class DrawablesTest {
    /** The PC reads the phone's drawings with a stricter reader: a colour it doesn't know takes the app down. */
    @Test
    fun everyDrawingOpensOnPc() {
        val broken = R.drawables.filter { it.endsWith(".xml") }.filter { name ->
            val bytes = R::class.java.getResourceAsStream("/drawable/$name")!!.use { it.readBytes() }
            bytes.decodeToString().contains("<vector") && runCatching { loadXmlImageVector(InputSource(bytes.inputStream()), Density(1f)) }.isFailure
        }
        assertEquals(emptyList<String>(), broken)
    }
}
