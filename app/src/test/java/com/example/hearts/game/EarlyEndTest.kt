package com.example.hearts.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A round ends as soon as every heart and the queen of spades have been played. */
class EarlyEndTest {

    private fun state(vararg hands: String, trick: List<Play> = emptyList(), leader: Int = 0) =
        GameState(
            hands = hands.map { Card.listOf(*it.split(" ").filter(String::isNotEmpty).toTypedArray()) },
            scores = List(4) { 0 },
            handNumber = 0,
            passDirection = PassDirection.HOLD,
            phase = Phase.PLAYING,
            currentTrick = Trick(leader, trick),
            taken = List(4) { emptyList() },
            tricksPlayed = 8,
            heartsBroken = true,
        )

    @Test
    fun roundEndsWhenLastPointCardIsTaken() {
        // Seat 0 leads the last heart; afterwards nobody holds a point card but cards remain.
        var g = state("AH 2C 3C", "2D 3D 4D", "5D 6D 7D", "8D 9D 10D", leader = 0)
        g = HeartsEngine.playCard(g, 0, Card.of("AH"))
        g = HeartsEngine.playCard(g, 1, Card.of("2D"))
        g = HeartsEngine.playCard(g, 2, Card.of("5D"))
        assertEquals(Phase.PLAYING, g.phase)
        g = HeartsEngine.playCard(g, 3, Card.of("8D"))
        assertEquals(Phase.HAND_OVER, g.phase)
        assertEquals(1, g.scores.sum())
    }

    @Test
    fun roundContinuesWhilePointsRemain() {
        var g = state("2C 2H 3C", "2D 3D 4D", "5D 6D 7D", "8D 9D 10D", leader = 0)
        g = HeartsEngine.playCard(g, 0, Card.of("2C"))
        g = HeartsEngine.playCard(g, 1, Card.of("2D"))
        g = HeartsEngine.playCard(g, 2, Card.of("5D"))
        g = HeartsEngine.playCard(g, 3, Card.of("8D"))
        assertEquals(Phase.PLAYING, g.phase)
        assertTrue(g.pointsLeft > 0)
    }
}
