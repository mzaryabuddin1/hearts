package com.example.hearts.game

import kotlinx.serialization.json.Json

/** Turns a [GameState] into text and back, for sending it to other players online. */
object GameCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(state: GameState): String = json.encodeToString(GameState.serializer(), state)

    fun decode(text: String): GameState = json.decodeFromString(GameState.serializer(), text)
}
