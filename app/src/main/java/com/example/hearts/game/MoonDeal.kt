package com.example.hearts.game

import kotlin.random.Random

/** Construct the deck before dealing. No changes to an in-progress hand or to the pass choices. */
object MoonDeal {
    fun deck(n: Int, seat: Int, direction: PassDirection, random: Random): List<Card> {
        require(seat in 0 until n)
        val pool = Rules.deckFor(n).toMutableList()
        val size = pool.size / n
        val hands = List(n) { mutableListOf<Card>() }
        val target = hands[seat]
        val suits = mutableListOf(Suit.CLUBS, Suit.HEARTS)
        if (random.nextInt(4) != 0) suits += Suit.SPADES
        if (suits.size == 2 || random.nextBoolean()) suits += Suit.DIAMONDS
        val opener = pool.first()
        fun high(suit: Suit) {
            target += pool.removeAt(pool.indexOfLast { it.suit == suit })
        }
        high(Suit.CLUBS)
        repeat(3) { high(Suit.HEARTS) }
        // Most deals have complete runs. In one in four, leave room for a possible loser.
        val strong = size - if (random.nextInt(4) == 0) 1 else 0
        while (target.size < strong) {
            high(suits.filter { s -> pool.any { it.suit == s && it != opener } }.random(random))
        }
        pool.shuffle(random)
        if (target.size < size) target += pool.removeAt(pool.lastIndex)

        if (direction != PassDirection.HOLD) {
            val from = hands.indices.first { direction.target(it, n) == seat }
            val source = hands[from]
            // Give the sender three likely discards. They still decide which cards to send.
            source += target.filter { it.rank >= Rank.QUEEN && it.suit in listOf(Suit.SPADES, Suit.HEARTS) }
                .shuffled(random).take(Rules.PASS_COUNT)
            target.removeAll(source.toSet())
            val low = pool.filter { it.rank.value <= 8 }.take(Rules.PASS_COUNT)
            target += low
            pool.removeAll(low.toSet())
            var spades = source.count { it.suit == Suit.SPADES }
            val cards = pool.iterator()
            while (cards.hasNext() && source.size < size) {
                val c = cards.next()
                if (c.suit == Suit.SPADES && (c.rank >= Rank.QUEEN || spades >= 4)) continue
                if (c.suit == Suit.SPADES) spades++
                source += c
                cards.remove()
            }
        }
        for (hand in hands) while (hand.size < size) hand += pool.removeAt(pool.lastIndex)
        return hands.flatten()
    }
}
