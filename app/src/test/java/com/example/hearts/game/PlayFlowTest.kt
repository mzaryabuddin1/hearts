package com.example.hearts.game

import com.example.hearts.ui.game.GameUiState
import com.example.hearts.ui.game.HUMAN_SEAT
import com.example.hearts.ui.game.tapCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The hearts-breaking switch, queueing a card early, and playing before the game confirms. */
class PlayFlowTest {

    /** Mid-hand, four players, nobody has played a heart yet. Seat 1 is to lead. */
    private fun midHand(heartsMustBreak: Boolean = true, leader: Int = 1) = GameState(
        hands = listOf(
            Card.listOf("2H", "5H", "3S", "9D"),
            Card.listOf("4C", "6H", "7S", "8D"),
            Card.listOf("5C", "7H", "9S", "10D"),
            Card.listOf("6C", "8H", "JS", "QD"),
        ),
        scores = List(4) { 0 },
        handNumber = 0,
        passDirection = PassDirection.HOLD,
        phase = Phase.PLAYING,
        currentTrick = Trick(leader),
        tricksPlayed = 9,
        heartsMustBreak = heartsMustBreak,
    )

    @Test
    fun heartsCannotBeLedBeforeBrokenByDefault() {
        val g = midHand(leader = 0)
        assertEquals(Card.listOf("3S", "9D").toSet(), g.legalPlays(0).toSet())
    }

    @Test
    fun withTheRuleOffHeartsCanBeLedAnyTime() {
        val g = midHand(heartsMustBreak = false, leader = 0)
        assertEquals(g.hands[0].toSet(), g.legalPlays(0).toSet())
        // Bots see the same freedom.
        assertTrue(g.viewFor(0).heartsBroken)
    }

    @Test
    fun ruleSurvivesIntoTheNextHand() {
        var g = HeartsEngine.newGame(Random(5), passingEnabled = false, heartsMustBreak = false)
        assertFalse(g.heartsMustBreak)
        g = g.copy(phase = Phase.HAND_OVER)
        assertFalse(HeartsEngine.startNextHand(g, Random(6)).heartsMustBreak)
    }

    @Test
    fun upcomingPlaysFollowTheSuitLed() {
        val g = HeartsEngine.playCard(midHand(), 1, Card.of("8D")) // seat 1 leads a diamond
        assertEquals(listOf(Card.of("9D")), g.upcomingPlays(HUMAN_SEAT))
        assertTrue(g.legalPlays(HUMAN_SEAT).isEmpty()) // not our turn yet
    }

    @Test
    fun nothingToQueueBeforeTheLead() {
        assertTrue(midHand().upcomingPlays(HUMAN_SEAT).isEmpty())
    }

    @Test
    fun unplayableCardsAreGreyedOnceTheSuitIsSet() {
        val ui = GameUiState(HeartsEngine.playCard(midHand(), 1, Card.of("8D")), names)
        assertTrue(ui.isCardEnabled(Card.of("9D")))
        assertFalse(ui.isCardEnabled(Card.of("3S")))
        // Before anyone leads, the hand stays readable.
        assertTrue(GameUiState(midHand(), names).isCardEnabled(Card.of("3S")))
    }

    @Test
    fun queuedCardIsPlayedWhenTurnComes() {
        var g = HeartsEngine.playCard(midHand(), 1, Card.of("8D"))
        var ui = GameUiState(g, names)
        ui = ui.tapCard(Card.of("9D")).first
        assertEquals(Card.of("9D"), ui.queuedCard)
        assertNull(ui.queuedReadyToPlay)

        g = HeartsEngine.playCard(g, 2, Card.of("10D"))
        ui = ui.copy(game = g, tableTrick = g.currentTrick).settled()
        assertNull(ui.queuedReadyToPlay)
        g = HeartsEngine.playCard(g, 3, Card.of("QD"))
        ui = ui.copy(game = g, tableTrick = g.currentTrick).settled()
        assertEquals(Card.of("9D"), ui.queuedReadyToPlay)
    }

    @Test
    fun tappingTheQueuedCardAgainUnqueuesIt() {
        val ui = GameUiState(HeartsEngine.playCard(midHand(), 1, Card.of("8D")), names)
        val twice = ui.tapCard(Card.of("9D")).first.tapCard(Card.of("9D")).first
        assertNull(twice.queuedCard)
        // An unplayable card can't be queued.
        assertNull(ui.tapCard(Card.of("3S")).first.queuedCard)
    }

    @Test
    fun playedCardShowsOnTheTableBeforeConfirmation() {
        val g = midHand(leader = 0)
        val (ui, toPlay) = GameUiState(g, names).tapCard(Card.of("3S"))
        assertEquals(Card.of("3S"), toPlay)
        assertFalse(Card.of("3S") in ui.shownHand)
        assertEquals(Card.of("3S"), ui.shownTrick.plays.single().card)
        assertEquals(1, ui.turnSeat) // the clock moves on to the next player at once
        assertFalse(ui.isHumanTurn) // no double plays

        // The game confirms: the card is gone from the real hand and the pending play clears.
        val confirmed = ui.copy(game = HeartsEngine.playCard(g, 0, Card.of("3S")))
            .let { it.copy(tableTrick = it.game.currentTrick) }.settled()
        assertNull(confirmed.pendingPlay)
        assertEquals(1, confirmed.shownTrick.plays.size)
    }

    @Test
    fun pendingPlayClearsIfTheClockPlayedSomethingElse() {
        val g = midHand(leader = 0)
        val ui = GameUiState(g, names).tapCard(Card.of("3S")).first
        val auto = HeartsEngine.playCard(g, 0, Card.of("9D"))
        val after = ui.copy(game = auto, tableTrick = auto.currentTrick).settled()
        assertNull(after.pendingPlay)
        assertTrue(Card.of("3S") in after.shownHand)
    }

    private val names = listOf("You", "A", "B", "C")
}
