package com.chesstutor.app.domain.puzzle

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

/** Where a puzzle was played (plan section 6.3.2). Stored by name, so never rename one. */
enum class PuzzleMode { PRACTISE, RUSH, DAILY, THEME, CUSTOM, REVIEW }

/** A finished puzzle, ready to be saved. */
data class AttemptRecord(
    val puzzle: Puzzle,
    val outcome: PuzzleOutcome,
    val mode: PuzzleMode,
    val elapsedMs: Long,
    val finishedAt: Long,
)

/** What saving an attempt changed. */
data class AttemptResult(val progress: PuzzleProgress, val ratingDelta: Int)

/** The numbers on the Puzzles home strip (plan section 6.3.1). */
data class PuzzleStats(
    val rating: Int = 1000,
    val cleanStreak: Int = 0,
    val bestStreak: Int = 0,
    val solved: Int = 0,
    /** A puzzle was solved today, so the day streak is safe until midnight. */
    val solvedToday: Boolean = false,
)

/** Pure bookkeeping shared by every [PuzzleRepository], so the rules are tested once. */
object PuzzleBookkeeping {
    fun afterAttempt(progress: PuzzleProgress, record: AttemptRecord): AttemptResult {
        val next = progress.afterFinish(record.puzzle, record.outcome)
        return AttemptResult(next, next.rating - progress.rating)
    }
}

/**
 * Puzzle history (plan section 7.4): attempts and rating. The app
 * stores it in Room; tests and previews use [InMemoryPuzzleRepository].
 */
interface PuzzleRepository {
    /** Rating, counters and every puzzle seen so far. */
    suspend fun loadProgress(seedRating: Int): PuzzleProgress

    suspend fun recordAttempt(record: AttemptRecord): AttemptResult

    /**
     * Starts the puzzle rating at [rating], from the player's answer to "Where should we start?".
     * Does nothing once a puzzle has been played: the rating is then their own.
     */
    suspend fun startAt(rating: Int)

    fun stats(today: () -> LocalDate = { LocalDate.now() }): Flow<PuzzleStats>

    /** "I found another move that works" (plan section 6.3.5), saved on the phone. */
    suspend fun reportAnotherMove(puzzleId: String, fen: String, moveUci: String, note: String, at: Long)

    /** Puzzles to practise again: the latest attempt was not clean. Most recent first. */
    suspend fun mistakePuzzleIds(limit: Int = 100): List<String>

    /** Every finished puzzle, oldest first, for the Training page (rating history, themes). */
    fun history(): Flow<List<PuzzleHistoryEntry>> = flowOf(emptyList())

    /** Every "another move works" report, oldest first, for the player to share (Settings > Your data). */
    suspend fun savedReports(): List<PuzzleReport> = emptyList()

    /** Forgets the reports once shared. */
    suspend fun clearReports() {}
}

/** One "I found another move that works" report (plan section 6.3.5). */
data class PuzzleReport(val puzzleId: String, val fen: String, val moveUci: String, val note: String, val createdAt: Long)

/** One finished puzzle as the Training page sees it. */
data class PuzzleHistoryEntry(
    val puzzleId: String,
    val solved: Boolean,
    val clean: Boolean,
    val ratingAfter: Int,
    val finishedAt: Long,
)
