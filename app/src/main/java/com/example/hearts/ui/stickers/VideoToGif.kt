package com.example.hearts.ui.stickers

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.hearts.ui.game.IMAGE_MAX_BYTES

/** Turns the start of a video into a small animated GIF that fits the sticker size limit. */
object VideoToGif {
    private class Attempt(val width: Int, val fps: Int, val seconds: Float)

    // Tried in order until the GIF is small enough.
    private val attempts = listOf(
        Attempt(240, 10, 3f),
        Attempt(200, 8, 3f),
        Attempt(160, 8, 2.5f),
        Attempt(128, 6, 2f),
    )

    /** Returns the GIF bytes, or null if the video can't be read or can't be made small enough. */
    fun convert(context: Context, uri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
            for (a in attempts) {
                val gif = render(retriever, durationMs, a) ?: continue
                if (gif.size <= IMAGE_MAX_BYTES) return gif
            }
            return null
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun render(r: MediaMetadataRetriever, durationMs: Long, a: Attempt): ByteArray? {
        val clipMs = minOf(durationMs, (a.seconds * 1000).toLong())
        val count = (clipMs * a.fps / 1000).toInt().coerceAtLeast(1)
        val frames = ArrayList<IntArray>(count)
        var w = 0
        var h = 0
        for (i in 0 until count) {
            val frame = r.getFrameAtTime(i * 1_000_000L / a.fps, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
            if (w == 0) {
                w = a.width
                h = (frame.height * a.width / frame.width.toFloat()).toInt().coerceAtLeast(2)
            }
            val scaled = Bitmap.createScaledBitmap(frame, w, h, true)
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            frames += pixels
            if (scaled !== frame) scaled.recycle()
            frame.recycle()
        }
        if (frames.isEmpty()) return null
        return GifEncoder.encode(frames, w, h, delayCentis = 100 / a.fps)
    }
}
