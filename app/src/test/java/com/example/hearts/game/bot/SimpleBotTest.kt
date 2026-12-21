package com.example.hearts.game.bot

import com.example.hearts.game.Card
import com.example.hearts.game.HeartsEngine
import com.example.hearts.game.PassDirection
import com.example.hearts.game.Phase
import com.example.hearts.game.Play
import com.example.hearts.game.PlayerView
import com.example.hearts.game.Rules
import com.example.hearts.game.Trick
import com.example.hearts.game.viewFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SimpleBotTest {

    private val bot = SimpleBot("Bot")

    private fun cards(vararg codes: String) = Card.listOf(*codes)

    /** A view for seat 0 playing into a trick led by [leader] with [trickCodes]. */
    private fun view(
        hand: List<Card>,
        leader: Int = 1,
        trickCodes: List<String> = emptyList(),
        heartsBroken: Boolean = true,
        played: Set<Card> = emptySet(),
    ): PlayerView {
        val trick = Trick(leader, trickCodes.mapIndexed { i, c -> Play((leader + i) % 4, Card.of(c)) })
        return PlayerView(
            seat = 0,
            playerCount = 4,
            hand = hand,
            legalPlays = Rules.legalPlays(hand, trick, heartsBroken, isFirstTrick = false),
            currentTrick = trick,
            heartsBroken = heartsBroken,
            isFirstTrick = false,
            passDirection = PassDirection.LEFT,
            scores = List(4) { 0 },
            handPoints = List(4) { 0 },
            playedCards = played,
        )
    }

    // ---- Passing ----

    @Test
    fun passesQueenAndHighSpadesWhenSpadesAreShort() {
        val hand = cards("QS", "KS", "AS", "2C", "3C", "4C", "5C", "2D", "3D", "4D", "2H", "3H", "4H")
        val pass = bot.pickPass(view(hand))
        assertEquals(cards("QS", "AS", "KS").toSet(), pass.toSet())
    }

    @Test
    fun keepsQueenWhenSpadesAreLong() {
        val hand = cards("QS", "2S", "3S", "4S", "5S", "AH", "KH", "QH", "2C", "3C", "4C", "2D", "3D")
        val pass = bot.pickPass(view(hand))
        assertTrue(Card.QUEEN_OF_SPADES !in pass)
        assertEquals(cards("AH", "KH", "QH").toSet(), pass.toSet())
    }

    @Test
    fun passesThreeDistinctCardsFromHand() {
        repeat(50) { seed ->
            val hand = Card.fullDeck().shuffled(Random(seed)).take(13)
            val pass = bot.pickPass(view(hand))
            assertEquals(3, pass.toSet().size)
            assertTrue(hand.containsAll(pass))
        }
    }

    // ---- Following suit ----

    @Test
    fun ducksWithHighestLosingCard() {
        val hand = cards("3D", "8D", "KD", "AD", "2C")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("10D", "2D", "5D")))
        assertEquals(Card.of("8D"), play)
    }

    @Test
    fun dumpsQueenUnderKingOfSpades() {
        val hand = cards("QS", "3S", "2C")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("5S", "KS")))
        assertEquals(Card.QUEEN_OF_SPADES, play)
    }

    @Test
    fun neverWinsWithQueenWhenAvoidable() {
        val hand = cards("QS", "AS", "2C")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("5S", "8S", "JS")))
        assertEquals(Card.of("AS"), play)
    }

    @Test
    fun lastToPlayOnForcedWinShedsHighestCard() {
        val hand = cards("JC", "KC", "AC")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("5C", "8C", "10C")))
        assertEquals(Card.of("AC"), play)
    }

    @Test
    fun notLastOnForcedWinPlaysLow() {
        val hand = cards("JC", "KC", "AC")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("5C")))
        assertEquals(Card.of("JC"), play)
    }

    // ---- Void in suit led ----

    @Test
    fun dumpsQueenOfSpadesWhenVoid() {
        val hand = cards("QS", "AH", "KD")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("5C")))
        assertEquals(Card.QUEEN_OF_SPADES, play)
    }

    @Test
    fun dumpsHighSpadeWhenQueenIsStillOut() {
        val hand = cards("AS", "AH", "KD")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("5C")))
        assertEquals(Card.of("AS"), play)
    }

    @Test
    fun dumpsHighestHeartOnceQueenIsGone() {
        val hand = cards("AS", "QH", "KD")
        val play = bot.pickPlay(view(hand, trickCodes = listOf("5C"), played = setOf(Card.QUEEN_OF_SPADES)))
        assertEquals(Card.of("QH"), play)
    }

    // ---- Leading ----

    @Test
    fun leadsLowAndNotHeartsBeforeBroken() {
        val hand = cards("2H", "9C", "7D", "QS")
        val play = bot.pickPlay(view(hand, leader = 0, heartsBroken = false))
        assertEquals(Card.of("7D"), play)
    }

    @Test
    fun avoidsLeadingHighSpadesWhileQueenIsOut() {
        val hand = cards("AS", "KS", "JD")
        val play = bot.pickPlay(view(hand, leader = 0))
        assertEquals(Card.of("JD"), play)
    }

    // ---- Whole games ----

    @Test
    fun botsAlwaysMakeLegalMovesAndFinishGames() {
        repeat(20) { seed ->
            val state = playGame(Random(seed)) { _ -> bot }
            assertEquals(Phase.GAME_OVER, state.phase)
        }
    }

    @Test
    fun botsBeatRandomPlayers() {
        // Seat 0 plays randomly, seats 1..3 are bots. Over many games the random seat
        // should collect clearly more points per hand than the bots' average.
        var randomPoints = 0.0
        var botPoints = 0.0
        repeat(40) { seed ->
            val random = Random(seed)
            playGame(random, onHandOver = { result ->
                randomPoints += result[0]
                botPoints += (result[1] + result[2] + result[3]) / 3.0
            }) { seat -> if (seat == 0) null else bot }
        }
        assertTrue("random=$randomPoints bots=$botPoints", randomPoints > botPoints * 1.3)
    }

    /** Plays a full game; a null bot from [botFor] means "random legal moves". */
    private fun playGame(
        random: Random,
        onHandOver: (List<Int>) -> Unit = {},
        botFor: (Int) -> SimpleBot?,
    ) = run {
        var state = HeartsEngine.newGame(random)
        var guard = 0
        while (state.phase != Phase.GAME_OVER) {
            check(guard++ < 10_000) { "Game did not finish" }
            when (state.phase) {
                Phase.PASSING -> for (seat in 0 until 4) {
                    if (state.needsPass(seat)) {
                        val view = state.viewFor(seat)
                        val pass = botFor(seat)?.pickPass(view) ?: view.hand.shuffled(random).take(3)
                        state = HeartsEngine.submitPass(state, seat, pass)
                    }
                }
                Phase.PLAYING -> {
                    val seat = state.currentPlayer
                    val view = state.viewFor(seat)
                    val card = botFor(seat)?.pickPlay(view) ?: view.legalPlays.random(random)
                    assertTrue(card in view.legalPlays)
                    state = HeartsEngine.playCard(state, seat, card)
                    if (state.phase != Phase.PLAYING) onHandOver(state.lastHandResult!!.scoredPoints)
                }
                Phase.HAND_OVER -> state = HeartsEngine.startNextHand(state, random)
                Phase.GAME_OVER -> Unit
            }
        }
        state
    }
}
