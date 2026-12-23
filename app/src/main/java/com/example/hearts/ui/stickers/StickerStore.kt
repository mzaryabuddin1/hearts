package com.example.hearts.ui.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.hearts.ui.game.IMAGE_MAX_BYTES
import com.example.hearts.ui.game.ImageKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** The player's own stickers, kept in the app's private storage so they can be sent later. */
class StickerStore(context: Context) {
    private val dir = File(context.filesDir, "stickers").apply { mkdirs() }

    sealed interface Added {
        data class Saved(val file: File) : Added
        data class Rejected(val reason: String) : Added
    }

    fun list(): List<File> = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun read(file: File): ByteArray? = runCatching { file.readBytes() }.getOrNull()

    fun delete(file: File) {
        file.delete()
    }

    /** Reads the picture the player chose, makes it small enough to send and saves it. */
    fun add(context: Context, uri: Uri): Added {
        if (list().size >= MAX_STICKERS) return Added.Rejected("You can keep up to $MAX_STICKERS stickers. Long-press one to remove it.")
        if (context.contentResolver.getType(uri)?.startsWith("video/") == true) {
            val gif = VideoToGif.convert(context, uri)
                ?: return Added.Rejected("Couldn't turn that video into a small GIF. Try a shorter clip.")
            val file = File(dir, "${UUID.randomUUID()}.gif")
            return runCatching { file.writeBytes(gif); Added.Saved(file) }
                .getOrElse { Added.Rejected("Couldn't save the sticker.") }
        }
        val raw = readLimited(context, uri) ?: return Added.Rejected("That file is too big or can't be read.")
        if (!ImageKind.isSupported(raw)) return Added.Rejected("Pick a GIF, PNG, JPG or WebP picture.")
        val ready: ByteArray = if (ImageKind.isAnimated(raw)) {
            if (raw.size > IMAGE_MAX_BYTES) {
                return Added.Rejected("That GIF is ${raw.size / 1000} KB. Pick one under ${IMAGE_MAX_BYTES / 1000} KB (most GIF sites offer a smaller size).")
            }
            raw
        } else {
            shrink(raw) ?: return Added.Rejected("Couldn't open that picture.")
        }
        val ext = when {
            ImageKind.isGif(ready) -> "gif"
            ImageKind.isPng(ready) -> "png"
            ImageKind.isJpeg(ready) -> "jpg"
            else -> "webp"
        }
        val file = File(dir, "${UUID.randomUUID()}.$ext")
        return runCatching { file.writeBytes(ready); Added.Saved(file) }
            .getOrElse { Added.Rejected("Couldn't save the sticker.") }
    }

    private fun readLimited(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_READ_BYTES) return null
            }
            out.toByteArray()
        }
    }.getOrNull()

    /** Still pictures are scaled down (longest side 360 px) and re-saved until they fit the limit. */
    private fun shrink(raw: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 720) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val scale = minOf(1f, 360f / maxOf(decoded.width, decoded.height))
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true)
        } else decoded
        val hasAlpha = bitmap.hasAlpha()
        for (quality in listOf(88, 75, 60, 45)) {
            val out = ByteArrayOutputStream()
            val ok = if (hasAlpha) bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            else bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (ok && out.size() <= IMAGE_MAX_BYTES) return out.toByteArray()
            if (hasAlpha) break
        }
        return null
    }

    companion object {
        const val MAX_STICKERS = 30
        private const val MAX_READ_BYTES = 12 * 1024 * 1024
    }
}
