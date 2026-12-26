package com.chesstutor.app.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Holds engine searches back while the app is out of sight, so it does not drain the battery or
 * heat the phone. A search already running finishes (seconds at most); the next one waits until
 * the player comes back. Nothing is cancelled, so a game review carries on where it was.
 */
class ForegroundGate {
    private val open = MutableStateFlow(true)
    private var screens = 0

    /**
     * Called as each screen of the app starts and stops. They are counted: when one replaces
     * another, the new one starts before the old one stops, and that must not close the gate.
     */
    @Synchronized
    fun setVisible(visible: Boolean) {
        screens = if (visible) screens + 1 else (screens - 1).coerceAtLeast(0)
        open.value = screens > 0
    }

    /** Returns at once while the app is visible, otherwise when it next is. */
    suspend fun await() {
        open.first { it }
    }
}
