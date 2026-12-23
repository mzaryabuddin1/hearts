package com.example.hearts.game

import com.example.hearts.game.bot.SimpleBot
import com.example.hearts.ui.game.GameRunner
import com.example.hearts.ui.game.MoonSequence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class MoonDealTest {
    @Test fun runnerUsesFirstValidHumanRequestOnly() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val end = HeartsEngine.newGame(passingEnabled = false).copy(phase = Phase.HAND_OVER)
            var shown = end
            val runner = GameRunner(scope, mapOf(3 to SimpleBot("Bot"))) { shown = it.game }
            runner.start(end)
            val id = requireNotNull(end.dealId)
            runner.requestMoon(0, "old")
            runner.requestMoon(3, id)
            runner.requestMoon(2, id)
            runner.requestMoon(1, id)
            runner.nextHand()
            assertEquals(1, shown.handNumber)
            assertTrue(shown.hands[2].containsAll(Card.listOf("AC", "AH", "KH", "QH")))
            assertNotEquals(id, shown.dealId)
        } finally {
            scope.cancel()
        }
    }

    @Test fun triggerRequiresExactSequenceAndResetsAfterPause() {
        val sequence = MoonSequence()
        var time = 0L
        fun taps(pattern: String) = pattern.count { sequence.tap(it == 'L', time.also { time += 250 }) }
        assertEquals(0, taps("LRRLLRLRRL"))
        assertEquals(0, taps("LRRLLL"))
        time += 1000
        assertEquals(0, taps("RRRR"))
        assertEquals(0, taps("LRRLLLRRR"))
        assertEquals(1, taps("R"))
        assertEquals(0, taps("LRLRLRLRLR"))
    }

    @Test fun nextDealPreservesRulesAndHasBothSweepAndPlayHands() {
        val rng = Random(47)
        val bot = SimpleBot("Bot")
        for (n in 3..6) for (seat in 0 until n) {
            var ready = 0
            val samples = mutableSetOf<List<Card>>()
            repeat(60) { i ->
                val end = HeartsEngine.newGame(rng, n, i % 5 != 0, false)
                    .copy(phase = Phase.HAND_OVER, handNumber = i, scores = List(n) { it * 2 })
                var g = HeartsEngine.startNextHand(end, rng, seat)
                assertEquals(end.scores, g.scores)
                assertFalse(g.heartsMustBreak)
                assertNotEquals(end.dealId, g.dealId)
                assertEquals(if (end.passingEnabled) PassDirection.forHand(i+1,n) else PassDirection.HOLD, g.passDirection)
                assertEquals(Rules.deckFor(n), g.hands.flatten().sorted())
                if (g.phase == Phase.PASSING) {
                    for (j in 0 until n) {
                        val cards = if (j == seat) g.hands[j].sortedBy { it.rank.value }.take(3)
                            else bot.pickPass(g.viewFor(j))
                        g = HeartsEngine.submitPass(g, j, cards)
                    }
                }
                assertEquals(Rules.deckFor(n), g.hands.flatten().sorted())
                samples += g.hands[seat]
                while (g.currentPlayer != seat) g = HeartsEngine.playCard(g, g.currentPlayer, bot.pickPlay(g.viewFor(g.currentPlayer)))
                if (g.canClaim(seat)) {
                    ready++
                    assertEquals(seat, HeartsEngine.claim(g, seat).lastHandResult?.moonShooter)
                }
            }
            assertTrue("n=$n seat=$seat ready=$ready", ready in 31..59)
            assertTrue(samples.size > 10)
        }
    }
}
