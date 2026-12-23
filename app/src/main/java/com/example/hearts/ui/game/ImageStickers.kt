package com.example.hearts.ui.game

import kotlin.io.encoding.Base64

/** Biggest picture that may be sent to the table (it travels through the room database). */
const val IMAGE_MAX_BYTES = 900_000

/** Reaction text for a picture: "img:" followed by the file, Base64 encoded. */
const val IMAGE_PREFIX = "img:"

/** How long a picture stays on screen (and in the room), longer than an emoji so slow phones can load it. */
const val IMAGE_SHOW_MS = 6000L

/** What kind of picture a byte array is, judged by its first bytes only. */
object ImageKind {
    fun isGif(b: ByteArray) = b.size > 10 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() &&
        b[2] == 'F'.code.toByte() && b[3] == '8'.code.toByte()

    fun isPng(b: ByteArray) = b.size > 10 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() &&
        b[2] == 'N'.code.toByte() && b[3] == 'G'.code.toByte()

    fun isJpeg(b: ByteArray) = b.size > 10 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()

    fun isWebp(b: ByteArray) = b.size > 16 && String(b, 0, 4, Charsets.ISO_8859_1) == "RIFF" &&
        String(b, 8, 4, Charsets.ISO_8859_1) == "WEBP"

    /** Animated WebP files carry an "ANIM" chunk near the start. */
    fun isAnimatedWebp(b: ByteArray) = isWebp(b) &&
        String(b, 0, minOf(b.size, 64), Charsets.ISO_8859_1).contains("ANIM")

    fun isSupported(b: ByteArray) = isGif(b) || isPng(b) || isJpeg(b) || isWebp(b)

    /** Pictures that move: these can't be shrunk by the app, only sent as they are. */
    fun isAnimated(b: ByteArray) = isGif(b) || isAnimatedWebp(b)
}

fun imageReactionCode(bytes: ByteArray): String = IMAGE_PREFIX + Base64.encode(bytes)

/** Cheap check on the text alone: right prefix and a length that can't be over the size limit. */
fun looksLikeImageReaction(text: String): Boolean =
    text.startsWith(IMAGE_PREFIX) && text.length in (IMAGE_PREFIX.length + 16)..(IMAGE_PREFIX.length + IMAGE_MAX_BYTES / 3 * 4 + 8)

/** The picture inside a reaction, or null if it isn't a valid, supported, small-enough picture. */
fun decodeImageReaction(text: String): ByteArray? {
    if (!looksLikeImageReaction(text)) return null
    val bytes = runCatching { Base64.decode(text.substring(IMAGE_PREFIX.length)) }.getOrNull() ?: return null
    return bytes.takeIf { it.size <= IMAGE_MAX_BYTES && ImageKind.isSupported(it) }
}

fun reactionShowMs(code: String): Long = if (code.startsWith(IMAGE_PREFIX)) IMAGE_SHOW_MS else REACTION_SHOW_MS
