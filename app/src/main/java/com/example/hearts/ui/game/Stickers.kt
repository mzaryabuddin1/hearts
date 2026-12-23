package com.example.hearts.ui.game

/** How a sticker moves while it is on screen. */
enum class StickerStyle { BOUNCE, SHAKE, DROP, SWAY, SPIN, PULSE, WIGGLE }

/**
 * A big animated reaction ("GIF"): an emoji that moves, with a caption. It is sent exactly
 * like an emoji reaction, using [code] (always "gif:...") as the reaction text, so older
 * versions of the app simply ignore the ones they don't know.
 */
data class Sticker(val code: String, val emoji: String, val caption: String, val style: StickerStyle)

val STICKERS = listOf(
    Sticker("gif:gg", "🏆", "GG!", StickerStyle.BOUNCE),
    Sticker("gif:facepalm", "🤦", "Facepalm", StickerStyle.SHAKE),
    Sticker("gif:mic", "🎤", "Mic drop", StickerStyle.DROP),
    Sticker("gif:popcorn", "🍿", "Drama!", StickerStyle.BOUNCE),
    Sticker("gif:oops", "😬", "Oops...", StickerStyle.SHAKE),
    Sticker("gif:burn", "🔥", "Burn!", StickerStyle.PULSE),
    Sticker("gif:sneaky", "🐍", "Sneaky...", StickerStyle.WIGGLE),
    Sticker("gif:rip", "💀", "RIP", StickerStyle.SWAY),
    Sticker("gif:dance", "🕺", "Let's go!", StickerStyle.SWAY),
    Sticker("gif:cheers", "🍻", "Cheers!", StickerStyle.WIGGLE),
    Sticker("gif:boom", "💥", "BOOM!", StickerStyle.PULSE),
    Sticker("gif:nope", "🙅", "Nope!", StickerStyle.SPIN),
)

const val STICKER_PREFIX = "gif:"

fun stickerFor(code: String): Sticker? = STICKERS.firstOrNull { it.code == code }

/** Whether [text] is something a player may send as a reaction: an emoji or a sticker. */
fun isReactionCode(text: String): Boolean =
    text in REACTION_EMOJIS || stickerFor(text) != null || decodeImageReaction(text) != null
