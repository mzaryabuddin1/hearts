package com.example.hearts.game

import kotlinx.serialization.Serializable

/**
 * Seats are numbered clockwise from 0. Seat 0 is the local player (bottom of the table),
 * seat 1 is on their left, and so on round the table.
 */
const val PLAYER_COUNT = 4
const val MIN_PLAYERS = 3
const val MAX_PLAYERS = 6

@Serializable
data class Play(val player: Int, val card: Card)

@Serializable
data class Trick(
    val leader: Int,
    val plays: List<Play> = emptyList(),
    val playerCount: Int = PLAYER_COUNT,
) {

    val leadSuit: Suit? get() = plays.firstOrNull()?.card?.suit

    val isComplete: Boolean get() = plays.size == playerCount

    val points: Int get() = plays.sumOf { it.card.points }

    /** The play currently winning the trick: the highest card of the suit led. */
    fun winningPlay(): Play? {
        val lead = leadSuit ?: return null
        return plays.filter { it.card.suit == lead }.maxBy { it.card.rank.value }
    }

    fun winner(): Int {
        check(isComplete) { "Trick is not complete" }
        return winningPlay()!!.player
    }

    operator fun plus(play: Play): Trick = copy(plays = plays + play)
}

enum class PassDirection {
    LEFT, RIGHT, ACROSS, HOLD;

    /** The seat that receives the cards passed by [from] at a table of [playerCount]. */
    fun target(from: Int, playerCount: Int = PLAYER_COUNT): Int = when (this) {
        LEFT -> (from + 1) % playerCount
        RIGHT -> (from + playerCount - 1) % playerCount
        ACROSS -> (from + playerCount / 2) % playerCount
        HOLD -> from
    }

    companion object {
        /**
         * Four players: left, right, across, hold. Any other table size has no seat
         * straight across, so it cycles left, right, hold. [handNumber] starts at 0.
         */
        fun forHand(handNumber: Int, playerCount: Int = PLAYER_COUNT): PassDirection {
            val cycle = if (playerCount == 4) entries else listOf(LEFT, RIGHT, HOLD)
            return cycle[handNumber % cycle.size]
        }
    }
}
