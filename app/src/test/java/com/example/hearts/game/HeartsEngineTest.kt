package com.example.hearts.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HeartsEngineTest {

    @Test
    fun passDirectionsCycle() {
        assertEquals(PassDirection.LEFT, PassDirection.forHand(0))
        assertEquals(PassDirection.RIGHT, PassDirection.forHand(1))
        assertEquals(PassDirection.ACROSS, PassDirection.forHand(2))
        assertEquals(PassDirection.HOLD, PassDirection.forHand(3))
        assertEquals(PassDirection.LEFT, PassDirection.forHand(4))

        assertEquals(1, PassDirection.LEFT.target(0))
        assertEquals(3, PassDirection.RIGHT.target(0))
        assertEquals(2, PassDirection.ACROSS.target(0))
        assertEquals(0, PassDirection.LEFT.target(3))
    }

    @Test
    fun newGameDealsThirteenEachAndWaitsForPasses() {
        val state = HeartsEngine.newGame(Random(1))
        assertEquals(Phase.PASSING, state.phase)
        assertTrue(state.hands.all { it.size == 13 })
        assertEquals(52, state.hands.flatten().toSet().size)
    }

    @Test
    fun passingMovesCardsAndTwoOfClubsLeads() {
        var state = HeartsEngine.newGame(Random(2)) // hand 0: pass left
        val passed = state.hands.map { it.take(3) }
        for (seat in 0 until 4) state = HeartsEngine.submitPass(state, seat, passed[seat])

        assertEquals(Phase.PLAYING, state.phase)
        for (seat in 0 until 4) {
            val to = (seat + 1) % 4
            assertTrue(state.hands[to].containsAll(passed[seat]))
            assertEquals(passed[seat].toSet(), state.received[to].toSet())
            assertTrue(state.hands[seat].none { it in passed[seat] })
            assertEquals(13, state.hands[seat].size)
        }
        assertTrue(Card.TWO_OF_CLUBS in state.hands[state.currentPlayer])
        assertEquals(listOf(Card.TWO_OF_CLUBS), state.legalPlays(state.currentPlayer))
    }

    @Test
    fun holdHandSkipsPassing() {
        val state = HeartsEngine.deal(3, List(4) { 0 }, Card.fullDeck().shuffled(Random(3)))
        assertEquals(Phase.PLAYING, state.phase)
    }

    @Test(expected = IllegalArgumentException::class)
    fun illegalPlayIsRejected() {
        val state = HeartsEngine.deal(3, List(4) { 0 }, Card.fullDeck().shuffled(Random(4)))
        val leader = state.currentPlayer
        val notTwoOfClubs = state.hands[leader].first { it != Card.TWO_OF_CLUBS }
        HeartsEngine.playCard(state, leader, notTwoOfClubs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun playingOutOfTurnIsRejected() {
        val state = HeartsEngine.deal(3, List(4) { 0 }, Card.fullDeck().shuffled(Random(5)))
        val other = (state.currentPlayer + 1) % 4
        HeartsEngine.playCard(state, other, state.hands[other].first())
    }

    @Test
    fun randomGamesPlayToCompletion() {
        repeat(25) { seed ->
            val random = Random(seed)
            var state = HeartsEngine.newGame(random)
            var hands = 0
            while (state.phase != Phase.GAME_OVER) {
                when (state.phase) {
                    Phase.PASSING -> for (seat in 0 until 4) {
                        if (state.needsPass(seat)) {
                            state = HeartsEngine.submitPass(state, seat, state.hands[seat].shuffled(random).take(3))
                        }
                    }
                    Phase.PLAYING -> {
                        val seat = state.currentPlayer
                        val legal = state.legalPlays(seat)
                        assertTrue(legal.isNotEmpty())
                        state = HeartsEngine.playCard(state, seat, legal.random(random))
                    }
                    Phase.HAND_OVER -> {
                        checkHand(state)
                        hands++
                        state = HeartsEngine.startNextHand(state, random)
                    }
                    Phase.GAME_OVER -> Unit
                }
                assertTrue("game ran too long", hands < 200)
            }
            checkHand(state)
            assertTrue(state.scores.any { it >= 100 })
            assertTrue(state.winners.all { state.scores[it] == state.scores.min() })
        }
    }

    private fun checkHand(state: GameState) {
        val result = state.lastHandResult!!
        assertEquals(26, result.rawPoints.sum())
        val moon = result.moonShooter
        assertEquals(
            when {
                moon == null -> 26
                result.scoredPoints[moon] < 0 -> -26 // shooter's own score was lowered
                else -> 78
            },
            result.scoredPoints.sum(),
        )
        // A round may end early once every heart and the queen are gone: leftovers are worthless.
        assertTrue(state.hands.flatten().all { it.points == 0 })
        assertEquals(52, state.taken.flatten().size + state.hands.flatten().size)
    }
}
