package com.example.hearts.game

import com.example.hearts.game.bot.SimpleBot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Three, five and six players, and games with passing turned off. */
class TableSizeTest {

    @Test
    fun deckSizesAndHandsDivideEvenly() {
        assertEquals(listOf(17, 13, 10, 8), (3..6).map(Rules::cardsPerHand))
        for (n in 3..6) {
            val deck = Rules.deckFor(n)
            assertEquals(0, deck.size % n)
            assertEquals("hearts and the Q♠ always stay in", 26, deck.sumOf { it.points })
        }
    }

    @Test
    fun lowestClubLeads() {
        assertEquals(Card.of("2C"), Rules.openingCard(3))
        assertEquals(Card.of("2C"), Rules.openingCard(4))
        assertEquals(Card.of("3C"), Rules.openingCard(5))
        assertEquals(Card.of("4C"), Rules.openingCard(6))
    }

    @Test
    fun dealGivesEachPlayerTheRightCardsAndOpenerLeads() {
        for (n in 3..6) {
            val state = HeartsEngine.newGame(Random(n), playerCount = n, passingEnabled = false)
            assertEquals(n, state.playerCount)
            assertTrue(state.hands.all { it.size == Rules.cardsPerHand(n) })
            assertEquals(Rules.deckFor(n).toSet(), state.hands.flatten().toSet())
            assertEquals(Phase.PLAYING, state.phase)
            assertEquals(listOf(Rules.openingCard(n)), state.legalPlays(state.currentPlayer))
        }
    }

    @Test
    fun passDirectionsWithoutAcrossForOddTables() {
        assertEquals(
            listOf(PassDirection.LEFT, PassDirection.RIGHT, PassDirection.HOLD, PassDirection.LEFT),
            (0..3).map { PassDirection.forHand(it, 3) },
        )
        assertEquals(PassDirection.ACROSS, PassDirection.forHand(2, 4))
        assertEquals(2, PassDirection.RIGHT.target(0, 3))
        assertEquals(0, PassDirection.LEFT.target(4, 5))
    }

    @Test
    fun passingTurnedOffSkipsEveryPassPhase() {
        var state = HeartsEngine.newGame(Random(9), playerCount = 4, passingEnabled = false)
        repeat(30) {
            assertEquals(PassDirection.HOLD, state.passDirection)
            assertTrue(state.phase != Phase.PASSING)
            state = playOutHand(state, Random(it))
            if (state.phase == Phase.GAME_OVER) return
            state = HeartsEngine.startNextHand(state, Random(it))
        }
    }

    @Test
    fun passingWorksAtEveryTableSize() {
        for (n in 3..6) {
            var state = HeartsEngine.newGame(Random(n), playerCount = n)
            assertEquals(Phase.PASSING, state.phase)
            val passed = state.hands.map { it.take(3) }
            for (seat in 0 until n) state = HeartsEngine.submitPass(state, seat, passed[seat])
            for (seat in 0 until n) {
                assertTrue(state.hands[(seat + 1) % n].containsAll(passed[seat])) // hand 0 passes left
                assertEquals(Rules.cardsPerHand(n), state.hands[seat].size)
            }
        }
    }

    @Test
    fun botsFinishWholeGamesAtEveryTableSize() {
        val bot = SimpleBot("Bot")
        for (n in 3..6) {
            repeat(5) { seed ->
                val random = Random(seed * 10 + n)
                var state = HeartsEngine.newGame(random, playerCount = n, passingEnabled = seed % 2 == 0)
                var guard = 0
                while (state.phase != Phase.GAME_OVER) {
                    check(guard++ < 20_000) { "game did not finish" }
                    state = when (state.phase) {
                        Phase.PASSING -> (0 until n).fold(state) { s, seat ->
                            if (s.needsPass(seat)) HeartsEngine.submitPass(s, seat, bot.pickPass(s.viewFor(seat))) else s
                        }
                        Phase.PLAYING -> {
                            val seat = state.currentPlayer
                            val card = bot.pickPlay(state.viewFor(seat))
                            HeartsEngine.playCard(state, seat, card)
                        }
                        Phase.HAND_OVER -> {
                            val result = state.lastHandResult!!
                            assertEquals(26, result.rawPoints.sum())
                            HeartsEngine.startNextHand(state, random)
                        }
                        Phase.GAME_OVER -> state
                    }
                }
                assertEquals(n, state.scores.size)
                assertTrue(state.scores.any { it >= 100 })
            }
        }
    }

    @Test
    fun rotationAndCodecWorkForSixPlayers() {
        val state = playSomeTricks(HeartsEngine.newGame(Random(3), playerCount = 6, passingEnabled = false), 15)
        assertEquals(state, GameCodec.decode(GameCodec.encode(state)))
        for (seat in 0 until 6) {
            val rotated = state.rotatedFor(seat)
            assertEquals(state.hands[seat], rotated.hands[0])
            assertEquals(state.legalPlays(seat), rotated.legalPlays(0))
        }
    }

    private fun playSomeTricks(start: GameState, plays: Int): GameState {
        var state = start
        val random = Random(1)
        repeat(plays) {
            val seat = state.currentPlayer
            state = HeartsEngine.playCard(state, seat, state.legalPlays(seat).random(random))
        }
        return state
    }

    private fun playOutHand(start: GameState, random: Random): GameState {
        var state = start
        while (state.phase == Phase.PLAYING) {
            val seat = state.currentPlayer
            state = HeartsEngine.playCard(state, seat, state.legalPlays(seat).random(random))
        }
        return state
    }
}
