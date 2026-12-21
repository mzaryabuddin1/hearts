package com.example.hearts.game

import com.example.hearts.ui.game.seatBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeatBadgeTest {
    @Test
    fun nobodyIsMarkedWhileEveryoneIsLevel() {
        assertNull(seatBadge(listOf(0, 0, 0, 0), 0))
        assertNull(seatBadge(listOf(7, 7, 7, 7), 2))
    }

    @Test
    fun aPlayerStillOnZeroIsOnFire() {
        val scores = listOf(0, 5, 12, 3)
        assertEquals("🔥", seatBadge(scores, 0))
        assertNull(seatBadge(scores, 1))
    }

    @Test
    fun theLeaderWearsTheCrownOnceNobodyIsOnZero() {
        val scores = listOf(14, 9, 22, 31)
        assertEquals("👑", seatBadge(scores, 1))
        assertNull(seatBadge(scores, 0))
    }

    @Test
    fun tiesShareTheBadge() {
        val scores = listOf(4, 4, 9, 20)
        assertEquals("👑", seatBadge(scores, 0))
        assertEquals("👑", seatBadge(scores, 1))
    }
}
