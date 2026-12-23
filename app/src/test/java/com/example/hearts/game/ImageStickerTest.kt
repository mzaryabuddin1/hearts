package com.example.hearts.game

import com.example.hearts.ui.game.IMAGE_MAX_BYTES
import com.example.hearts.ui.game.IMAGE_PREFIX
import com.example.hearts.ui.game.ImageKind
import com.example.hearts.ui.game.decodeImageReaction
import com.example.hearts.ui.game.imageReactionCode
import com.example.hearts.ui.game.isReactionCode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageStickerTest {
    private fun gif(size: Int = 200) = ByteArray(size).also { "GIF89a".toByteArray().copyInto(it) }
    private fun png() = ByteArray(64).also { byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()).copyInto(it) }

    @Test
    fun picturesAreRecognisedByTheirFirstBytes() {
        assertTrue(ImageKind.isGif(gif()))
        assertTrue(ImageKind.isAnimated(gif()))
        assertTrue(ImageKind.isPng(png()))
        assertFalse(ImageKind.isAnimated(png()))
        assertFalse(ImageKind.isSupported(ByteArray(100)))
    }

    @Test
    fun aPictureSurvivesTheRoundTripThroughAReaction() {
        val bytes = gif(5000)
        val code = imageReactionCode(bytes)
        assertTrue(code.startsWith(IMAGE_PREFIX))
        assertArrayEquals(bytes, decodeImageReaction(code))
        assertTrue(isReactionCode(code))
    }

    @Test
    fun badOrOversizedPicturesAreRefused() {
        assertNull(decodeImageReaction(imageReactionCode(ByteArray(300))))   // not a picture
        assertNull(decodeImageReaction(imageReactionCode(gif(IMAGE_MAX_BYTES + 1000)))) // too big
        assertNull(decodeImageReaction("img:@@@not base64@@@@@@@@"))
        assertFalse(isReactionCode("img:AAAA"))
        assertNotNull(decodeImageReaction(imageReactionCode(gif())))
    }
}
