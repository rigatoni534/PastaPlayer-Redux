package com.rigatoni534.pastaplayer.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PulseTest {
    /** A minute: quiet with no drums, then a kick twice a second. */
    private val map = Pulse.measure(
        FloatArray(3_000) { i -> if (i < 1_500) 0.01f else 0.04f + 0.5f * (1f - (i % 25) / 8f).coerceAtLeast(0f) },
        FloatArray(3_000) { i -> if (i < 1_500) 0.02f else 0.3f },
    )

    @Test
    fun kicksAreWhereTheDrumIs() {
        assertTrue(map.kick(40_000) > 0.6f)
        assertTrue(map.kick(40_300) < 0.3f)
        assertEquals(0f, map.kick(10_000), 0.05f)
        assertEquals(0f, map.kick(-5), 0f)
        assertEquals(0f, map.kick(999_999), 0f)
    }

    @Test
    fun loudPartsHaveMoreEnergyAndDrive() {
        assertTrue(map.energy(40_000, 50_000) > 0.9f)
        assertTrue(map.energy(5_000, 15_000) < 0.1f)
        assertTrue(map.drive(40_000, 50_000) > 0.7f)
        assertTrue(map.drive(5_000, 15_000) < 0.1f)
    }

    @Test
    fun itCanBeKept() {
        assertArrayEquals(map.toBytes(), PulseMap.fromBytes(map.toBytes())!!.toBytes())
        assertEquals(null, PulseMap.fromBytes(byteArrayOf(9, 1, 1)))
    }
}
