package com.example.hearts.ui.game

import com.example.hearts.game.Card
import com.example.hearts.game.GameState
import com.example.hearts.game.HeartsEngine
import com.example.hearts.game.Phase
import com.example.hearts.game.Player
import com.example.hearts.game.Trick
import com.example.hearts.game.viewFor
import com.example.hearts.game.bot.SimpleBot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the runner is currently showing: the game, the trick in the middle, and whether it is mid-animation. */
data class TableSnapshot(val game: GameState, val tableTrick: Trick, val busy: Boolean)

/**
 * Owns the authoritative [GameState] on one device: the only device in offline play, the
 * host's device online. Human moves (local or remote) come in through [pass], [play],
 * [nextHand] and [start]; seats in [bots] are played automatically with short pauses so
 * people can follow. All actions are processed one at a time, in order, so moves from
 * several players can never interleave.
 *
 * With [turnTimeoutMs] set, a person who doesn't play within that time has a card
 * played for them (the bot's choice), so one idle player can't stall the table.
 */
class GameRunner(
    private val scope: CoroutineScope,
    private val bots: Map<Int, Player>,
    private val turnTimeoutMs: Long? = null,
    private val onSnapshot: (TableSnapshot) -> Unit,
) {
    private sealed interface Action {
        data class Start(val game: GameState) : Action
        data class Pass(val seat: Int, val cards: List<Card>) : Action
        data class PlayCard(val seat: Int, val card: Card) : Action
        data object NextHand : Action
        data class Claim(val seat: Int) : Action
        /** [turn] identifies the turn that ran out, so a late timer can't play a later turn. */
        data class Timeout(val turn: TurnKey) : Action
    }

    /** One turn: same hand, same trick, same number of cards already played. */
    data class TurnKey(val hand: Int, val trick: Int, val played: Int, val seat: Int)

    private val autoPlayer = SimpleBot("Auto")
    private var timer: Job? = null
    private var armedFor: TurnKey? = null

    private val actions = Channel<Action>(Channel.UNLIMITED)
    private var game: GameState? = null

    init {
        scope.launch { for (action in actions) handle(action) }
    }

    // All runner entry points and snapshots use the same main dispatcher. Reserve immediately
    // so a request made during the claim reveal reaches the automatic deal as well.
    private var moonSeat: Int? = null

    fun requestMoon(seat: Int, dealId: String) {
        val current = game ?: return
        if (current.dealId != dealId || current.phase == Phase.GAME_OVER ||
            seat !in current.hands.indices || seat in bots || moonSeat != null) return
        moonSeat = seat
    }

    private suspend fun advance(state: GameState) {
        val next = HeartsEngine.startNextHand(state, moonSeat = moonSeat)
        moonSeat = null
        publish(next, busy = false)
        botPasses()
    }

    fun start(game: GameState) { actions.trySend(Action.Start(game)) }
    fun pass(seat: Int, cards: List<Card>) { actions.trySend(Action.Pass(seat, cards)) }
    fun play(seat: Int, card: Card) { actions.trySend(Action.PlayCard(seat, card)) }
    fun nextHand() { actions.trySend(Action.NextHand) }
    fun claim(seat: Int) { actions.trySend(Action.Claim(seat)) }

    private suspend fun handle(action: Action) {
        when (action) {
            is Action.Start -> {
                moonSeat = null
                armedFor = null
                timer?.cancel()
                publish(action.game, busy = false)
                botPasses()
            }
            is Action.Pass -> {
                val g = game ?: return
                if (!g.needsPass(action.seat)) return
                val next = runCatching { HeartsEngine.submitPass(g, action.seat, action.cards) }.getOrNull() ?: return
                publish(next, busy = false)
            }
            is Action.PlayCard -> {
                val g = game ?: return
                if (action.card !in g.legalPlays(action.seat)) return // stale or illegal: ignore
                applyPlay(action.seat, action.card)
            }
            Action.NextHand -> {
                val g = game ?: return
                if (g.phase != Phase.HAND_OVER) return
                advance(g)
            }
            is Action.Claim -> {
                val g = game ?: return
                if (g.canClaim(action.seat)) applyClaim(action.seat) // a stale claim is ignored
            }
            is Action.Timeout -> {
                val g = game ?: return
                if (g.phase == Phase.PLAYING && g.turnKey() == action.turn) {
                    applyPlay(g.currentPlayer, autoPlayer.choosePlay(g.viewFor(g.currentPlayer)))
                }
            }
        }
        playBotTurns()
        armTurnTimer()
    }

    private fun GameState.turnKey() = TurnKey(handNumber, tricksPlayed, currentTrick.plays.size, currentPlayer)

    /** Starts the clock for the person now to play (bots don't need one). */
    private fun armTurnTimer() {
        val limit = turnTimeoutMs ?: return
        val g = game ?: return
        if (g.phase != Phase.PLAYING || g.currentPlayer in bots) return
        val key = g.turnKey()
        if (key == armedFor) return // still the same turn: keep the clock running
        armedFor = key
        timer?.cancel()
        timer = scope.launch {
            delay(limit)
            actions.trySend(Action.Timeout(key))
        }
    }

    private suspend fun botPasses() {
        var g = game ?: return
        for ((seat, bot) in bots) {
            if (seat < g.playerCount && g.needsPass(seat)) {
                g = HeartsEngine.submitPass(g, seat, bot.choosePass(g.viewFor(seat)))
            }
        }
        publish(g, busy = false)
    }

    /** Lets bots move until a human is to play or the hand ends. */
    private suspend fun playBotTurns() {
        while (true) {
            val g = game ?: return
            val bot = bots[g.currentPlayer]
            if (g.phase != Phase.PLAYING || bot == null) break
            publish(g, busy = true)
            delay(BOT_DELAY_MS)
            // Bots claim too when the rest of the round is certainly theirs.
            if (g.canClaim(g.currentPlayer)) applyClaim(g.currentPlayer)
            else applyPlay(g.currentPlayer, bot.choosePlay(g.viewFor(g.currentPlayer)))
        }
        game?.let { publish(it, busy = false) }
    }

    /**
     * Ends the round with [seat]'s claim, shows their hand to everyone for a few seconds,
     * then deals the next round (or finishes the game).
     */
    private suspend fun applyClaim(seat: Int) {
        val claimed = HeartsEngine.claim(game ?: return, seat)
        publish(claimed, busy = true)
        delay(CLAIM_REVEAL_MS)
        if (claimed.phase == Phase.HAND_OVER) {
            advance(claimed)
        } else {
            publish(claimed, busy = false)
        }
    }

    private suspend fun applyPlay(seat: Int, card: Card) {
        val before = game ?: return
        val after = HeartsEngine.playCard(before, seat, card)
        if (after.tricksPlayed == before.tricksPlayed) {
            publish(after, busy = true)
            return
        }
        // Trick finished: leave it on the table for a moment so everyone can see it.
        publish(after, busy = true, tableTrick = after.lastTrick)
        delay(TRICK_PAUSE_MS)
        publish(after, busy = false)
    }

    private fun publish(g: GameState, busy: Boolean, tableTrick: Trick? = null) {
        game = g
        onSnapshot(TableSnapshot(g, tableTrick ?: g.currentTrick, busy))
    }

    companion object {
        const val BOT_DELAY_MS = 600L
        const val TRICK_PAUSE_MS = 1200L
        /** How long a claimed hand stays face up before the next round. */
        const val CLAIM_REVEAL_MS = 6000L
        /** How long a person has to play a card online. */
        const val TURN_SECONDS = 30
        /** The host waits a little longer than the clock players see, for network delay. */
        const val TURN_TIMEOUT_MS = TURN_SECONDS * 1000L + 1500L
    }
}
