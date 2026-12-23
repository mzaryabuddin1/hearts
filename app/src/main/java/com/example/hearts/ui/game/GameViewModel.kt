package com.example.hearts.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hearts.game.Card
import com.example.hearts.game.GameState
import com.example.hearts.game.HeartsEngine
import com.example.hearts.game.MAX_PLAYERS
import com.example.hearts.game.PLAYER_COUNT
import com.example.hearts.game.PassDirection
import com.example.hearts.game.Phase
import com.example.hearts.game.Play
import com.example.hearts.game.Rules
import com.example.hearts.game.Trick
import com.example.hearts.game.bot.SimpleBot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The person holding the phone always sits at seat 0 of the state the screens draw. */
const val HUMAN_SEAT = 0

enum class Screen { PASS, TABLE, RESULT }

/** Options for a new game. Online the player count is fixed by who is in the room. */
data class TableSetup(val players: Int, val passing: Boolean, val heartsMustBreak: Boolean = true)

/** An emoji someone sent, shown over their seat for a moment. [seat] is in screen seats. */
data class Reaction(val id: String, val seat: Int, val emoji: String)

/** Emojis offered by the reaction button. */
val REACTION_EMOJIS = listOf(
    "😂", "🤣", "😎", "😱", "😭",
    "😡", "🤔", "🤯", "🤪", "🤡",
    "💩", "🙈", "🤢", "😈", "👻",
    "💀", "👍", "👏", "🔥", "💔",
    // Mooning, for fun: in Hearts you "shoot the moon"; here you can also show it.
    "🍑", "🌚", "🌝", "🎉", "🙏",
)

/** How long a reaction stays on screen. */
const val REACTION_SHOW_MS = 3200L

/**
 * Everything the game screens draw. [game] is always seen from the local player's seat
 * (they are seat 0), offline and online alike.
 */
data class GameUiState(
    val game: GameState,
    val playerNames: List<String>,
    /** Cards the local player has picked to pass. */
    val selectedForPass: Set<Card> = emptySet(),
    /** The trick drawn in the middle of the table (a finished trick lingers briefly). */
    val tableTrick: Trick = game.currentTrick,
    /** True while others are moving or a finished trick is on display. */
    val busy: Boolean = false,
    /** Offline, or the host online: may start the next hand or a new game. */
    val isInControl: Boolean = true,
    /** A pass was sent online and we are waiting for the host to confirm it. */
    val awaitingHost: Boolean = false,
    /** A card you played that is already on the table here, before the game confirms it. */
    val pendingPlay: Card? = null,
    /** A card picked before your turn; it is played the moment your turn comes. */
    val queuedCard: Card? = null,
    /** Seconds each person has to play, or null for no clock (offline). */
    val turnSeconds: Int? = null,
    val reactions: List<Reaction> = emptyList(),
) {
    val screen: Screen
        get() = when {
            game.phase == Phase.GAME_OVER && !busy -> Screen.RESULT
            game.needsPass(HUMAN_SEAT) || (game.phase == Phase.PASSING && awaitingHost) -> Screen.PASS
            else -> Screen.TABLE
        }

    /** Your hand as drawn: a card you just played has already left it. */
    val shownHand: List<Card>
        get() = pendingPlay?.let { game.hands[HUMAN_SEAT] - it } ?: game.hands[HUMAN_SEAT]

    /** The trick as drawn, including a card you just played. */
    val shownTrick: Trick
        get() {
            val card = pendingPlay ?: return tableTrick
            if (tableTrick.isComplete || tableTrick.plays.any { it.player == HUMAN_SEAT }) return tableTrick
            return tableTrick + Play(HUMAN_SEAT, card)
        }

    /** True while a completed trick is still shown in the middle. */
    val showingFinishedTrick: Boolean get() = shownTrick.isComplete

    /** Whose turn it is as far as the screen is concerned, or null between turns. */
    val turnSeat: Int?
        get() = if (game.phase != Phase.PLAYING || showingFinishedTrick) null
        else (shownTrick.leader + shownTrick.plays.size) % game.playerCount

    /** Identifies the turn on screen, so its clock restarts for each new turn. */
    val turnKey: Any?
        get() = turnSeat?.let { listOf(game.handNumber, game.tricksPlayed, shownTrick.plays.size, it) }

    /** Cards the local player may tap right now. */
    val playableCards: Set<Card>
        get() = if (busy || awaitingHost || pendingPlay != null) emptySet() else game.legalPlays(HUMAN_SEAT).toSet()

    val isHumanTurn: Boolean
        get() = !busy && !awaitingHost && pendingPlay == null &&
            game.phase == Phase.PLAYING && game.currentPlayer == HUMAN_SEAT

    /**
     * Before your turn, once someone has led: the cards you'll be allowed to play, which
     * you may queue. Empty when there is nothing to queue.
     */
    val queueableCards: Set<Card>
        get() = if (pendingPlay != null || isHumanTurn || tableTrick.isComplete) emptySet()
        else game.upcomingPlays(HUMAN_SEAT).toSet()

    /** The suit is set for this trick: cards you won't be able to play are greyed out. */
    fun isCardEnabled(card: Card): Boolean = when {
        isHumanTurn -> card in playableCards
        queueableCards.isNotEmpty() -> card in queueableCards
        else -> true
    }

    val showHandSummary: Boolean get() = !busy && game.phase == Phase.HAND_OVER && game.claim == null

    /** It's your turn and every remaining trick is certainly yours: offer to claim them. */
    val canClaim: Boolean get() = isHumanTurn && game.canClaim(HUMAN_SEAT)

    val passTargetName: String?
        get() = game.passDirection
            .takeIf { it != PassDirection.HOLD }
            ?.let { playerNames[it.target(HUMAN_SEAT, game.playerCount)] }

    /** Drops an unconfirmed play the game has moved past, and a queued card that no longer fits. */
    fun settled(): GameUiState {
        // Still waiting only while the game says it's our turn and the card is in our hand;
        // otherwise it was confirmed (or the clock played another card for us).
        val pending = pendingPlay?.takeIf {
            it in game.hands[HUMAN_SEAT] && game.phase == Phase.PLAYING && game.currentPlayer == HUMAN_SEAT
        }
        val base = if (pending == pendingPlay) this else copy(pendingPlay = pending)
        val queued = base.queuedCard?.takeIf { it in base.queueableCards || it in base.playableCards }
        return if (queued == base.queuedCard) base else base.copy(queuedCard = queued)
    }

    /** The queued card, if it's your turn now and the card may be played. */
    val queuedReadyToPlay: Card? get() = queuedCard?.takeIf { isHumanTurn && it in playableCards }
}

/**
 * What tapping [card] in your hand does: play it on your turn, or (un)queue it before
 * your turn. Returns the new state and the card to play now, if any.
 */
fun GameUiState.tapCard(card: Card): Pair<GameUiState, Card?> = when {
    card in playableCards -> copy(pendingPlay = card, queuedCard = null) to card
    card in queueableCards -> copy(queuedCard = if (queuedCard == card) null else card) to null
    else -> this to null
}

/** Offline play: you against bots, all on this phone. */
class GameViewModel : ViewModel() {

    /** Every seat except yours is a bot, so the runner can serve any table size. */
    private val runner = GameRunner(
        scope = viewModelScope,
        bots = (1 until MAX_PLAYERS).associateWith { SimpleBot("Bot") },
        onSnapshot = { snap ->
            _ui.update {
                it.copy(game = snap.game, tableTrick = snap.tableTrick, busy = snap.busy).settled()
            }
            playQueuedIfReady()
        },
    )

    private val _ui = MutableStateFlow(GameUiState(HeartsEngine.newGame(), namesFor(PLAYER_COUNT)))
    val ui: StateFlow<GameUiState> = _ui.asStateFlow()

    init {
        runner.start(_ui.value.game)
    }

    val setup: TableSetup
        get() = _ui.value.game.let { TableSetup(it.playerCount, it.passingEnabled, it.heartsMustBreak) }

    fun newGame(setup: TableSetup = this.setup) {
        val game = HeartsEngine.newGame(
            playerCount = setup.players, passingEnabled = setup.passing, heartsMustBreak = setup.heartsMustBreak,
        )
        _ui.value = GameUiState(game, namesFor(setup.players))
        runner.start(game)
    }

    /** The home screen's rule switch: a game with a different rule starts over. */
    fun useHeartsRule(heartsMustBreak: Boolean) {
        if (setup.heartsMustBreak != heartsMustBreak) newGame(setup.copy(heartsMustBreak = heartsMustBreak))
    }

    private fun namesFor(players: Int): List<String> =
        if (players == 4) listOf("You", "West", "North", "East")
        else listOf("You") + BOT_NAMES.take(players - 1)

    private companion object {
        val BOT_NAMES = listOf("Ava", "Ben", "Cleo", "Dev", "Eli")
    }

    fun requestMoon(dealId: String) = runner.requestMoon(HUMAN_SEAT, dealId)

    fun nextHand() = runner.nextHand()

    fun togglePassCard(card: Card) = _ui.update { it.withPassToggled(card) }

    fun confirmPass() {
        val ui = _ui.value
        if (!ui.game.needsPass(HUMAN_SEAT) || ui.selectedForPass.size != Rules.PASS_COUNT) return
        _ui.update { it.copy(selectedForPass = emptySet()) }
        runner.pass(HUMAN_SEAT, ui.selectedForPass.toList())
    }

    /** Plays the card on your turn (it lands on the table at once) or queues it before. */
    fun playCard(card: Card) {
        val (next, toPlay) = _ui.value.tapCard(card)
        _ui.value = next
        toPlay?.let { runner.play(HUMAN_SEAT, it) }
    }

    private fun playQueuedIfReady() {
        _ui.value.queuedReadyToPlay?.let(::playCard)
    }

    /** Takes the rest of the round: your hand is shown and the next round starts. */
    fun claim() {
        if (!_ui.value.canClaim) return
        _ui.update { it.copy(busy = true, queuedCard = null) }
        runner.claim(HUMAN_SEAT)
    }

    fun react(emoji: String) {
        val r = Reaction("local-${System.nanoTime()}", HUMAN_SEAT, emoji)
        _ui.update { it.copy(reactions = it.reactions + r) }
        viewModelScope.launch {
            delay(reactionShowMs(emoji))
            _ui.update { it.copy(reactions = it.reactions - r) }
        }
    }
}

fun GameUiState.withPassToggled(card: Card): GameUiState {
    val selected = selectedForPass
    return when {
        card in selected -> copy(selectedForPass = selected - card)
        selected.size < Rules.PASS_COUNT -> copy(selectedForPass = selected + card)
        else -> this
    }
}
