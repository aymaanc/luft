package com.chesstutor.app.domain.train

import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.domain.puzzle.Puzzle
import com.chesstutor.app.engine.EngineLine
import com.chesstutor.app.engine.EngineService
import com.chesstutor.app.engine.WinProbability
import kotlin.random.Random

/** A run that trains one weakness: pack puzzles with the player's own positions among them. */
object WeaknessPractice {
    const val COUNT = 10
    const val OWN = 3

    private const val LINES = 4
    private const val DEPTH = 14
    private const val MOVETIME_MS = 700

    /** A move this close to the best, in winning chances, is as good an answer. */
    private const val AS_GOOD = 5.0

    private const val OWN_PREFIX = "own_"

    fun isOwn(puzzle: Puzzle): Boolean = puzzle.id.startsWith(OWN_PREFIX)

    /**
     * [mistake]'s position as a puzzle, with every move that is as good as the best accepted.
     * Null when [lines] shows no clear answer, since most positions from real games have several
     * fine moves and a trainer that calls one of them wrong is worse than none.
     */
    fun puzzle(mistake: OwnMistake, lines: List<EngineLine>, rating: Int): Puzzle? {
        val fen = mistake.leadInFen ?: return null
        val lead = mistake.leadInUci ?: return null
        val side = if (mistake.fen.split(' ').getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
        val scored = lines.mapNotNull { line ->
            line.firstMove?.let { it to WinProbability.fromScore(line.centipawns.takeIf { line.mateInMoves == null }, line.mateInMoves).let { w -> if (side == PieceColor.WHITE) w else 100.0 - w } }
        }
        val best = scored.maxByOrNull { it.second } ?: return null
        val good = scored.filter { best.second - it.second <= AS_GOOD }
        if (good.size == scored.size && scored.size >= LINES) return null
        return Puzzle(
            id = "$OWN_PREFIX${mistake.gameId}_${mistake.ply}",
            fen = fen,
            moves = listOf(lead, best.first),
            rating = rating,
            primaryTheme = "",
            themes = emptySet(),
            alternatives = listOf(good.map { it.first }.toSet() - best.first),
        )
    }

    /** Up to [OWN] of [mistakes] that have a clear answer, checked with [engine]. */
    suspend fun ownPuzzles(mistakes: List<OwnMistake>, engine: EngineService, rating: Int, seed: Long): List<Puzzle> {
        val out = mutableListOf<Puzzle>()
        // A few spares, for the ones without a clear answer.
        for (mistake in mistakes.filter { it.leadInFen != null }.shuffled(Random(seed)).take(OWN * 2)) {
            if (out.size == OWN) break
            val lines = engine.analyseWithin(mistake.fen, LINES, DEPTH, MOVETIME_MS)
            puzzle(mistake, lines, rating)?.let { out += it }
        }
        return out
    }

    /** [own] scattered through [pack], never first, in no order the player could learn. */
    fun mix(pack: List<Puzzle>, own: List<Puzzle>, seed: Long): List<Puzzle> {
        val out = pack.take((COUNT - own.size).coerceAtLeast(0)).toMutableList()
        val random = Random(seed)
        own.forEach { out.add(if (out.isEmpty()) 0 else 1 + random.nextInt(out.size), it) }
        return out
    }
}
