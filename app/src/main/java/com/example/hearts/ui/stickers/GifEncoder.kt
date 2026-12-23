package com.example.hearts.ui.stickers

import java.io.ByteArrayOutputStream

/**
 * Writes an animated GIF from ARGB frames, with no Android classes so it can be unit tested.
 *
 * Colours are mapped to a fixed 252-colour palette (6 red x 7 green x 6 blue levels). Pixels that
 * are unchanged from the previous frame are written as transparent, which keeps videos small.
 */
object GifEncoder {
    private const val TRANSPARENT = 255
    private const val PALETTE_SIZE = 252

    fun encode(frames: List<IntArray>, width: Int, height: Int, delayCentis: Int): ByteArray {
        require(frames.isNotEmpty() && width > 0 && height > 0)
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray())
        out.le16(width); out.le16(height)
        out.write(0xF7); out.write(0); out.write(0)
        for (i in 0 until 256) {
            if (i < PALETTE_SIZE) {
                out.write(i / 42 * 255 / 5); out.write(i / 6 % 7 * 255 / 6); out.write(i % 6 * 255 / 5)
            } else {
                out.write(0); out.write(0); out.write(0)
            }
        }
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B) + "NETSCAPE2.0".toByteArray() + byteArrayOf(3, 1, 0, 0, 0))
        var previous: ByteArray? = null
        for (frame in frames) {
            val indices = quantize(frame)
            val data = ByteArray(indices.size) { i ->
                if (previous != null && previous[i] == indices[i]) TRANSPARENT.toByte() else indices[i]
            }
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x05))
            out.le16(delayCentis)
            out.write(TRANSPARENT); out.write(0)
            out.write(0x2C)
            out.le16(0); out.le16(0); out.le16(width); out.le16(height)
            out.write(0)
            out.write(8)
            val packed = lzw(data)
            var pos = 0
            while (pos < packed.size) {
                val n = minOf(255, packed.size - pos)
                out.write(n); out.write(packed, pos, n); pos += n
            }
            out.write(0)
            previous = indices
        }
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun quantize(frame: IntArray): ByteArray = ByteArray(frame.size) { i ->
        val c = frame[i]
        val r = ((c shr 16 and 255) * 5 + 127) / 255
        val g = ((c shr 8 and 255) * 6 + 127) / 255
        val b = ((c and 255) * 5 + 127) / 255
        (r * 42 + g * 6 + b).toByte()
    }

    private fun ByteArrayOutputStream.le16(v: Int) {
        write(v and 255); write(v shr 8 and 255)
    }

    /** GIF-flavoured LZW with 8-bit symbols. */
    internal fun lzw(data: ByteArray): ByteArray {
        val clear = 256
        val end = 257
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bitCount = 0
        fun put(code: Int, bits: Int) {
            buffer = buffer or (code shl bitCount)
            bitCount += bits
            while (bitCount >= 8) {
                out.write(buffer and 255); buffer = buffer ushr 8; bitCount -= 8
            }
        }
        var bits = 9
        var next = 258
        val dict = HashMap<Int, Int>(8192)
        put(clear, bits)
        var prefix = data[0].toInt() and 255
        for (i in 1 until data.size) {
            val c = data[i].toInt() and 255
            val key = (prefix shl 8) or c
            val code = dict[key]
            if (code != null) {
                prefix = code
            } else {
                put(prefix, bits)
                dict[key] = next++
                if (next > (1 shl bits) && bits < 12) bits++
                if (next >= 4096) {
                    put(clear, bits)
                    dict.clear(); next = 258; bits = 9
                }
                prefix = c
            }
        }
        put(prefix, bits)
        if (next < 4096) {
            next++
            if (next > (1 shl bits) && bits < 12) bits++
        }
        put(end, bits)
        if (bitCount > 0) out.write(buffer and 255)
        return out.toByteArray()
    }
}
