package com.chesstutor.app.domain.account

import com.chesstutor.app.core.Position

/**
 * Grades moves while a game is still going (live icons). It keeps the engine's view of each
 * position by ply and judges the newest moves with [GameReviewer], so a live grade follows the
 * same rules as the review afterwards. Its searches are shorter than the review's, so the
 * review can still change a grade. Pure, so it is unit tested.
 */
class LiveGrader {
    private val evals = HashMap<Int, PlyEval>()
    private val judged = sortedMapOf<Int, ReviewedMove>()

    fun has(ply: Int): Boolean = ply in evals

    fun eval(ply: Int): PlyEval? = evals[ply]

    fun put(ply: Int, eval: PlyEval) {
        evals[ply] = eval.copy(ply = ply)
    }

    /** Forgets everything after [ply]: those moves were taken back. */
    fun dropAfter(ply: Int) {
        evals.keys.removeAll { it > ply }
        judged.keys.removeAll { it > ply }
    }

    /**
     * Grades the move that led to [ply], given every position of the game so far ([positions],
     * the start first) and its [moves]. Null when either side of the move has not been searched.
     */
    fun grade(ply: Int, positions: List<Position>, moves: List<String>, bookPlies: Int): MoveQuality? {
        if (ply < 1 || ply > moves.size || ply >= positions.size) return null
        if (!has(ply) || !has(ply - 1)) return null
        // The move before it too, when known: a "miss" depends on what the opponent just did.
        val from = if (ply >= 2 && has(ply - 2)) ply - 2 else ply - 1
        val review = GameReviewer.review(
            startFen = positions[from].toFen(),
            moves = moves.subList(from, ply),
            evals = (from..ply).map { evals.getValue(it).copy(ply = it - from) },
            bookPlies = (bookPlies - from).coerceAtLeast(0),
        )
        val move = review.moves.lastOrNull()?.takeIf { it.ply == ply - from } ?: return null
        judged[ply] = move.copy(ply = ply)
        return move.quality
    }

    /** Every grade so far, by ply. */
    fun all(): Map<Int, MoveQuality> = judged.mapValues { it.value.quality }

    /** The judged moves themselves, by ply, to explain them. */
    fun moves(): Map<Int, ReviewedMove> = judged.toMap()
}
