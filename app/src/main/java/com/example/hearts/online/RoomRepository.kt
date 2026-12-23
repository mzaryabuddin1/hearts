package com.example.hearts.online

import android.content.Context
import com.example.hearts.game.MAX_PLAYERS
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random

/** Shown to the player as-is. */
class RoomException(message: String) : Exception(message)

data class SeatInfo(val uid: String, val name: String)

enum class RoomStatus { LOBBY, PLAYING }

data class Room(
    val code: String,
    val hostUid: String,
    val status: RoomStatus,
    /** Room seat (0..5) to whoever sits there. Seat 0 is the host. */
    val seats: Map<Int, SeatInfo>,
    /** The host's latest game state, encoded with GameCodec. */
    val stateJson: String?,
    /** Host setting: pass 3 cards before each hand. */
    val passingEnabled: Boolean = true,
    /** Host setting: bots fill the table up to 4 players. */
    val fillWithBots: Boolean = false,
    /** Host setting: hearts can't be led until broken. */
    val heartsMustBreak: Boolean = true,
    /** Emojis on screen right now, relayed by the host. */
    val reactions: List<RoomReaction> = emptyList(),
    /**
     * Fixed when the game starts: game seat i is played by room seat order[i], or by a bot
     * when the entry is [BOT_SEAT].
     */
    val order: List<Int>? = null,
) {
    companion object {
        const val BOT_SEAT = -1
    }
}

/** An emoji sent by the player in [gameSeat]. */
data class RoomReaction(val id: String, val gameSeat: Int, val emoji: String)

/**
 * A move sent by a guest to the host. [cards] holds card codes such as "QS,2H,10D", or
 * the emoji for a [Kind.REACT].
 */
data class Move(val uid: String, val seat: Int, val kind: Kind, val cards: String) {
    enum class Kind { PASS, PLAY, REACT, CLAIM, MOON }
}

object RoomCodes {
    /** No 0/O, 1/I/L, so codes are easy to read out loud. */
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    fun random(random: Random = Random.Default): String =
        String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] })

    /** Upper-cases and strips anything that can't be part of a code. */
    fun normalize(input: String): String =
        input.uppercase().filter { it in ALPHABET }.take(LENGTH)
}

/**
 * Rooms live in Firebase Realtime Database under /rooms/{code}:
 *
 *     hostUid, status ("lobby" | "playing"), createdAt
 *     settings     -> { passing, fillBots, heartsBreak }   chosen by the host in the lobby
 *     reactions/{id} -> { seat, emoji }   emojis on screen, written by the host, removed after a moment
 *     order        -> "0,1,3,-1": which room seat plays each game seat (-1 = bot)
 *     seats/s0..s5 -> { uid, name }     seat 0 is always the host
 *     state        -> GameCodec JSON, written only by the host
 *     moves/{id}   -> { uid, seat, kind, cards }, written by guests, consumed by the host
 *
 * The host's phone runs the game; guests only send moves and draw the state.
 */
class RoomRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val rooms: DatabaseReference = FirebaseDatabase.getInstance().reference.child("rooms"),
) {
    companion object {
        /** False until app/google-services.json from a Firebase project is added. */
        fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

        /** Base of the shareable invite link, e.g. https://my-project.web.app */
        fun inviteBaseUrl(context: Context): String? =
            FirebaseApp.getApps(context).firstOrNull()?.options?.projectId?.let { "https://$it.web.app" }
    }

    private fun room(code: String) = rooms.child(code)
    private fun seatRef(code: String, seat: Int) = room(code).child("seats").child("s$seat")

    suspend fun signIn(): String =
        auth.currentUser?.uid ?: auth.signInAnonymously().await().user?.uid
            ?: throw RoomException("Couldn't sign in. Check your internet connection.")

    /** Creates a room with a fresh, unused code and puts you in seat 0 as host. */
    suspend fun createRoom(name: String, heartsMustBreak: Boolean): String {
        val uid = signIn()
        repeat(20) {
            val code = RoomCodes.random()
            val created = transact(room(code)) { data ->
                if (data.value != null) return@transact false // code taken: try another
                data.value = mapOf(
                    "hostUid" to uid,
                    "status" to "lobby",
                    "createdAt" to System.currentTimeMillis(),
                    "seats" to mapOf("s0" to mapOf("uid" to uid, "name" to name)),
                    "settings" to mapOf("passing" to true, "fillBots" to false, "heartsBreak" to heartsMustBreak),
                )
                true
            }
            if (created) return code
        }
        throw RoomException("Couldn't create a room. Please try again.")
    }

    /** Takes the first free seat, or returns your old seat if you were already in this room. */
    suspend fun joinRoom(code: String, name: String): Int {
        val uid = signIn()
        val snapshot = room(code).get().await()
        if (!snapshot.exists()) throw RoomException("No room with code $code.")
        val existing = parseRoom(code, snapshot)
        existing.seats.entries.firstOrNull { it.value.uid == uid }?.let { return it.key }
        if (existing.status != RoomStatus.LOBBY) throw RoomException("That game has already started.")

        for (seat in 1 until MAX_PLAYERS) {
            val taken = transact(seatRef(code, seat)) { data ->
                when (val current = data.child("uid").value) {
                    null -> { data.value = mapOf("uid" to uid, "name" to name); true }
                    else -> current == uid
                }
            }
            if (taken) {
                // While still in the lobby, closing the app frees the seat.
                seatRef(code, seat).onDisconnect().removeValue()
                return seat
            }
        }
        throw RoomException("That room is full.")
    }

    fun observeRoom(code: String): Flow<Room?> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(if (snapshot.exists()) parseRoom(code, snapshot) else null)
            }

            override fun onCancelled(error: DatabaseError) {
                close(RoomException("Lost connection to the room: ${error.message}"))
            }
        }
        val ref = room(code)
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /** Host only: every move guests send, in order. Remove each with [consumeMove]. */
    fun observeMoves(code: String): Flow<Pair<String, Move>> = callbackFlow {
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                parseMove(snapshot)?.let { trySend(snapshot.key!! to it) }
            }
            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                close(RoomException("Lost connection to the room: ${error.message}"))
            }
        }
        val ref = room(code).child("moves")
        ref.addChildEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun consumeMove(code: String, key: String) {
        room(code).child("moves").child(key).removeValue().await()
    }

    /** Returns the move's id. */
    suspend fun sendMove(code: String, move: Move): String {
        val ref = room(code).child("moves").push()
        ref.setValue(
            mapOf("uid" to move.uid, "seat" to "s${move.seat}", "kind" to move.kind.name, "cards" to move.cards)
        ).await()
        return ref.key!!
    }

    /** Host only: lobby switches. */
    suspend fun saveSettings(code: String, passingEnabled: Boolean, fillWithBots: Boolean, heartsMustBreak: Boolean) {
        room(code).child("settings").setValue(
            mapOf("passing" to passingEnabled, "fillBots" to fillWithBots, "heartsBreak" to heartsMustBreak)
        ).await()
    }

    /** Host only: shows an emoji to everyone. */
    suspend fun publishReaction(code: String, reaction: RoomReaction) {
        room(code).child("reactions").child(reaction.id)
            .setValue(mapOf("seat" to reaction.gameSeat, "emoji" to reaction.emoji)).await()
    }

    /** Host only. */
    suspend fun removeReaction(code: String, id: String) {
        room(code).child("reactions").child(id).removeValue().await()
    }

    /** Host only: fixes who plays which seat and publishes the first deal. */
    suspend fun startGame(code: String, order: List<Int>, stateJson: String) {
        room(code).updateChildren(
            mapOf("order" to order.joinToString(","), "state" to stateJson, "status" to "playing")
        ).await()
    }

    /** Host only. */
    suspend fun publishState(code: String, stateJson: String, status: RoomStatus) {
        room(code).updateChildren(mapOf("state" to stateJson, "status" to status.name.lowercase())).await()
    }

    /** Guests call this once the game starts, so a dropped connection keeps their seat. */
    suspend fun keepSeatOnDisconnect(code: String, seat: Int) {
        seatRef(code, seat).onDisconnect().cancel().await()
    }

    /** The host leaving closes the room for everyone; a guest leaving frees their seat. */
    suspend fun leave(code: String, seat: Int, isHost: Boolean) {
        if (isHost) room(code).removeValue().await()
        else {
            seatRef(code, seat).onDisconnect().cancel().await()
            seatRef(code, seat).removeValue().await()
        }
    }

    private fun parseRoom(code: String, snapshot: DataSnapshot): Room {
        val seats = (0 until MAX_PLAYERS).mapNotNull { seat ->
            val s = snapshot.child("seats").child("s$seat")
            val uid = s.child("uid").getValue(String::class.java) ?: return@mapNotNull null
            seat to SeatInfo(uid, s.child("name").getValue(String::class.java) ?: "Player")
        }.toMap()
        return Room(
            code = code,
            hostUid = snapshot.child("hostUid").getValue(String::class.java).orEmpty(),
            status = if (snapshot.child("status").getValue(String::class.java) == "playing") RoomStatus.PLAYING else RoomStatus.LOBBY,
            seats = seats,
            stateJson = snapshot.child("state").getValue(String::class.java),
            passingEnabled = snapshot.child("settings").child("passing").getValue(Boolean::class.java) ?: true,
            fillWithBots = snapshot.child("settings").child("fillBots").getValue(Boolean::class.java) ?: false,
            heartsMustBreak = snapshot.child("settings").child("heartsBreak").getValue(Boolean::class.java) ?: true,
            reactions = snapshot.child("reactions").children.mapNotNull { r ->
                val seat = r.child("seat").getValue(Long::class.java)?.toInt() ?: return@mapNotNull null
                val emoji = r.child("emoji").getValue(String::class.java) ?: return@mapNotNull null
                RoomReaction(r.key ?: return@mapNotNull null, seat, emoji)
            },
            order = snapshot.child("order").getValue(String::class.java)
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.isNotEmpty() },
        )
    }

    private fun parseMove(snapshot: DataSnapshot): Move? {
        val uid = snapshot.child("uid").getValue(String::class.java) ?: return null
        val seat = snapshot.child("seat").getValue(String::class.java)?.removePrefix("s")?.toIntOrNull() ?: return null
        val kind = runCatching { Move.Kind.valueOf(snapshot.child("kind").getValue(String::class.java)!!) }.getOrNull() ?: return null
        val cards = snapshot.child("cards").getValue(String::class.java) ?: return null
        return Move(uid, seat, kind, cards)
    }

    /** Runs a Realtime Database transaction; [update] returns false to abort. Returns whether it committed. */
    private suspend fun transact(ref: DatabaseReference, update: (MutableData) -> Boolean): Boolean =
        suspendCancellableCoroutine { cont ->
            ref.runTransaction(object : Transaction.Handler {
                override fun doTransaction(currentData: MutableData): Transaction.Result =
                    if (update(currentData)) Transaction.success(currentData) else Transaction.abort()

                override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) {
                    if (error != null) cont.resumeWithException(RoomException(friendly(error)))
                    else cont.resume(committed)
                }
            })
        }

    private fun friendly(error: DatabaseError): String = when (error.code) {
        DatabaseError.PERMISSION_DENIED -> "The server refused that. Are the database rules deployed?"
        DatabaseError.NETWORK_ERROR, DatabaseError.DISCONNECTED -> "No connection. Check your internet."
        else -> error.message
    }
}
