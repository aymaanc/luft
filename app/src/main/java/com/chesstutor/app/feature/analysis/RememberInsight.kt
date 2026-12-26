package com.chesstutor.app.feature.analysis

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.domain.account.MoveInsight
import com.chesstutor.app.domain.account.MoveInsights
import com.chesstutor.app.domain.account.PlyEval
import com.chesstutor.app.domain.account.ReviewedMove
import com.chesstutor.app.engine.EngineService
import kotlinx.coroutines.delay

/**
 * What both engines say about [move], once they have been asked; null until then. Only the move on
 * the board is asked about, and only while [ready] (the engine is free) and the reader stays on it.
 */
@Composable
internal fun rememberInsight(engine: EngineService?, move: ReviewedMove?, before: PlyEval?, after: PlyEval?, player: PieceColor?, ready: Boolean): MoveInsight? {
    val known = remember(engine, player) { HashMap<Triple<ReviewedMove, PlyEval, PlyEval>, MoveInsight?>() }
    val insights = remember(engine) { engine?.let(::MoveInsights) }
    val key = if (move == null || before == null || after == null) null else Triple(move, before, after)
    var found by remember(key, known) { mutableStateOf(known[key]) }
    LaunchedEffect(key, ready, insights) {
        if (key == null || !ready || insights == null || key in known) return@LaunchedEffect
        delay(PAUSE_MS)
        found = insights.of(key.first, key.second, key.third, player).also { known[key] = it }
    }
    return found
}

/** Long enough that stepping quickly through a game does not start the engine for every move. */
private const val PAUSE_MS = 250L
