package com.example.hearts.game.bot

import com.example.hearts.game.Card
import com.example.hearts.game.Player
import com.example.hearts.game.PlayerView
import com.example.hearts.game.Rank
import com.example.hearts.game.Rules
import com.example.hearts.game.Suit
import com.example.hearts.game.Trick

/**
 * A simple, deterministic Hearts bot:
 * - Passing: gets rid of the Queen, King and Ace of spades (unless spades are long enough
 *   to protect them), high hearts, and high cards in short suits.
 * - Following suit: plays the highest card that still loses the trick; if it must win,
 *   it wins cheaply and never with the Queen of Spades if it can avoid it.
 * - Void in the suit led: dumps the Queen of Spades, then dangerous high spades, then the
 *   highest remaining card (hearts first on a tie).
 * - Leading: leads low and avoids leading the Queen or high spades while the Queen is out.
 */
class SimpleBot(override val name: String) : Player {

    override suspend fun choosePass(view: PlayerView): List<Card> = pickPass(view)

    override suspend fun choosePlay(view: PlayerView): Card = pickPlay(view)

    fun pickPass(view: PlayerView): List<Card> {
        val hand = view.hand
        val suitCounts = hand.groupingBy { it.suit }.eachCount()
        val spadeCount = suitCounts[Suit.SPADES] ?: 0
        val longSpades = spadeCount >= LONG_SPADES

        fun danger(card: Card): Int = when {
            card == Card.QUEEN_OF_SPADES -> if (longSpades) 0 else 100
            card.suit == Suit.SPADES && card.rank > Rank.QUEEN ->
                if (longSpades) card.rank.value else 50 + card.rank.value
            card.suit == Suit.HEARTS -> card.rank.value * 2
            else -> card.rank.value + if ((suitCounts[card.suit] ?: 0) <= 2) SHORT_SUIT_BONUS else 0
        }

        return hand.sortedByDescending(::danger).take(Rules.PASS_COUNT)
    }

    fun pickPlay(view: PlayerView): Card {
        val legal = view.legalPlays
        require(legal.isNotEmpty()) { "No legal plays for seat ${view.seat}" }
        if (legal.size == 1) return legal.single()

        val trick = view.currentTrick
        val leadSuit = trick.leadSuit
        return when {
            leadSuit == null -> chooseLead(view, legal)
            legal.any { it.suit == leadSuit } -> chooseFollow(view, legal, trick)
            else -> chooseDiscard(view, legal)
        }
    }

    /** True for the Ace or King of spades while the Queen is still out in someone else's hand. */
    private fun isExposedHighSpade(view: PlayerView, card: Card): Boolean =
        card.suit == Suit.SPADES && card.rank > Rank.QUEEN &&
            view.queenOfSpadesUnplayed && Card.QUEEN_OF_SPADES !in view.hand

    private fun chooseLead(view: PlayerView, legal: List<Card>): Card {
        val safe = legal.filterNot { it == Card.QUEEN_OF_SPADES || isExposedHighSpade(view, it) }
        return safe.ifEmpty { legal }
            .minWith(compareBy<Card>({ it.rank.value }, { it.suit == Suit.HEARTS }))
    }

    private fun chooseFollow(view: PlayerView, legal: List<Card>, trick: Trick): Card {
        val winning = trick.winningPlay()!!.card
        val losing = legal.filter { it.rank < winning.rank }
        // Duck with the highest card that still loses (this dumps the Queen under a K or A).
        if (losing.isNotEmpty()) return losing.maxBy { it.rank.value }

        // Every card wins: never win with the Queen of Spades if there is another choice.
        val options = legal.filterNot { it == Card.QUEEN_OF_SPADES }.ifEmpty { legal }
        val isLastToPlay = trick.plays.size == view.playerCount - 1
        return if (isLastToPlay) {
            // The trick is ours anyway: shed the highest card.
            options.maxBy { it.rank.value }
        } else {
            // Later players may still overtake us: play low.
            options.minBy { it.rank.value }
        }
    }

    private fun chooseDiscard(view: PlayerView, legal: List<Card>): Card {
        if (Card.QUEEN_OF_SPADES in legal) return Card.QUEEN_OF_SPADES
        legal.filter { isExposedHighSpade(view, it) }.maxByOrNull { it.rank.value }?.let { return it }
        return legal.maxWith(
            compareBy<Card>({ it.rank.value + if (it.suit == Suit.HEARTS) HEART_DUMP_BONUS else 0 }, { it.suit == Suit.HEARTS })
        )
    }

    private companion object {
        const val LONG_SPADES = 5
        const val SHORT_SUIT_BONUS = 6
        const val HEART_DUMP_BONUS = 2
    }
}
