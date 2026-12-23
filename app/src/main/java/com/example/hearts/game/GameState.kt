package com.example.hearts.game

import kotlinx.serialization.Serializable

enum class Phase { PASSING, PLAYING, HAND_OVER, GAME_OVER }

/**
 * A player who was sure to win every remaining trick claimed them, ending the round
 * early. [cards] is the hand they showed everyone; [points] what the claim was worth.
 */
@Serializable
data class Claim(
    val seat: Int,
    val cards: List<Card>,
    val points: Int,
    /** Everyone's cards at the moment of the claim (by seat), shown to all to check it. */
    val hands: List<List<Card>> = emptyList(),
)

/**
 * Immutable snapshot of a game. Every change goes through [HeartsEngine], which returns
 * a new state, so this is easy to hold in a ViewModel and, later, to sync online.
 */
@Serializable
data class GameState(
    val hands: List<List<Card>>,
    val scores: List<Int>,
    val handNumber: Int,
    val passDirection: PassDirection,
    val phase: Phase,
    /** Cards chosen for passing so far this hand, by seat. */
    val passes: Map<Int, List<Card>> = emptyMap(),
    /** Cards each seat received in this hand's pass (empty on a hold hand). */
    val received: List<List<Card>> = List(hands.size) { emptyList() },
    val currentTrick: Trick,
    /** The most recently completed trick, for showing it before it is cleared. */
    val lastTrick: Trick? = null,
    /** Cards each seat has taken in tricks this hand. */
    val taken: List<List<Card>> = List(hands.size) { emptyList() },
    val heartsBroken: Boolean = false,
    val tricksPlayed: Int = 0,
    /** Scoring of the last finished hand. */
    val lastHandResult: HandResult? = null,
    /** False when the host turned passing off: every hand is a hold hand. */
    val passingEnabled: Boolean = true,
    /**
     * Standard rule: hearts can't be led until one has been played. False lets players
     * lead hearts at any time.
     */
    val heartsMustBreak: Boolean = true,
    /** Set when this round ended with a claim; cleared by the next deal. */
    val claim: Claim? = null,
    /** Reject late requests, even across rematches with the same hand number. */
    val dealId: String? = null,
) {
    /** 3 to 6. */
    val playerCount: Int get() = hands.size

    val cardsPerHand: Int get() = Rules.cardsPerHand(playerCount)

    /** The card that must lead the first trick (2♣, or 3♣ / 4♣ at 5 / 6 players). */
    val openingCard: Card get() = Rules.openingCard(playerCount)

    val currentPlayer: Int get() = (currentTrick.leader + currentTrick.plays.size) % playerCount

    val isFirstTrick: Boolean get() = tricksPlayed == 0

    /** Points taken so far this hand, before any moon adjustment. */
    val handPoints: List<Int> get() = taken.map { cards -> cards.sumOf { it.points } }

    val winners: List<Int> get() = Rules.winners(scores)

    /** Hearts may be led: they're broken, or the table plays without that rule. */
    val canLeadHearts: Boolean get() = heartsBroken || !heartsMustBreak

    fun legalPlays(player: Int): List<Card> =
        if (phase != Phase.PLAYING || player != currentPlayer) emptyList()
        else Rules.legalPlays(hands[player], currentTrick, canLeadHearts, isFirstTrick, openingCard)

    /**
     * Cards [player] will be allowed to play into the current trick once their turn comes,
     * so they can pick one early. Empty until someone has led (the suit isn't known yet)
     * and once [player] has played to this trick.
     */
    fun upcomingPlays(player: Int): List<Card> =
        if (phase != Phase.PLAYING || currentTrick.plays.isEmpty() || currentTrick.isComplete ||
            currentTrick.plays.any { it.player == player }
        ) emptyList()
        else Rules.legalPlays(hands[player], currentTrick, canLeadHearts, isFirstTrick, openingCard)

    fun needsPass(player: Int): Boolean = phase == Phase.PASSING && player !in passes

    /**
     * True when it is [player]'s turn and they will win every remaining trick whatever
     * they play and whatever anyone else plays, so they may claim the rest of the round.
     *
     * Leading, that means each of their cards is higher than every card the others hold
     * in its suit (so even their lowest card in a suit wins, and they keep the lead).
     * Mid-trick, every card they're allowed to play must win this trick against anything
     * still to come, and the rest of their hand must then pass the leading test.
     */
    fun canClaim(player: Int): Boolean {
        if (phase != Phase.PLAYING || player != currentPlayer) return false
        val hand = hands[player]
        if (hand.size < 2) return false // one card left: just play it
        val others = hands.indices.filter { it != player }.flatMap { hands[it] }

        fun winsEveryLead(mine: List<Card>) = mine.groupBy { it.suit }.all { (suit, cards) ->
            val theirBest = others.filter { it.suit == suit }.maxOfOrNull { it.rank.value }
            theirBest == null || cards.minOf { it.rank.value } > theirBest
        }

        val lead = currentTrick.leadSuit ?: return winsEveryLead(hand)
        val bestSoFar = currentTrick.plays.filter { it.card.suit == lead }.maxOf { it.card.rank.value }
        val stillToPlay = (1 until playerCount - currentTrick.plays.size).map { (player + it) % playerCount }
        val theirBestToCome = stillToPlay.flatMap { hands[it] }.filter { it.suit == lead }.maxOfOrNull { it.rank.value }
        return legalPlays(player).all { card ->
            card.suit == lead && card.rank.value > bestSoFar &&
                (theirBestToCome == null || card.rank.value > theirBestToCome) &&
                winsEveryLead(hand - card)
        }
    }

    /** Points [player] would add by claiming now: everything still in hands and on the table. */
    val pointsLeft: Int
        get() = hands.sumOf { h -> h.sumOf { it.points } } + currentTrick.points
}

/**
 * The same game seen from [seat]: that seat becomes seat 0 (bottom of the screen), the
 * player on its left becomes seat 1, and so on. Pass directions keep their meaning.
 * Used so every online player sees themselves at the bottom of the table.
 */
fun GameState.rotatedFor(seat: Int): GameState {
    if (seat == 0) return this
    val n = playerCount
    fun r(s: Int) = (s - seat + n) % n
    fun <T> List<T>.rot(): List<T> = List(size) { this[(it + seat) % n] }
    fun Trick.rot() = Trick(r(leader), plays.map { Play(r(it.player), it.card) }, n)
    return copy(
        hands = hands.rot(),
        scores = scores.rot(),
        passes = passes.mapKeys { r(it.key) },
        received = received.rot(),
        currentTrick = currentTrick.rot(),
        lastTrick = lastTrick?.rot(),
        taken = taken.rot(),
        claim = claim?.copy(seat = r(claim.seat), hands = if (claim.hands.isEmpty()) claim.hands else claim.hands.rot()),
        lastHandResult = lastHandResult?.let { res ->
            HandResult(res.rawPoints.rot(), res.scoredPoints.rot(), res.moonShooter?.let(::r))
        },
    )
}
