package com.example.hearts.ui.stickers

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.hearts.ui.game.IMAGE_MAX_BYTES

/** Turns the start of a video into a small animated GIF that fits the sticker size limit. */
object VideoToGif {
    private const val BASE_FPS = 12
    private const val MAX_SECONDS = 3f

    /** Longest side in pixels, frames per second and seconds; the best quality that fits wins. */
    private class Attempt(val longSide: Int, val fps: Int, val seconds: Float)

    private val attempts = listOf(
        Attempt(400, 12, 3f),
        Attempt(340, 12, 3f),
        Attempt(300, 10, 3f),
        Attempt(260, 10, 3f),
        Attempt(220, 8, 3f),
        Attempt(180, 8, 2.5f),
        Attempt(150, 6, 2f),
    )

    /** Returns the GIF bytes, or null if the video can't be read or can't be made small enough. */
    fun convert(context: Context, uri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        val base = ArrayList<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
            val clipMs = minOf(durationMs, (MAX_SECONDS * 1000).toLong())
            val count = (clipMs * BASE_FPS / 1000).toInt().coerceAtLeast(1)
            val top = attempts.first().longSide
            for (i in 0 until count) {
                val frame = retriever.getFrameAtTime(i * 1_000_000L / BASE_FPS, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                base += fit(frame, top)
            }
            if (base.isEmpty()) return null
            for (a in attempts) {
                val gif = render(base, a)
                if (gif.size <= IMAGE_MAX_BYTES) return gif
            }
            return null
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { retriever.release() }
            base.forEach { it.recycle() }
        }
    }

    /** Scales so the longer side is at most [longSide]; frames that already fit are kept as they are. */
    private fun fit(frame: Bitmap, longSide: Int): Bitmap {
        val scale = minOf(1f, longSide / maxOf(frame.width, frame.height).toFloat())
        if (scale >= 1f) return frame
        val scaled = Bitmap.createScaledBitmap(
            frame, (frame.width * scale).toInt().coerceAtLeast(2), (frame.height * scale).toInt().coerceAtLeast(2), true,
        )
        frame.recycle()
        return scaled
    }

    private fun render(base: List<Bitmap>, a: Attempt): ByteArray {
        val wanted = (a.seconds * a.fps).toInt().coerceAtLeast(1)
        val picked = (0 until wanted).map { (it * BASE_FPS / a.fps).coerceAtMost(base.size - 1) }
            .distinct().map { base[it] }
        val first = picked.first()
        val scale = minOf(1f, a.longSide / maxOf(first.width, first.height).toFloat())
        val w = (first.width * scale).toInt().coerceAtLeast(2)
        val h = (first.height * scale).toInt().coerceAtLeast(2)
        val frames = picked.map { src ->
            val bmp = if (w == src.width && h == src.height) src else Bitmap.createScaledBitmap(src, w, h, true)
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            if (bmp !== src) bmp.recycle()
            pixels
        }
        return GifEncoder.encode(frames, w, h, delayCentis = 100 / a.fps)
    }
}
