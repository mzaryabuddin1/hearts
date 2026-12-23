package com.example.hearts.ui.game

/** Left and right halves of the round label. An idle gap starts a fresh attempt. */
class MoonSequence {
    private val pattern = "L" + "RR" + "LLL" + "RRRR"
    private var taps = ""
    private var last = 0L

    fun tap(left: Boolean, nowMs: Long): Boolean {
        if (nowMs - last > 900) taps = ""
        last = nowMs
        taps = (taps + if (left) "L" else "R").takeLast(pattern.length)
        if (taps != pattern) return false
        taps = ""
        return true
    }
}
