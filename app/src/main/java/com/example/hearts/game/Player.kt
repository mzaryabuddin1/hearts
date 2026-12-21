package com.example.hearts.game

/**
 * Everything one seat is allowed to see. Opponents' hands are not included, so the same
 * view can be handed to a bot, a local human or, later, a remote player.
 */
data class PlayerView(
    val seat: Int,
    /** Players at the table (3 to 6). */
    val playerCount: Int,
    val hand: List<Card>,
    /** Legal cards right now; empty when it isn't this seat's turn to play. */
    val legalPlays: List<Card>,
    val currentTrick: Trick,
    val heartsBroken: Boolean,
    val isFirstTrick: Boolean,
    val passDirection: PassDirection,
    val scores: List<Int>,
    val handPoints: List<Int>,
    /** Cards from tricks already completed this hand. */
    val playedCards: Set<Card>,
) {
    /** True while nobody has played the Queen of Spades this hand. */
    val queenOfSpadesUnplayed: Boolean
        get() = Card.QUEEN_OF_SPADES !in playedCards &&
            currentTrick.plays.none { it.card == Card.QUEEN_OF_SPADES }
}

fun GameState.viewFor(seat: Int): PlayerView = PlayerView(
    seat = seat,
    playerCount = playerCount,
    hand = hands[seat],
    legalPlays = legalPlays(seat),
    currentTrick = currentTrick,
    heartsBroken = canLeadHearts,
    isFirstTrick = isFirstTrick,
    passDirection = passDirection,
    scores = scores,
    handPoints = handPoints,
    playedCards = taken.flatten().toSet(),
)

/**
 * A seat at the table. Bots answer immediately; a remote (online) player can implement
 * this by suspending until their move arrives over the network.
 */
interface Player {
    val name: String

    /** Choose exactly [Rules.PASS_COUNT] cards from [PlayerView.hand]. */
    suspend fun choosePass(view: PlayerView): List<Card>

    /** Choose one card from [PlayerView.legalPlays]. */
    suspend fun choosePlay(view: PlayerView): Card
}
