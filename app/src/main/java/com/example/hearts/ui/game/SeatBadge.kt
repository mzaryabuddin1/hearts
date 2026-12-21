package com.example.hearts.ui.game

/**
 * A badge shown beside a player's name: 🔥 for someone still on 0 points while others have
 * collected some, 👑 for whoever has the fewest points (and so is winning) once everyone is
 * not level. Ties share the badge. Nothing is shown while all scores are equal.
 */
fun seatBadge(scores: List<Int>, seat: Int): String? {
    val low = scores.min()
    if (low == scores.max() || scores[seat] != low) return null
    return if (low == 0) "🔥" else "👑"
}
