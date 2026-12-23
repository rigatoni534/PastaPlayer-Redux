package com.rigatoni534.pastaplayer.stats

import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StatsTest {
    @Test fun playsAndSkips() {
        assertTrue(ListeningRules.isPlay(30_000, 200_000))
        assertFalse(ListeningRules.isPlay(29_000, 200_000))
        assertTrue(ListeningRules.isPlay(15_000, 30_000))
        assertTrue(ListeningRules.isSkip(5_000, 200_000, byHand = true, goingBack = false))
        assertFalse(ListeningRules.isSkip(5_000, 200_000, byHand = false, goingBack = false))
        assertFalse(ListeningRules.isSkip(5_000, 200_000, byHand = true, goingBack = true))
        assertFalse(ListeningRules.isSkip(150_000, 200_000, byHand = true, goingBack = false))
    }

    @Test fun ranges() {
        val now = LocalDateTime.of(2026, 12, 23, 15, 30) // a Wednesday
        assertEquals(LocalDateTime.of(2026, 12, 20, 0, 0), StatsRange.Week.start(now, DayOfWeek.SUNDAY))
        assertEquals(3, StatsRange.Week.barOf(now, StatsRange.Week.start(now, DayOfWeek.SUNDAY)))
        assertEquals(31, StatsRange.Month.bars(now.toLocalDate()))
        assertEquals(22, StatsRange.Month.barOf(now, StatsRange.Month.start(now, DayOfWeek.SUNDAY)))
        assertEquals(11, StatsRange.Year.barOf(now, StatsRange.Year.start(now, DayOfWeek.SUNDAY)))
        assertEquals(15, StatsRange.Day.barOf(now, StatsRange.Day.start(now, DayOfWeek.SUNDAY)))
    }

    @Test fun times() {
        assertEquals(listOf("40 s", "12 min", "3 h", "3 h 5 min"), listOf(40_000L, 725_000L, 10_800_000L, 11_100_000L).map(::listeningTime))
    }
}
