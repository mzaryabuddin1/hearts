package com.example.hearts.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Claiming the rest of a round once every remaining trick is certainly yours. */
class ClaimTest {

    /** Late in a round, four players, three cards each. Seat 0 leads unless said otherwise. */
    private fun state(vararg hands: String, leader: Int = 0, trick: List<Play> = emptyList(), scores: List<Int> = List(4) { 0 }) =
        GameState(
            hands = hands.map { Card.listOf(*it.split(" ").filter(String::isNotEmpty).toTypedArray()) },
            scores = scores,
            handNumber = 0,
            passDirection = PassDirection.HOLD,
            phase = Phase.PLAYING,
            currentTrick = Trick(leader, trick),
            taken = listOf(emptyList(), Card.listOf("2C", "3C", "4C", "5C"), emptyList(), emptyList()),
            tricksPlayed = 10,
            heartsBroken = true,
        )

    @Test
    fun leaderWithTopCardsInEverySuitCanClaim() {
        val g = state("AH KH AS", "2H 3H 2S", "4H 5H 3S", "6H 7H 4S")
        assertTrue(g.canClaim(0))
    }

    @Test
    fun oneBeatableCardMeansNoClaim() {
        // Seat 0's 9♥ could lose to the 10♥.
        val g = state("AH 9H AS", "2H 10H 2S", "4H 5H 3S", "6H 7H 4S")
        assertFalse(g.canClaim(0))
    }

    @Test
    fun suitsOthersHaveRunOutOfAreSafe() {
        // Nobody else has diamonds, so even the 2♦ wins when led.
        val g = state("AH 2D 3D", "2H 3H 2S", "4H 5H 3S", "6H 7H 4S")
        assertTrue(g.canClaim(0))
    }

    @Test
    fun onlyThePlayerWhoseTurnItIsMayClaim() {
        val g = state("AH KH AS", "2H 3H 2S", "4H 5H 3S", "6H 7H 4S")
        assertFalse(g.canClaim(1))
    }

    @Test
    fun midTrickEveryLegalCardMustWinThisTrickToo() {
        // Seat 3 led the 6♥ and seats 0 and 1 are still to play this trick... seat 0 to play.
        val sure = state("AH KH AS", "2H 3H 2S", "4H 5H 3S", "7H 4S", leader = 3, trick = listOf(Play(3, Card.of("6H"))))
        assertTrue(sure.canClaim(0))

        // 8♥ might lose this trick to the 9♥ still to come from seat 1.
        val unsure = state("AH 8H AS", "2H 9H 2S", "4H 5H 3S", "7H 4S", leader = 3, trick = listOf(Play(3, Card.of("6H"))))
        assertFalse(unsure.canClaim(0))
    }

    @Test
    fun claimingTakesEverythingAndScoresTheRound() {
        val g = state("AH KH AS", "2H 3H 2S", "4H 5H QS", "6H 7H 4S")
        val after = HeartsEngine.claim(g, 0)
        assertEquals(Phase.HAND_OVER, after.phase)
        assertTrue(after.hands.all { it.isEmpty() })
        // 8 hearts + Q♠ still out = 21 points; nothing else was taken this round.
        assertEquals(21, after.claim!!.points)
        assertEquals(listOf(21, 0, 0, 0), after.scores)
        assertEquals(Card.listOf("AH", "KH", "AS"), after.claim!!.cards)
    }

    @Test
    fun claimingAllPointsShootsTheMoon() {
        val g = state("AH KH AS", "2H 3H 2S", "4H 5H QS", "6H 7H 4S").let {
            // Seat 0 already took the other 5 hearts.
            it.copy(taken = listOf(Card.listOf("8H", "9H", "10H", "JH", "QH"), Card.listOf("2C"), emptyList(), emptyList()))
        }
        val after = HeartsEngine.claim(g, 0)
        assertEquals(0, after.lastHandResult!!.moonShooter)
        assertEquals(listOf(0, 26, 26, 26), after.scores)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aClaimThatIsNotSureIsRejected() {
        HeartsEngine.claim(state("AH 9H AS", "2H 10H 2S", "4H 5H 3S", "6H 7H 4S"), 0)
    }

    @Test
    fun nextRoundForgetsTheClaim() {
        val g = HeartsEngine.claim(state("AH KH AS", "2H 3H 2S", "4H 5H QS", "6H 7H 4S"), 0)
        assertNull(HeartsEngine.startNextHand(g).claim)
    }

    @Test
    fun claimSeatTurnsWithTheTable() {
        val g = HeartsEngine.claim(state("AH KH AS", "2H 3H 2S", "4H 5H QS", "6H 7H 4S"), 0)
        assertEquals(3, g.rotatedFor(1).claim!!.seat) // seat 0 is on seat 1's right
    }

    @Test
    fun claimKeepsEveryonesCardsForTheReveal() {
        val g = state("AH KH AS", "2H 3H 2S", "4H 5H 3S", "6H 7H 4S")
        val after = HeartsEngine.claim(g, 0)
        assertEquals(g.hands, after.claim!!.hands)
        // Seen from seat 2, the hands rotate with the seats.
        val seen = after.rotatedFor(2).claim!!
        assertEquals(g.hands[2], seen.hands[0])
        assertEquals(g.hands[0], seen.hands[2])
    }
}
