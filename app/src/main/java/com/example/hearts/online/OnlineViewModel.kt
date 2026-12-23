package com.example.hearts.online

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hearts.game.Card
import com.example.hearts.game.GameCodec
import com.example.hearts.game.GameState
import com.example.hearts.game.HeartsEngine
import com.example.hearts.game.MAX_PLAYERS
import com.example.hearts.game.MIN_PLAYERS
import com.example.hearts.game.PLAYER_COUNT
import com.example.hearts.game.Phase
import com.example.hearts.game.Rules
import com.example.hearts.game.bot.SimpleBot
import com.example.hearts.game.rotatedFor
import com.example.hearts.ui.game.GameRunner
import com.example.hearts.ui.game.GameUiState
import com.example.hearts.ui.game.HUMAN_SEAT
import com.example.hearts.ui.game.isReactionCode
import com.example.hearts.ui.game.reactionShowMs
import com.example.hearts.ui.game.Reaction
import com.example.hearts.ui.game.tapCard
import com.example.hearts.ui.game.TableSnapshot
import com.example.hearts.ui.game.withPassToggled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OnlineStage { MENU, LOBBY, GAME }

data class LobbySeat(val seat: Int, val name: String?, val isYou: Boolean)

data class OnlineUiState(
    val configured: Boolean,
    val name: String = "",
    val codeInput: String = "",
    /** The player arrived through an invite link: show a join-only screen first. */
    val fromInvite: Boolean = false,
    /** A network call is in progress (creating or joining a room). */
    val working: Boolean = false,
    val error: String? = null,
    val roomCode: String? = null,
    val mySeat: Int = 0,
    val isHost: Boolean = false,
    val seats: List<LobbySeat> = emptyList(),
    val status: RoomStatus = RoomStatus.LOBBY,
    val inviteLink: String? = null,
    /** Host's lobby switch: pass 3 cards before each hand. */
    val passingEnabled: Boolean = true,
    /** Host's lobby switch: bots fill the table up to 4 players. */
    val fillWithBots: Boolean = false,
    /** Host's lobby switch: hearts can't be led until broken. */
    val heartsMustBreak: Boolean = true,
    /** The game as the screens draw it: rotated so you are at the bottom. */
    val game: GameUiState? = null,
) {
    /** People in the room (bots not counted). */
    val humanCount: Int get() = seats.count { it.name != null }

    /** Players the game would have if the host started now. */
    val tableSize: Int get() = if (fillWithBots) maxOf(humanCount, PLAYER_COUNT) else humanCount

    val canStart: Boolean get() = isHost && tableSize in MIN_PLAYERS..MAX_PLAYERS

    val stage: OnlineStage
        get() = when {
            roomCode == null -> OnlineStage.MENU
            status == RoomStatus.PLAYING && game != null -> OnlineStage.GAME
            else -> OnlineStage.LOBBY
        }
}

/**
 * Play with friends. The host's phone runs the [GameRunner] (with bots in any empty seat)
 * and publishes every state to the room; guests send their moves to the host and draw
 * the published state from their own seat.
 */
class OnlineViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("hearts", Context.MODE_PRIVATE)
    private val configured = RoomRepository.isConfigured(app)
    private val repo: RoomRepository? = if (configured) RoomRepository() else null

    private val _ui = MutableStateFlow(
        OnlineUiState(configured = configured, name = prefs.getString(KEY_NAME, "").orEmpty())
    )
    val ui: StateFlow<OnlineUiState> = _ui.asStateFlow()

    /** Everything tied to the current room; cancelled when you leave. */
    private var roomScope: CoroutineScope? = null
    private var myUid: String? = null
    private var room: Room? = null

    /** Your game seat once play starts (the host is always game seat 0). */
    private var myGameSeat = 0

    // Host side
    private var runner: GameRunner? = null
    private var lastPublished: GameState? = null

    // Guest side
    private val guestStates = Channel<GameState>(Channel.UNLIMITED)
    private var lastStateJson: String? = null
    private var shownGame: GameState? = null
    private var seatKept = false

    // Reactions already shown (or skipped because they were there when we arrived).
    private val seenReactions = mutableSetOf<String>()
    private var reactionsPrimed = false

    // ---- Menu ----

    fun setName(name: String) = _ui.update { it.copy(name = name.take(16)) }

    fun setCode(code: String) = _ui.update { it.copy(codeInput = RoomCodes.normalize(code)) }

    /** From an invite link: fill in the code so the player only has to tap Join. */
    fun prefillCode(code: String) {
        if (_ui.value.roomCode == null) {
            setCode(code)
            _ui.update { it.copy(fromInvite = true) }
            dismissError() // an old message (e.g. "host closed the room") no longer applies
        }
    }

    fun dismissError() = _ui.update { it.copy(error = null) }

    /** Leave the join-only invite screen, e.g. to create a room instead. */
    fun clearInvite() = _ui.update { it.copy(fromInvite = false) }

    fun createRoom() = withNetwork { repo ->
        val name = savedName()
        val code = repo.createRoom(name, prefs.getBoolean(KEY_HEARTS_BREAK, true))
        enterRoom(code, seat = 0, isHost = true)
    }

    fun joinRoom() = withNetwork { repo ->
        val code = _ui.value.codeInput
        if (code.length != RoomCodes.LENGTH) throw RoomException("Enter the ${RoomCodes.LENGTH}-character room code.")
        val name = savedName()
        val seat = repo.joinRoom(code, name)
        enterRoom(code, seat, isHost = seat == 0)
    }

    // ---- Lobby ----

    /** Host only: turn passing on or off for the next game. */
    fun setPassingEnabled(enabled: Boolean) = saveSettings(passing = enabled)

    /** Host only: let bots fill the table up to 4 players. */
    fun setFillWithBots(enabled: Boolean) = saveSettings(fillBots = enabled)

    /** Host only: whether hearts must be broken before they can be led. */
    fun setHeartsMustBreak(enabled: Boolean) = saveSettings(heartsBreak = enabled)

    private fun saveSettings(
        passing: Boolean = _ui.value.passingEnabled,
        fillBots: Boolean = _ui.value.fillWithBots,
        heartsBreak: Boolean = _ui.value.heartsMustBreak,
    ) {
        val code = _ui.value.roomCode ?: return
        if (!_ui.value.isHost) return
        _ui.update { it.copy(passingEnabled = passing, fillWithBots = fillBots, heartsMustBreak = heartsBreak) }
        roomScope?.launch {
            runCatching { repo?.saveSettings(code, passing, fillBots, heartsBreak) }
                .onFailure { e -> _ui.update { it.copy(error = e.friendlyMessage()) } }
        }
    }

    /**
     * Host only: everyone in the room plays, seated in room-seat order starting with the
     * host. Bots join only if the host switched them on, to bring the table up to 4.
     */
    fun startGame() {
        val r = room ?: return
        val ui = _ui.value
        if (!ui.canStart) return
        val humans = r.seats.keys.sorted()
        val bots = if (ui.fillWithBots) (PLAYER_COUNT - humans.size).coerceAtLeast(0) else 0
        val order = humans + List(bots) { Room.BOT_SEAT }
        val game = HeartsEngine.newGame(
            playerCount = order.size, passingEnabled = ui.passingEnabled, heartsMustBreak = ui.heartsMustBreak,
        )
        roomScope?.launch {
            try {
                repo?.startGame(r.code, order, GameCodec.encode(game))
                startRunner(r.copy(order = order), game)
            } catch (e: Exception) {
                _ui.update { it.copy(error = e.friendlyMessage()) }
            }
        }
    }

    fun leaveRoom() {
        val code = _ui.value.roomCode ?: return
        val seat = _ui.value.mySeat
        val isHost = _ui.value.isHost
        closeRoomSession()
        _ui.update { it.copy(roomCode = null, game = null, seats = emptyList(), status = RoomStatus.LOBBY) }
        viewModelScope.launch { runCatching { repo?.leave(code, seat, isHost) } }
    }

    // ---- Game ----

    fun togglePassCard(card: Card) = updateGame { it.withPassToggled(card) }

    fun confirmPass() {
        val game = _ui.value.game ?: return
        if (!game.game.needsPass(HUMAN_SEAT) || game.selectedForPass.size != Rules.PASS_COUNT || game.awaitingHost) return
        val cards = game.selectedForPass.toList()
        if (_ui.value.isHost) {
            updateGame { it.copy(selectedForPass = emptySet()) }
            runner?.pass(0, cards)
        } else {
            sendGuestMove(Move.Kind.PASS, cards)
        }
    }

    /**
     * On your turn the card lands on the table straight away and is sent in the
     * background; before your turn it is queued and played as soon as your turn comes.
     */
    fun playCard(card: Card) {
        val game = _ui.value.game ?: return
        val (next, toPlay) = game.tapCard(card)
        updateGame { next }
        if (toPlay == null) return
        if (_ui.value.isHost) runner?.play(0, toPlay) else sendGuestPlay(toPlay)
    }

    /** Claim the rest of the round (see [GameState.canClaim]). */
    fun claim() {
        val game = _ui.value.game ?: return
        if (!game.canClaim) return
        updateGame { it.copy(queuedCard = null) }
        if (_ui.value.isHost) {
            updateGame { it.copy(busy = true) }
            runner?.claim(0)
        } else {
            sendGuestMove(Move.Kind.CLAIM, emptyList())
        }
    }

    private fun playQueuedIfReady() {
        _ui.value.game?.queuedReadyToPlay?.let(::playCard)
    }

    /** Shows an emoji over your seat on every phone in the room. */
    fun react(emoji: String) {
        val code = _ui.value.roomCode ?: return
        val ui = _ui.value
        if (ui.game == null || !isReactionCode(emoji)) return
        if (ui.isHost) {
            val id = "h${System.currentTimeMillis()}"
            seenReactions += id
            showReaction(Reaction(id, HUMAN_SEAT, emoji))
            relayReaction(code, RoomReaction(id, gameSeat = 0, emoji = emoji))
        } else {
            val uid = myUid ?: return
            roomScope?.launch {
                runCatching { repo?.sendMove(code, Move(uid, ui.mySeat, Move.Kind.REACT, emoji)) }
                    .getOrNull()?.let { seenReactions += it }
            }
            showReaction(Reaction("me${System.nanoTime()}", HUMAN_SEAT, emoji))
        }
    }

    private fun showReaction(r: Reaction) {
        updateGame { it.copy(reactions = it.reactions + r) }
        viewModelScope.launch {
            delay(reactionShowMs(r.emoji))
            updateGame { it.copy(reactions = it.reactions.filterNot { x -> x.id == r.id }) }
        }
    }

    /** Host: put a reaction in the room for everyone, then take it away again. */
    private fun relayReaction(code: String, reaction: RoomReaction) {
        roomScope?.launch {
            runCatching { repo?.publishReaction(code, reaction) }
            delay(reactionShowMs(reaction.emoji))
            runCatching { repo?.removeReaction(code, reaction.id) }
        }
    }

    fun requestMoon(dealId: String) {
        val ui = _ui.value
        if (ui.game?.game?.dealId != dealId) return
        if (ui.isHost) {
            runner?.requestMoon(0, dealId)
            return
        }
        val code = ui.roomCode ?: return
        val move = Move(myUid ?: return, ui.mySeat, Move.Kind.MOON, dealId)
        roomScope?.launch {
            runCatching { repo?.sendMove(code, move) }
                .onFailure { e -> _ui.update { it.copy(error = e.friendlyMessage()) } }
        }
    }

    fun nextHand() {
        if (_ui.value.isHost) runner?.nextHand()
    }

    /** Host only: same players and seats, scores back to zero. [passing] can change between games. */
    fun newGame(passing: Boolean = _ui.value.passingEnabled, heartsBreak: Boolean = _ui.value.heartsMustBreak) {
        val r = room ?: return
        val order = r.order ?: return
        if (!_ui.value.isHost) return
        if (passing != _ui.value.passingEnabled || heartsBreak != _ui.value.heartsMustBreak) {
            saveSettings(passing = passing, heartsBreak = heartsBreak)
        }
        startRunner(
            r, HeartsEngine.newGame(playerCount = order.size, passingEnabled = passing, heartsMustBreak = heartsBreak),
        )
    }

    // ---- Internals ----

    private fun savedName(): String {
        val name = _ui.value.name.trim().ifEmpty { "Player" }
        prefs.edit().putString(KEY_NAME, name).apply()
        return name
    }

    private fun withNetwork(block: suspend (RoomRepository) -> Unit) {
        val repo = repo ?: return
        if (_ui.value.working) return
        _ui.update { it.copy(working = true, error = null) }
        viewModelScope.launch {
            try {
                block(repo)
            } catch (e: Exception) {
                _ui.update { it.copy(error = e.friendlyMessage()) }
            } finally {
                _ui.update { it.copy(working = false) }
            }
        }
    }

    private suspend fun enterRoom(code: String, seat: Int, isHost: Boolean) {
        val repo = repo ?: return
        closeRoomSession()
        myUid = repo.signIn()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        roomScope = scope
        _ui.update {
            it.copy(
                fromInvite = false,
                roomCode = code,
                mySeat = seat,
                isHost = isHost,
                status = RoomStatus.LOBBY,
                game = null,
                inviteLink = RoomRepository.inviteBaseUrl(getApplication())?.let { base -> "$base/join/$code" },
            )
        }

        scope.launch {
            repo.observeRoom(code)
                .catch { e -> _ui.update { it.copy(error = e.friendlyMessage()) } }
                .collect { onRoom(it) }
        }
        if (isHost) {
            scope.launch {
                repo.observeMoves(code)
                    .catch { e -> _ui.update { it.copy(error = e.friendlyMessage()) } }
                    .collect { (key, move) -> onGuestMove(code, key, move) }
            }
        } else {
            scope.launch { for (state in guestStates) showGuestState(state) }
        }
    }

    private fun onRoom(updated: Room?) {
        if (updated == null) {
            // The host closed the room (or it was deleted).
            val wasHost = _ui.value.isHost
            closeRoomSession()
            _ui.update {
                it.copy(
                    roomCode = null, game = null, seats = emptyList(), status = RoomStatus.LOBBY,
                    error = if (wasHost) null else "The host closed the room.",
                )
            }
            return
        }
        room = updated
        val mySeat = _ui.value.mySeat
        updated.order?.indexOf(mySeat)?.takeIf { it >= 0 }?.let { myGameSeat = it }
        _ui.update {
            it.copy(
                status = updated.status,
                seats = updated.seats.toSortedMap().map { (seat, info) ->
                    LobbySeat(seat, info.name, isYou = seat == mySeat)
                },
                passingEnabled = updated.passingEnabled,
                fillWithBots = updated.fillWithBots,
                heartsMustBreak = updated.heartsMustBreak,
            )
        }
        showNewReactions(updated)

        val repo = repo ?: return
        val code = updated.code
        if (_ui.value.isHost) {
            // Host came back after closing the app mid-game: pick up from the saved state.
            if (runner == null && updated.status == RoomStatus.PLAYING) {
                updated.stateJson?.let { json -> runCatching { GameCodec.decode(json) }.getOrNull() }
                    ?.let { startRunner(updated, it) }
            }
            return
        }

        if (updated.status == RoomStatus.PLAYING && !seatKept) {
            seatKept = true
            roomScope?.launch { runCatching { repo.keepSeatOnDisconnect(code, mySeat) } }
        }
        val json = updated.stateJson
        if (json != null && json != lastStateJson) {
            lastStateJson = json
            runCatching { GameCodec.decode(json) }.getOrNull()?.let { guestStates.trySend(it) }
        }
    }

    /** Emojis that appeared in the room since we last looked (ones already there on arrival are skipped). */
    private fun showNewReactions(r: Room) {
        val fresh = r.reactions.filter { it.id !in seenReactions }
        seenReactions += fresh.map { it.id }
        if (!reactionsPrimed) {
            reactionsPrimed = true
            return
        }
        val n = r.order?.size ?: return
        for (x in fresh) {
            if (x.gameSeat !in 0 until n || !isReactionCode(x.emoji)) continue
            showReaction(Reaction(x.id, (x.gameSeat - myGameSeat + n) % n, x.emoji))
        }
    }

    /** Host: (re)start the authoritative game. Game seats marked as bots are played here. */
    private fun startRunner(r: Room, game: GameState) {
        val scope = roomScope ?: return
        val order = r.order ?: return
        room = r
        val names = displayNames(r, myGameSeat = 0)
        // One runner per room session: a new game reuses it, so no stale bot loop can interfere.
        val active = runner ?: run {
            val bots = order.indices.filter { order[it] == Room.BOT_SEAT }.associateWith { SimpleBot("Bot") }
            GameRunner(scope, bots, turnTimeoutMs = GameRunner.TURN_TIMEOUT_MS) { snap ->
                onHostSnapshot(r.code, snap, names)
            }.also { runner = it }
        }
        _ui.update { it.copy(game = GameUiState(game, names, isInControl = true, turnSeconds = GameRunner.TURN_SECONDS)) }
        active.start(game)
    }

    private fun onHostSnapshot(code: String, snap: TableSnapshot, names: List<String>) {
        _ui.update { ui ->
            val previous = ui.game
            ui.copy(
                game = (previous ?: GameUiState(snap.game, names)).copy(
                    game = snap.game, tableTrick = snap.tableTrick, busy = snap.busy, playerNames = names,
                    isInControl = true, turnSeconds = GameRunner.TURN_SECONDS,
                ).settled()
            )
        }
        playQueuedIfReady()
        if (snap.game != lastPublished) {
            lastPublished = snap.game
            val json = GameCodec.encode(snap.game)
            roomScope?.launch {
                runCatching { repo?.publishState(code, json, RoomStatus.PLAYING) }
                    .onFailure { e -> _ui.update { it.copy(error = e.friendlyMessage()) } }
            }
        }
    }

    /** Host: apply a guest's move if it really comes from the player in that seat. */
    private suspend fun onGuestMove(code: String, key: String, move: Move) {
        val r = room
        val runner = runner
        val legitimate = r != null && move.seat != 0 && r.seats[move.seat]?.uid == move.uid
        // Moves name the room seat (so the database rules can check it); the game uses its own seats.
        val gameSeat = r?.order?.indexOf(move.seat) ?: -1
        if (legitimate && gameSeat > 0) {
            when (move.kind) {
                Move.Kind.MOON -> runner?.requestMoon(gameSeat, move.cards)
                Move.Kind.CLAIM -> runner?.claim(gameSeat)
                Move.Kind.REACT -> if (isReactionCode(move.cards)) {
                    relayReaction(code, RoomReaction(key, gameSeat, move.cards))
                }
                Move.Kind.PASS, Move.Kind.PLAY -> {
                    val cards = runCatching { move.cards.split(",").map(Card::of) }.getOrNull()
                    if (move.kind == Move.Kind.PASS) cards?.let { runner?.pass(gameSeat, it) }
                    else cards?.singleOrNull()?.let { runner?.play(gameSeat, it) }
                }
            }
        }
        runCatching { repo?.consumeMove(code, key) }
    }

    /** Guest: the card is already on our table; send it and wait for the host's state. */
    private fun sendGuestPlay(card: Card) {
        val code = _ui.value.roomCode ?: return
        val uid = myUid ?: return
        val move = Move(uid, _ui.value.mySeat, Move.Kind.PLAY, card.code)
        roomScope?.launch {
            val sent = runCatching { repo?.sendMove(code, move) }
            if (sent.isFailure) _ui.update { it.copy(error = sent.exceptionOrNull()?.friendlyMessage()) }
            // If the host never takes it (a lost connection, or the clock already played
            // for us), put the card back in our hand so we can try again.
            if (sent.isSuccess) delay(AWAIT_TIMEOUT_MS)
            updateGame { if (it.pendingPlay == card) it.copy(pendingPlay = null) else it }
        }
    }

    private fun sendGuestMove(kind: Move.Kind, cards: List<Card>) {
        val code = _ui.value.roomCode ?: return
        val uid = myUid ?: return
        // A claim carries no cards; "-" keeps the field non-empty for the database rules.
        val move = Move(uid, _ui.value.mySeat, kind, cards.joinToString(",") { it.code }.ifEmpty { "-" })
        updateGame { it.copy(awaitingHost = true) }
        roomScope?.launch {
            runCatching { repo?.sendMove(code, move) }.onFailure { e ->
                updateGame { it.copy(awaitingHost = false) }
                _ui.update { it.copy(error = e.friendlyMessage()) }
            }
            // If the host never answers (e.g. the move was stale), let the player try again.
            delay(AWAIT_TIMEOUT_MS)
            updateGame { it.copy(awaitingHost = false) }
        }
    }

    /** Guest: draw a state from the host, pausing on finished tricks like the host does. */
    private suspend fun showGuestState(state: GameState) {
        val r = room ?: return
        val seat = myGameSeat
        val rotated = state.rotatedFor(seat)
        val names = displayNames(r, seat)
        val previous = shownGame
        shownGame = state
        val trickJustFinished = previous != null && state.handNumber == previous.handNumber &&
            state.tricksPlayed > previous.tricksPlayed && state.lastTrick != null

        fun apply(tableTrickFinished: Boolean, busy: Boolean) {
            _ui.update { ui ->
                val old = ui.game
                val selection = if (rotated.needsPass(HUMAN_SEAT)) old?.selectedForPass.orEmpty() else emptySet()
                ui.copy(
                    game = GameUiState(
                        game = rotated,
                        playerNames = names,
                        selectedForPass = selection,
                        tableTrick = if (tableTrickFinished) rotated.lastTrick!! else rotated.currentTrick,
                        busy = busy,
                        isInControl = false,
                        awaitingHost = false,
                        pendingPlay = old?.pendingPlay,
                        queuedCard = old?.queuedCard,
                        turnSeconds = GameRunner.TURN_SECONDS,
                        reactions = old?.reactions.orEmpty(),
                    ).settled()
                )
            }
            playQueuedIfReady()
        }

        val claimJustMade = state.claim != null && previous?.claim == null
        if (claimJustMade) {
            // Show the claimer's cards like the host does; the next round follows.
            apply(tableTrickFinished = false, busy = true)
            delay(GameRunner.CLAIM_REVEAL_MS)
            if (state.phase == Phase.GAME_OVER) apply(tableTrickFinished = false, busy = false)
            return
        }
        if (trickJustFinished) {
            apply(tableTrickFinished = true, busy = true)
            delay(GameRunner.TRICK_PAUSE_MS)
        }
        apply(tableTrickFinished = false, busy = false)
    }

    /** Names in screen order for someone in game seat [myGameSeat]: you, then clockwise from your left. */
    private fun displayNames(r: Room, myGameSeat: Int): List<String> {
        val order = r.order ?: r.seats.keys.sorted()
        val n = order.size
        var botNumber = 0
        val byGameSeat = order.map { roomSeat ->
            if (roomSeat == Room.BOT_SEAT) "Bot ${++botNumber}" else r.seats[roomSeat]?.name ?: "Player"
        }
        return List(n) { i ->
            val gameSeat = (i + myGameSeat) % n
            if (gameSeat == myGameSeat) "You" else byGameSeat[gameSeat]
        }
    }

    private fun updateGame(transform: (GameUiState) -> GameUiState) =
        _ui.update { ui -> ui.game?.let { ui.copy(game = transform(it)) } ?: ui }

    private fun closeRoomSession() {
        roomScope?.cancel()
        roomScope = null
        runner = null
        room = null
        lastPublished = null
        lastStateJson = null
        shownGame = null
        seatKept = false
        myGameSeat = 0
        seenReactions.clear()
        reactionsPrimed = false
        while (guestStates.tryReceive().isSuccess) Unit
    }

    override fun onCleared() {
        roomScope?.cancel()
    }

    private fun Throwable.friendlyMessage(): String =
        (this as? RoomException)?.message ?: "Something went wrong: ${message ?: javaClass.simpleName}"

    companion object {
        private const val KEY_NAME = "playerName"
        /** Shared with the home screen's rule switch. */
        const val KEY_HEARTS_BREAK = "heartsMustBreak"
        private const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
