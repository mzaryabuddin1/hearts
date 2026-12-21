package com.example.hearts.game

import kotlinx.serialization.Serializable

/** Suit order here is also the display order in a sorted hand (alternating colours). */
enum class Suit(val symbol: Char, val letter: Char) {
    CLUBS('♣', 'C'),
    DIAMONDS('♦', 'D'),
    SPADES('♠', 'S'),
    HEARTS('♥', 'H'),
}

enum class Rank(val value: Int, val label: String) {
    TWO(2, "2"), THREE(3, "3"), FOUR(4, "4"), FIVE(5, "5"), SIX(6, "6"),
    SEVEN(7, "7"), EIGHT(8, "8"), NINE(9, "9"), TEN(10, "10"),
    JACK(11, "J"), QUEEN(12, "Q"), KING(13, "K"), ACE(14, "A"),
}

@Serializable
data class Card(val rank: Rank, val suit: Suit) : Comparable<Card> {

    /** Hearts are worth 1 point each, the Queen of Spades 13. */
    val points: Int
        get() = when {
            suit == Suit.HEARTS -> 1
            rank == Rank.QUEEN && suit == Suit.SPADES -> 13
            else -> 0
        }

    val isPointCard: Boolean get() = points > 0

    override fun compareTo(other: Card): Int =
        compareValuesBy(this, other, { it.suit }, { it.rank })

    /** Short code such as "QS" or "10H"; [Card.of] parses it back. */
    val code: String get() = "${rank.label}${suit.letter}"

    override fun toString(): String = "${rank.label}${suit.symbol}"

    companion object {
        val TWO_OF_CLUBS = Card(Rank.TWO, Suit.CLUBS)
        val QUEEN_OF_SPADES = Card(Rank.QUEEN, Suit.SPADES)

        fun fullDeck(): List<Card> =
            Suit.entries.flatMap { suit -> Rank.entries.map { rank -> Card(rank, suit) } }

        /** Parses short codes such as "2C", "10H", "TH", "QS", "AD". Handy in tests. */
        fun of(code: String): Card {
            val text = code.trim().uppercase()
            require(text.length >= 2) { "Bad card code: $code" }
            val suit = Suit.entries.firstOrNull { it.letter == text.last() }
                ?: throw IllegalArgumentException("Bad suit in: $code")
            val rankText = text.dropLast(1).let { if (it == "T") "10" else it }
            val rank = Rank.entries.firstOrNull { it.label == rankText }
                ?: throw IllegalArgumentException("Bad rank in: $code")
            return Card(rank, suit)
        }

        fun listOf(vararg codes: String): List<Card> = codes.map(::of)
    }
}
