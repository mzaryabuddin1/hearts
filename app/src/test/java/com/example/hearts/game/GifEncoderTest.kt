package com.example.hearts.game

import com.example.hearts.ui.game.ImageKind
import com.example.hearts.ui.stickers.GifEncoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GifEncoderTest {
    /** Minimal GIF LZW decoder, used to prove the encoder's output reads back exactly. */
    private fun unlzw(data: ByteArray, count: Int): ByteArray {
        val out = ArrayList<Byte>()
        val table = ArrayList<List<Byte>>()
        fun reset() { table.clear(); for (i in 0 until 256) table.add(listOf(i.toByte())); table.add(emptyList()); table.add(emptyList()) }
        reset()
        var bits = 9; var pos = 0; var prev: List<Byte>? = null
        fun read(): Int {
            var v = 0
            for (i in 0 until bits) { v = v or (((data[pos shr 3].toInt() shr (pos and 7)) and 1) shl i); pos++ }
            return v
        }
        while (true) {
            val code = read()
            if (code == 256) { reset(); bits = 9; prev = null; continue }
            if (code == 257) break
            val entry = if (code < table.size) table[code] else prev!! + prev[0]
            out.addAll(entry)
            if (prev != null) table.add(prev + entry[0])
            prev = entry
            if (table.size >= (1 shl bits) && bits < 12) bits++
        }
        assertEquals(count, out.size)
        return out.toByteArray()
    }

    @Test
    fun lzwRoundTripsRandomAndRepetitiveData() {
        val random = Random(7)
        for (size in listOf(1, 2, 50, 5000, 60000)) {
            val noisy = ByteArray(size) { random.nextInt(256).toByte() }
            assertArrayEquals(noisy, unlzw(GifEncoder.lzw(noisy), size))
            val flat = ByteArray(size) { (it / 40 % 5).toByte() }
            assertArrayEquals(flat, unlzw(GifEncoder.lzw(flat), size))
        }
    }

    @Test
    fun encodesAValidAnimatedGif() {
        val frames = List(5) { f -> IntArray(40 * 30) { i -> 0xFF000000.toInt() or (((i + f * 9) % 256) shl 8) } }
        val gif = GifEncoder.encode(frames, 40, 30, 10)
        assertTrue(ImageKind.isGif(gif))
        assertTrue(ImageKind.isAnimated(gif))
        assertEquals(0x3B.toByte(), gif.last())
        assertEquals(5, gif.toList().windowed(3).count { it == listOf<Byte>(0x21, 0xF9.toByte(), 4) })
    }
}
