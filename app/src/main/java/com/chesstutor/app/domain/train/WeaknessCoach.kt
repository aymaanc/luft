package com.chesstutor.app.domain.train

import com.chesstutor.app.domain.account.GameReview
import com.chesstutor.app.domain.account.GameSummary
import com.chesstutor.app.domain.account.MistakeCause
import com.chesstutor.app.domain.account.MistakeCauses
import com.chesstutor.app.domain.account.MoveQuality
import com.chesstutor.app.domain.account.PlyEval

/** One of the player's own costly moves with a known cause, and the position it was played from. */
data class OwnMistake(
    val gameId: String,
    val opponent: String,
    val dateMillis: Long,
    val ply: Int,
    val cause: MistakeCause,
    val fen: String,
    /** "14. Nxe5": what was played, and what the engine preferred. */
    val played: String,
    val better: String?,
    val bestUci: String,
    /** The position before the opponent's last move, and that move, to lead into a puzzle; null at the start. */
    val leadInFen: String?,
    val leadInUci: String?,
    /** Winning chances given away, 0 to 100. */
    val loss: Double,
)

/** Whether a weakness shows up less or more often in the newer half of the games. */
enum class WeaknessTrend(val label: String) { BETTER("Happening less"), STEADY("About the same"), WORSE("Happening more") }

/** A cause that comes back in the player's games: [times] in [games] of them. */
data class Weakness(
    val cause: MistakeCause,
    val times: Int,
    val games: Int,
    /** Null until there are enough games to compare. */
    val trend: WeaknessTrend?,
    /** The costliest first. */
    val examples: List<OwnMistake>,
)

/** The player's top weaknesses, or how many more reviewed games the coach needs first. */
data class WeaknessReport(val reviewed: Int = 0, val weaknesses: List<Weakness> = emptyList()) {
    val gamesNeeded: Int get() = (WeaknessCoach.MIN_GAMES - reviewed).coerceAtLeast(0)
}

/**
 * Finds what costs the player most across their reviewed games. Says nothing from a handful of
 * games, nothing about a slip seen in one game only, and leaves out errors whose cause is not
 * clear: a short true list helps more than a long guessed one.
 */
object WeaknessCoach {
    const val MIN_GAMES = 5
    const val MIN_GAMES_WITH = 2
    const val TOP = 3

    /** Only the newest games count, so old habits drop off the list. */
    const val WINDOW = 40

    /** A trend compares two halves of at least five games, over at least four slips. */
    const val MIN_TREND_GAMES = 10
    const val MIN_TREND_TIMES = 4

    /** The player's mistakes in one reviewed game, with their causes. */
    fun mistakes(game: GameSummary, review: GameReview, evals: Map<Int, PlyEval>): List<OwnMistake> =
        review.moves.filter { it.mover == game.userColor && it.quality in COUNTED }.mapNotNull { move ->
            val reason = MistakeCauses.of(move, evals[move.ply - 1], evals[move.ply]) ?: return@mapNotNull null
            if (reason.cause == MistakeCause.UNCLEAR) return@mapNotNull null
            val previous = review.move(move.ply - 1)
            OwnMistake(
                gameId = game.id, opponent = game.opponent, dateMillis = game.dateMillis, ply = move.ply, cause = reason.cause,
                fen = move.fenBefore, played = "${move.numberLabel} ${move.san}", better = move.bestSan, bestUci = move.bestMove,
                leadInFen = previous?.fenBefore, leadInUci = previous?.uci, loss = move.loss,
            )
        }

    /** [reviewed] holds every reviewed game with its mistakes, in any order. */
    fun report(reviewed: Map<GameSummary, List<OwnMistake>>): WeaknessReport {
        val recent = reviewed.entries.sortedByDescending { it.key.dateMillis }.take(WINDOW)
        if (recent.size < MIN_GAMES) return WeaknessReport(recent.size)
        val newer = recent.take(recent.size / 2).mapTo(HashSet()) { it.key.id }
        val found = recent.flatMap { it.value }.groupBy { it.cause }.mapNotNull { (cause, slips) ->
            val games = slips.distinctBy { it.gameId }.size
            if (games < MIN_GAMES_WITH) return@mapNotNull null
            Weakness(cause, slips.size, games, trend(slips, newer, recent.size), slips.sortedByDescending { it.loss })
        }
        // What costs most comes first, not only what happens most.
        return WeaknessReport(recent.size, found.sortedByDescending { w -> w.examples.sumOf { it.loss } }.take(TOP))
    }

    private fun trend(slips: List<OwnMistake>, newer: Set<String>, games: Int): WeaknessTrend? {
        if (games < MIN_TREND_GAMES || slips.size < MIN_TREND_TIMES) return null
        val now = slips.count { it.gameId in newer }.toDouble() / newer.size
        val before = slips.count { it.gameId !in newer }.toDouble() / (games - newer.size)
        return when {
            now <= before * 0.6 -> WeaknessTrend.BETTER
            now >= before * 1.6 -> WeaknessTrend.WORSE
            else -> WeaknessTrend.STEADY
        }
    }

    /** The puzzle themes that train [cause]. */
    fun themes(cause: MistakeCause): List<String> = when (cause) {
        MistakeCause.MISSED_MATE -> listOf("mateIn1", "mateIn2", "mateIn3")
        MistakeCause.ALLOWED_MATE -> listOf("backRankMate", "exposedKing", "defensiveMove")
        MistakeCause.HUNG_PIECE -> listOf("hangingPiece", "trappedPiece", "defensiveMove")
        MistakeCause.ALLOWED_FORK -> listOf("fork")
        MistakeCause.MISSED_CAPTURE -> listOf("hangingPiece", "capturingDefender")
        MistakeCause.ENDGAME_SLIP -> listOf("pawnEndgame", "rookEndgame")
        MistakeCause.UNCLEAR -> emptyList()
    }

    private val COUNTED = setOf(MoveQuality.MISS, MoveQuality.MISTAKE, MoveQuality.BLUNDER)
}
