package com.rigatoni534.pastaplayer

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes a 16-bit WAV of [seconds]; [sample] gives each channel's value (-1..1) at sample i. */
fun wav(file: File, rate: Int, channels: Int, seconds: Double, sample: (i: Int, channel: Int) -> Float): File {
    val n = (rate * seconds).toInt()
    val size = n * channels * 2
    val b = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
    b.putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate * channels * 2).putShort((channels * 2).toShort()).putShort(16)
    b.put("data".toByteArray()).putInt(size)
    for (i in 0 until n) for (c in 0 until channels) b.putShort((sample(i, c) * 32767).toInt().toShort())
    file.writeBytes(b.array())
    return file
}

val songsFolder = File(System.getProperty("pastaplayer.songs"))
