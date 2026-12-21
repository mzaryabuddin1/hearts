package com.example.hearts.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {

    private fun cards(vararg codes: String) = Card.listOf(*codes)

    private fun trickOf(leader: Int, vararg codes: String) =
        Trick(leader, codes.mapIndexed { i, code -> Play((leader + i) % PLAYER_COUNT, Card.of(code)) })

    // ---- Follow suit ----

    @Test
    fun mustFollowSuitWhenAble() {
        val hand = cards("3C", "KC", "5D", "QS", "2H")
        val legal = Rules.legalPlays(hand, trickOf(1, "9C"), heartsBroken = false, isFirstTrick = false)
        assertEquals(cards("3C", "KC").toSet(), legal.toSet())
    }

    @Test
    fun voidInSuitMayPlayAnything() {
        val hand = cards("5D", "QS", "2H")
        val legal = Rules.legalPlays(hand, trickOf(1, "9C"), heartsBroken = false, isFirstTrick = false)
        assertEquals(hand.toSet(), legal.toSet())
    }

    @Test
    fun firstTrickMustBeLedWithTwoOfClubs() {
        val hand = cards("2C", "AC", "5D", "AH")
        val legal = Rules.legalPlays(hand, Trick(0), heartsBroken = false, isFirstTrick = true)
        assertEquals(listOf(Card.TWO_OF_CLUBS), legal)
    }

    @Test
    fun firstTrickVoidPlayerMayNotDumpPoints() {
        val hand = cards("5D", "QS", "2H", "KS")
        val legal = Rules.legalPlays(hand, trickOf(0, "2C"), heartsBroken = false, isFirstTrick = true)
        assertEquals(cards("5D", "KS").toSet(), legal.toSet())
    }

    @Test
    fun firstTrickVoidPlayerWithOnlyPointsMayPlayThem() {
        val hand = cards("QS", "2H", "9H")
        val legal = Rules.legalPlays(hand, trickOf(0, "2C"), heartsBroken = false, isFirstTrick = true)
        assertEquals(hand.toSet(), legal.toSet())
    }

    // ---- Hearts breaking ----

    @Test
    fun cannotLeadHeartsBeforeBroken() {
        val hand = cards("3C", "5D", "2H", "AH")
        val legal = Rules.legalPlays(hand, Trick(0), heartsBroken = false, isFirstTrick = false)
        assertEquals(cards("3C", "5D").toSet(), legal.toSet())
    }

    @Test
    fun canLeadHeartsWhenHoldingOnlyHearts() {
        val hand = cards("2H", "AH")
        val legal = Rules.legalPlays(hand, Trick(0), heartsBroken = false, isFirstTrick = false)
        assertEquals(hand.toSet(), legal.toSet())
    }

    @Test
    fun canLeadHeartsOnceBroken() {
        val hand = cards("3C", "5D", "2H", "AH")
        val legal = Rules.legalPlays(hand, Trick(0), heartsBroken = true, isFirstTrick = false)
        assertEquals(hand.toSet(), legal.toSet())
    }

    @Test
    fun playingAHeartBreaksHeartsButQueenOfSpadesDoesNot() {
        // Hold hand (hand 3), so no passing. Seat 0: clubs, 1: diamonds, 2: spades, 3: hearts.
        val deck = Suit.entries.flatMap { suit -> Rank.entries.map { Card(it, suit) } }
        var state = HeartsEngine.deal(handNumber = 3, scores = List(4) { 0 }, deck = deck)
        assertEquals(Phase.PLAYING, state.phase)
        assertEquals(0, state.currentPlayer)

        state = HeartsEngine.playCard(state, 0, Card.of("2C"))
        state = HeartsEngine.playCard(state, 1, Card.of("2D"))
        // Seat 2 holds only spades and can't dump the queen on the first trick.
        assertFalse(Card.QUEEN_OF_SPADES in state.legalPlays(2))
        state = HeartsEngine.playCard(state, 2, Card.of("2S"))
        assertFalse(state.heartsBroken)
        // Seat 3 holds only hearts, so may discard one even on the first trick.
        state = HeartsEngine.playCard(state, 3, Card.of("2H"))
        assertTrue(state.heartsBroken)
        assertEquals(0, state.currentPlayer) // seat 0 won with the only club
    }

    @Test
    fun queenOfSpadesDoesNotBreakHearts() {
        // Seat 0: 2C plus clubs; seat 1: QS plus diamonds; second trick led in clubs again.
        val seat0 = cards("2C", "3C", "4C", "5C", "6C", "7C", "8C", "9C", "10C", "JC", "QC", "KC", "AC")
        val seat1 = cards("QS", "2D", "3D", "4D", "5D", "6D", "7D", "8D", "9D", "10D", "JD", "QD", "KD")
        val seat2 = cards("AD", "2S", "3S", "4S", "5S", "6S", "7S", "8S", "9S", "10S", "JS", "KS", "AS")
        val seat3 = Card.fullDeck().filter { it.suit == Suit.HEARTS }
        var state = HeartsEngine.deal(3, List(4) { 0 }, seat0 + seat1 + seat2 + seat3)

        state = HeartsEngine.playCard(state, 0, Card.of("2C"))
        state = HeartsEngine.playCard(state, 1, Card.of("2D"))
        state = HeartsEngine.playCard(state, 2, Card.of("2S"))
        state = HeartsEngine.playCard(state, 3, Card.of("2H"))
        // Pretend that heart was never played, to isolate the queen's effect.
        state = state.copy(heartsBroken = false)

        // Trick 2: seat 0 leads a club; seat 1 is void and dumps the queen.
        state = HeartsEngine.playCard(state, 0, Card.of("3C"))
        state = HeartsEngine.playCard(state, 1, Card.QUEEN_OF_SPADES)
        assertFalse(state.heartsBroken)
        state = HeartsEngine.playCard(state, 2, Card.of("3S"))
        state = HeartsEngine.playCard(state, 3, Card.of("3H"))
        assertTrue(state.heartsBroken)
        assertEquals(listOf(15, 0, 0, 0), state.handPoints) // seat 0 took 2H, 3H and the queen
    }

    // ---- Tricks ----

    @Test
    fun highestCardOfLeadSuitWinsTrick() {
        val trick = trickOf(2, "5D", "AS", "9D", "KH")
        assertEquals(0, trick.winner()) // seat 0 played 9D
        assertEquals(1 + 0, trick.points)
    }

    // ---- Scoring ----

    @Test
    fun cardPointValues() {
        assertEquals(1, Card.of("2H").points)
        assertEquals(1, Card.of("AH").points)
        assertEquals(13, Card.QUEEN_OF_SPADES.points)
        assertEquals(0, Card.of("KS").points)
        assertEquals(0, Card.of("QC").points)
        assertEquals(26, Card.fullDeck().sumOf { it.points })
    }

    @Test
    fun normalHandScoring() {
        val hearts = Card.fullDeck().filter { it.suit == Suit.HEARTS }
        val taken = listOf(
            hearts.take(5) + Card.of("3C"),
            hearts.drop(5) + Card.of("4C"),
            listOf(Card.QUEEN_OF_SPADES),
            listOf(Card.of("AD")),
        )
        val result = Rules.scoreHand(taken)
        assertEquals(listOf(5, 8, 13, 0), result.rawPoints)
        assertEquals(listOf(5, 8, 13, 0), result.scoredPoints)
        assertNull(result.moonShooter)
    }

    @Test
    fun shootingTheMoon() {
        val pointCards = Card.fullDeck().filter { it.isPointCard }
        val taken = listOf(listOf(Card.of("2C")), pointCards, emptyList(), listOf(Card.of("AD")))
        val result = Rules.scoreHand(taken)
        assertEquals(1, result.moonShooter)
        assertEquals(listOf(0, 26, 0, 0), result.rawPoints)
        assertEquals(listOf(26, 0, 26, 26), result.scoredPoints)
    }

    @Test
    fun allHeartsWithoutQueenIsNotAMoon() {
        val hearts = Card.fullDeck().filter { it.suit == Suit.HEARTS }
        val result = Rules.scoreHand(listOf(hearts, listOf(Card.QUEEN_OF_SPADES), emptyList(), emptyList()))
        assertNull(result.moonShooter)
        assertEquals(listOf(13, 13, 0, 0), result.scoredPoints)
    }

    @Test
    fun gameEndsAtHundredAndLowestWins() {
        assertFalse(Rules.isGameOver(listOf(99, 50, 20, 0)))
        assertTrue(Rules.isGameOver(listOf(100, 50, 20, 30)))
        assertEquals(listOf(2), Rules.winners(listOf(100, 50, 20, 30)))
        assertEquals(listOf(1, 2), Rules.winners(listOf(104, 20, 20, 30)))
    }

    private val moonHand = listOf(emptyList(), Card.listOf("QS", "AH", "KH", "QH", "JH", "10H", "9H", "8H", "7H", "6H", "5H", "4H", "3H", "2H"), emptyList(), emptyList())

    @Test
    fun moonShooterAtFortyMayLoseTheirOwnPoints() {
        // A low roll (inside the 70% chance) lowers the shooter's own score.
        val result = Rules.scoreHand(moonHand, listOf(10, 40, 12, 3), roll = 0.1)
        assertEquals(1, result.moonShooter)
        assertEquals(listOf(0, -26, 0, 0), result.scoredPoints)
    }

    @Test
    fun moonShooterAtFortyMayInsteadGiveTheOthersPoints() {
        // A high roll (outside the 70% chance) gives everyone else 26.
        val result = Rules.scoreHand(moonHand, listOf(10, 55, 12, 3), roll = 0.95)
        assertEquals(listOf(26, 0, 26, 26), result.scoredPoints)
    }

    @Test
    fun moonShooterBelowFortyAlwaysGivesTheOthersPoints() {
        val result = Rules.scoreHand(moonHand, listOf(10, 39, 12, 3), roll = 0.0)
        assertEquals(listOf(26, 0, 26, 26), result.scoredPoints)
    }
}
