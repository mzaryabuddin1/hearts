package com.example.hearts.ui.stickers

import java.io.ByteArrayOutputStream

/**
 * Writes an animated GIF from ARGB frames, with no Android classes so it can be unit tested.
 *
 * The 255 colours are chosen from the pictures themselves (median cut), so photos and video look
 * far better than with a fixed palette. Pixels unchanged from the previous frame are written as
 * transparent, which keeps videos small.
 */
object GifEncoder {
    private const val TRANSPARENT = 255

    fun encode(frames: List<IntArray>, width: Int, height: Int, delayCentis: Int): ByteArray {
        require(frames.isNotEmpty() && width > 0 && height > 0)
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray())
        out.le16(width); out.le16(height)
        out.write(0xF7); out.write(0); out.write(0)
        val (palette, lookup) = buildPalette(frames)
        for (i in 0 until 256) {
            val rgb = palette.getOrElse(i) { 0 }
            out.write(rgb shr 16 and 255); out.write(rgb shr 8 and 255); out.write(rgb and 255)
        }
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B) + "NETSCAPE2.0".toByteArray() + byteArrayOf(3, 1, 0, 0, 0))
        var previous: ByteArray? = null
        for (frame in frames) {
            val indices = ByteArray(frame.size) { i -> lookup[key15(frame[i])].toByte() }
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

    private fun key15(c: Int) = ((c shr 19 and 31) shl 10) or ((c shr 11 and 31) shl 5) or (c shr 3 and 31)

    /** Median cut: returns up to 255 palette colours (0xRRGGBB) and a 15-bit colour to index table. */
    private fun buildPalette(frames: List<IntArray>): Pair<IntArray, IntArray> {
        val hist = IntArray(32768)
        for (f in frames) for (c in f) hist[key15(c)]++
        val colours = (0 until 32768).filter { hist[it] > 0 }.toIntArray()
        val boxes = ArrayList<IntArray>()
        boxes += colours
        fun channel(k: Int, ch: Int) = when (ch) { 0 -> k shr 10 and 31; 1 -> k shr 5 and 31; else -> k and 31 }
        fun range(box: IntArray, ch: Int): Int {
            var lo = 31; var hi = 0
            for (k in box) { val v = channel(k, ch); if (v < lo) lo = v; if (v > hi) hi = v }
            return hi - lo
        }
        fun weight(box: IntArray): Long { var n = 0L; for (k in box) n += hist[k]; return n }
        while (boxes.size < TRANSPARENT) {
            var best = -1; var bestWeight = -1L
            for ((i, b) in boxes.withIndex()) {
                if (b.size > 1) { val w = weight(b); if (w > bestWeight) { bestWeight = w; best = i } }
            }
            if (best < 0) break
            val box = boxes[best]
            val ch = (0..2).maxByOrNull { range(box, it) }!!
            val sorted = box.sortedBy { channel(it, ch) }
            var running = 0L; var cut = 1
            for ((i, k) in sorted.withIndex()) {
                running += hist[k]
                if (running * 2 >= bestWeight) { cut = (i + 1).coerceIn(1, sorted.size - 1); break }
            }
            boxes[best] = sorted.subList(0, cut).toIntArray()
            boxes += sorted.subList(cut, sorted.size).toIntArray()
        }
        val palette = IntArray(boxes.size)
        val lookup = IntArray(32768)
        for ((index, box) in boxes.withIndex()) {
            var r = 0L; var g = 0L; var b = 0L; var n = 0L
            for (k in box) {
                val w = hist[k].toLong()
                r += (k shr 10 and 31) * w; g += (k shr 5 and 31) * w; b += (k and 31) * w; n += w
                lookup[k] = index
            }
            fun expand(v: Long) = ((v / n).toInt() shl 3) or ((v / n).toInt() shr 2)
            palette[index] = (expand(r) shl 16) or (expand(g) shl 8) or expand(b)
        }
        return palette to lookup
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
