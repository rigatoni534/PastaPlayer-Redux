package com.rigatoni534.pastaplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class OnlyOneTest {
    @Test
    fun `the second one finds the first and wakes it`() {
        val file = Files.createTempDirectory("pp").resolve("open").toFile()
        // What one that crashed leaves behind doesn't count.
        file.writeText("")
        assertFalse(OnlyOne.isOpen(file))
        val woken = CountDownLatch(1)
        OnlyOne.onAgain = woken::countDown
        assertTrue(OnlyOne.isOpen(file))
        assertTrue(woken.await(5, TimeUnit.SECONDS))
        OnlyOne.onAgain = {}
    }
}
