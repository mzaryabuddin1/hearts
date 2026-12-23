package com.example.hearts.game

import kotlin.random.Random

/** Pure state transitions for a game of Hearts. Illegal actions throw [IllegalArgumentException]. */
object HeartsEngine {

    /**
     * A new game for [playerCount] players (3 to 6). With [passingEnabled] false every
     * hand is played as dealt.
     */
    fun newGame(
        random: Random = Random.Default,
        playerCount: Int = PLAYER_COUNT,
        passingEnabled: Boolean = true,
        heartsMustBreak: Boolean = true,
    ): GameState = deal(
        handNumber = 0,
        scores = List(playerCount) { 0 },
        deck = Rules.deckFor(playerCount).shuffled(random),
        passingEnabled = passingEnabled,
    ).copy(heartsMustBreak = heartsMustBreak)

    /**
     * Deals [deck] in equal blocks: the first block to seat 0, the next to seat 1, and so
     * on. The table size is `scores.size`, and the deck must be [Rules.deckFor] that size.
     * On a hold hand (or with passing off) play starts straight away.
     */
    fun deal(
        handNumber: Int,
        scores: List<Int>,
        deck: List<Card>,
        passingEnabled: Boolean = true,
    ): GameState {
        val n = scores.size
        require(n in MIN_PLAYERS..MAX_PLAYERS) { "Hearts needs $MIN_PLAYERS to $MAX_PLAYERS players" }
        require(deck.size == deck.toSet().size && deck.toSet() == Rules.deckFor(n).toSet()) {
            "Deck must be the ${Rules.deckFor(n).size} cards used for $n players"
        }
        val perHand = deck.size / n
        val hands = List(n) { seat -> deck.subList(seat * perHand, (seat + 1) * perHand).sorted() }
        val direction = if (passingEnabled) PassDirection.forHand(handNumber, n) else PassDirection.HOLD
        val state = GameState(
            dealId = java.util.UUID.randomUUID().toString(),
            hands = hands,
            scores = scores,
            handNumber = handNumber,
            passDirection = direction,
            phase = Phase.PASSING,
            currentTrick = Trick(leader = 0, playerCount = n),
            passingEnabled = passingEnabled,
        )
        return if (direction == PassDirection.HOLD) startPlay(state) else state
    }

    fun submitPass(state: GameState, player: Int, cards: List<Card>): GameState {
        require(state.phase == Phase.PASSING) { "Not in the passing phase" }
        require(player !in state.passes) { "Seat $player has already passed" }
        require(cards.size == Rules.PASS_COUNT && cards.toSet().size == Rules.PASS_COUNT) {
            "Must pass exactly ${Rules.PASS_COUNT} different cards"
        }
        require(state.hands[player].containsAll(cards)) { "Can only pass cards in your hand" }

        val n = state.playerCount
        val passes = state.passes + (player to cards)
        if (passes.size < n) return state.copy(passes = passes)

        val hands = state.hands.mapIndexed { seat, hand -> (hand - passes.getValue(seat).toSet()).toMutableList() }
        val received = List(n) { mutableListOf<Card>() }
        for (from in 0 until n) {
            val to = state.passDirection.target(from, n)
            hands[to] += passes.getValue(from)
            received[to] += passes.getValue(from)
        }
        return startPlay(
            state.copy(
                hands = hands.map { it.sorted() },
                received = received.map { it.sorted() },
            )
        )
    }

    fun playCard(state: GameState, player: Int, card: Card): GameState {
        require(state.phase == Phase.PLAYING) { "Not in the playing phase" }
        require(player == state.currentPlayer) { "It is not seat $player's turn" }
        require(card in state.legalPlays(player)) { "$card is not a legal play" }

        val hands = state.hands.mapIndexed { seat, hand -> if (seat == player) hand - card else hand }
        val trick = state.currentTrick + Play(player, card)
        val heartsBroken = state.heartsBroken || card.suit == Suit.HEARTS

        if (!trick.isComplete) {
            return state.copy(hands = hands, currentTrick = trick, heartsBroken = heartsBroken)
        }

        val winner = trick.winner()
        val taken = state.taken.mapIndexed { seat, cards ->
            if (seat == winner) cards + trick.plays.map { it.card } else cards
        }
        val next = state.copy(
            hands = hands,
            currentTrick = Trick(leader = winner, playerCount = state.playerCount),
            lastTrick = trick,
            taken = taken,
            heartsBroken = heartsBroken,
            tricksPlayed = state.tricksPlayed + 1,
        )
        // The round is over once every heart and the queen are gone: what's left is worth nothing.
        val pointsGone = next.pointsLeft == 0
        return if (next.tricksPlayed == next.cardsPerHand || pointsGone) finishHand(next) else next
    }

    /**
     * [player] claims every remaining trick (see [GameState.canClaim]): all cards still in
     * hands and on the table go to them and the round is scored straight away.
     */
    fun claim(state: GameState, player: Int): GameState {
        require(state.canClaim(player)) { "Seat $player can't claim the rest" }
        val n = state.playerCount
        val remaining = state.hands.flatten() + state.currentTrick.plays.map { it.card }
        val taken = state.taken.mapIndexed { seat, cards -> if (seat == player) cards + remaining else cards }
        return finishHand(
            state.copy(
                hands = List(n) { emptyList() },
                currentTrick = Trick(leader = player, playerCount = n),
                taken = taken,
                heartsBroken = state.heartsBroken || remaining.any { it.suit == Suit.HEARTS },
                tricksPlayed = state.cardsPerHand,
                claim = Claim(player, state.hands[player], state.pointsLeft, state.hands),
            )
        )
    }

    fun startNextHand(
        state: GameState,
        random: Random = Random.Default,
        moonSeat: Int? = null,
    ): GameState {
        require(state.phase == Phase.HAND_OVER) { "The hand is not over" }
        val direction = if (state.passingEnabled) PassDirection.forHand(state.handNumber + 1, state.playerCount)
            else PassDirection.HOLD
        val deck = if (moonSeat == null) Rules.deckFor(state.playerCount).shuffled(random)
            else MoonDeal.deck(state.playerCount, moonSeat, direction, random)
        return deal(
            handNumber = state.handNumber + 1,
            scores = state.scores,
            deck = deck,
            passingEnabled = state.passingEnabled,
        ).copy(lastHandResult = state.lastHandResult, heartsMustBreak = state.heartsMustBreak)
    }

    private fun startPlay(state: GameState): GameState {
        val leader = state.hands.indexOfFirst { state.openingCard in it }
        return state.copy(
            phase = Phase.PLAYING,
            passes = emptyMap(),
            currentTrick = Trick(leader, playerCount = state.playerCount),
        )
    }

    private fun finishHand(state: GameState): GameState {
        val result = Rules.scoreHand(state.taken, state.scores)
        val scores = state.scores.zip(result.scoredPoints) { total, add -> total + add }
        val phase = if (Rules.isGameOver(scores)) Phase.GAME_OVER else Phase.HAND_OVER
        return state.copy(scores = scores, phase = phase, lastHandResult = result)
    }
}
