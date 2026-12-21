package com.example.hearts.game

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class OnlineSupportTest {

    /** A game part-way through a hand, with passes done and some tricks played. */
    private fun midHandState(seed: Int): GameState {
        val random = Random(seed)
        var state = HeartsEngine.newGame(random)
        for (seat in 0 until 4) state = HeartsEngine.submitPass(state, seat, state.hands[seat].take(3))
        repeat(9) {
            val seat = state.currentPlayer
            state = HeartsEngine.playCard(state, seat, state.legalPlays(seat).random(random))
        }
        return state
    }

    @Test
    fun cardCodesRoundTrip() {
        for (card in Card.fullDeck()) assertEquals(card, Card.of(card.code))
    }

    @Test
    fun codecRoundTripsAWholeGameState() {
        repeat(10) { seed ->
            val state = midHandState(seed)
            assertEquals(state, GameCodec.decode(GameCodec.encode(state)))
        }
    }

    @Test
    fun rotationPutsTheChosenSeatAtTheBottom() {
        val state = midHandState(3)
        for (seat in 0 until 4) {
            val rotated = state.rotatedFor(seat)
            assertEquals(state.hands[seat], rotated.hands[0])
            assertEquals(state.hands[(seat + 1) % 4], rotated.hands[1]) // still on their left
            assertEquals(state.scores[seat], rotated.scores[0])
            assertEquals((state.currentPlayer - seat + 4) % 4, rotated.currentPlayer)
            assertEquals(state.legalPlays(seat), rotated.legalPlays(0))
            assertEquals(state.taken[seat], rotated.taken[0])
        }
    }

    @Test
    fun rotatingAllTheWayRoundGivesTheSameState() {
        val state = midHandState(4)
        assertEquals(state, state.rotatedFor(1).rotatedFor(1).rotatedFor(1).rotatedFor(1))
    }
}
