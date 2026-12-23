package com.example.hearts.game

import com.example.hearts.ui.game.REACTION_EMOJIS
import com.example.hearts.ui.game.STICKERS
import com.example.hearts.ui.game.STICKER_PREFIX
import com.example.hearts.ui.game.isReactionCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerTest {
    @Test
    fun everyStickerHasAUniquePrefixedCode() {
        assertTrue(STICKERS.all { it.code.startsWith(STICKER_PREFIX) })
        assertEquals(STICKERS.size, STICKERS.map { it.code }.toSet().size)
    }

    @Test
    fun onlyKnownReactionsAreAccepted() {
        assertTrue(isReactionCode(REACTION_EMOJIS.first()))
        assertTrue(isReactionCode(STICKERS.first().code))
        assertFalse(isReactionCode("gif:nonsense"))
        assertFalse(isReactionCode("hello"))
    }
}
