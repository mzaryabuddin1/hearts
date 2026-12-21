package com.example.hearts.game

import kotlin.random.Random
import kotlinx.serialization.Serializable

/** Result of scoring one hand. */
@Serializable
data class HandResult(
    /** Points each player actually took in tricks. */
    val rawPoints: List<Int>,
    /** Points added to each player's total, after the shoot-the-moon adjustment. */
    val scoredPoints: List<Int>,
    /** Seat that shot the moon, or null. */
    val moonShooter: Int?,
)

/** Stateless Hearts rules. No Android dependencies. */
object Rules {
    /** Cards each player holds at a standard four-player table. */
    const val CARDS_PER_HAND = 13
    const val PASS_COUNT = 3
    const val GAME_OVER_SCORE = 100
    const val MOON_POINTS = 26

    /** A moon shooter with at least this many points may have 26 taken off their own score... */
    const val MOON_REDUCE_MIN_SCORE = 40

    /** ...and that is what happens this often; otherwise everyone else gets the 26. */
    const val MOON_REDUCE_CHANCE = 0.7

    /**
     * Low cards taken out so the deck divides evenly. Hearts and the Q♠ always stay in,
     * so a hand is always worth 26 points.
     */
    fun removedCards(playerCount: Int): List<Card> = when (playerCount) {
        3 -> Card.listOf("2D")
        4 -> emptyList()
        5 -> Card.listOf("2C", "2D")
        6 -> Card.listOf("2C", "2D", "3C", "3D")
        else -> throw IllegalArgumentException("Hearts needs $MIN_PLAYERS to $MAX_PLAYERS players, not $playerCount")
    }

    fun deckFor(playerCount: Int): List<Card> = Card.fullDeck() - removedCards(playerCount).toSet()

    /** 17, 13, 10 or 8 cards for 3, 4, 5 or 6 players. */
    fun cardsPerHand(playerCount: Int): Int = deckFor(playerCount).size / playerCount

    /** The lowest club left in the deck leads the first trick: 2♣, or 3♣ / 4♣ at bigger tables. */
    fun openingCard(playerCount: Int): Card =
        deckFor(playerCount).filter { it.suit == Suit.CLUBS }.minBy { it.rank.value }

    /**
     * Cards [hand] may legally play into [trick].
     *
     * - The first trick must be led with [openingCard] (normally the 2 of clubs).
     * - You must follow the suit led if you can.
     * - Hearts can't be led until broken, unless the hand holds only hearts.
     * - On the first trick, a player who can't follow suit may not discard a point card
     *   (a heart or the Queen of Spades) unless they hold nothing else.
     */
    fun legalPlays(
        hand: List<Card>,
        trick: Trick,
        heartsBroken: Boolean,
        isFirstTrick: Boolean,
        openingCard: Card = Card.TWO_OF_CLUBS,
    ): List<Card> {
        if (hand.isEmpty()) return emptyList()

        val leadSuit = trick.leadSuit
        if (leadSuit == null) {
            if (isFirstTrick && openingCard in hand) return listOf(openingCard)
            if (heartsBroken) return hand
            return hand.filter { it.suit != Suit.HEARTS }.ifEmpty { hand }
        }

        val following = hand.filter { it.suit == leadSuit }
        if (following.isNotEmpty()) return following

        if (isFirstTrick) {
            val safe = hand.filter { !it.isPointCard }
            if (safe.isNotEmpty()) return safe
        }
        return hand
    }

    /**
     * Scores a hand from the cards each player took. If one player took all 26 points
     * (every heart and the Queen of Spades) they shot the moon. If their total before this
     * hand is at least [MOON_REDUCE_MIN_SCORE], a dice roll decides: usually (see
     * [MOON_REDUCE_CHANCE]) their own score drops by 26 and everyone else scores nothing;
     * otherwise, and always below that total, they score 0 and everyone else scores 26.
     * [scores] are the totals before this hand; [roll] is a random number in [0, 1).
     */
    fun scoreHand(taken: List<List<Card>>, scores: List<Int>? = null, roll: Double = Random.nextDouble()): HandResult {
        val raw = taken.map { cards -> cards.sumOf { it.points } }
        val shooter = raw.indexOfFirst { it == MOON_POINTS }.takeIf { it >= 0 }
        val reduceOwn = shooter != null && scores != null &&
            scores[shooter] >= MOON_REDUCE_MIN_SCORE && roll < MOON_REDUCE_CHANCE
        val scored = when {
            shooter == null -> raw
            reduceOwn -> List(raw.size) { if (it == shooter) -MOON_POINTS else 0 }
            else -> List(raw.size) { if (it == shooter) 0 else MOON_POINTS }
        }
        return HandResult(raw, scored, shooter)
    }

    fun isGameOver(scores: List<Int>): Boolean = scores.any { it >= GAME_OVER_SCORE }

    /** Seats with the lowest score (more than one on a tie). */
    fun winners(scores: List<Int>): List<Int> {
        val best = scores.min()
        return scores.indices.filter { scores[it] == best }
    }
}
