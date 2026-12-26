package com.chesstutor.app.domain.puzzle

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Practise: mixed puzzles at the player's rating, never the same kind over and over. */
class PractiseSelectorTest {

    private fun puzzle(id: String, rating: Int, theme: String) =
        Puzzle(id, "8/8/8/8/8/8/8/K6k w - - 0 1", listOf("a1a2", "h1h2"), rating, theme, setOf(theme))

    /** Like the real pack at a low rating: two puzzles in three are mates. */
    private val pack = PuzzlePack(
        (400..2400 step 10).flatMap { r ->
            listOf("mateIn1", "mateIn2", "backRankMate", "mateIn1", "fork", "pin").mapIndexed { i, theme -> puzzle("p$r-$i", r, theme) }
        },
    )

    @Test
    fun puzzlesFollowTheRatingAsItMoves() {
        val mix = PractiseSelector(pack, avoid = emptySet(), seed = 1)
        listOf(450, 900, 1500, 1450).forEach { rating ->
            val got = mix.next(rating)!!
            assertTrue("${got.rating} for a player rated $rating", abs(got.rating - rating) <= 100)
        }
    }

    @Test
    fun theSameKindNeverComesTwiceInARow() {
        val mix = PractiseSelector(pack, avoid = emptySet(), seed = 2)
        val run = List(40) { mix.next(600)!! }
        assertEquals("no puzzle comes back", 40, run.map { it.id }.toSet().size)
        run.zipWithNext().forEach { (a, b) -> assertTrue("${a.primaryTheme} then ${b.primaryTheme}", a.primaryTheme != b.primaryTheme) }
        val mates = run.count { PuzzleGoal.of(it) == PuzzleGoal.CHECKMATE }
        assertTrue("mates are mixed with other puzzles: $mates of 40", mates in 5..25)
    }

    @Test
    fun seenPuzzlesComeBackOnlyWhenNothingElseIsLeft() {
        val small = PuzzlePack(listOf(puzzle("a", 600, "fork"), puzzle("b", 620, "pin")))
        val mix = PractiseSelector(small, avoid = setOf("a"), seed = 3)
        assertEquals("b", mix.next(600)?.id)
        assertEquals("a", mix.next(600)?.id)
        assertNull("the pack is used up", mix.next(600))
        assertNull(PractiseSelector(PuzzlePack.EMPTY, emptySet(), 4).next(600))
    }

    @Test
    fun anAttemptUpdatesTheRatingAndTheStreak() {
        val clean = PuzzleOutcome(solved = true, clean = true, mistakes = 0, hintsUsed = 0, revealed = false)
        fun gain(attempts: Int) = PuzzleBookkeeping.afterAttempt(
            PuzzleProgress(rating = 1200, streak = 2, attempts = attempts),
            AttemptRecord(puzzle("x", 1200, "fork"), clean, PuzzleMode.PRACTISE, elapsedMs = 10_000, finishedAt = 0),
        )
        assertEquals(3, gain(0).progress.streak)
        assertEquals("a new rating settles quickly", 32, gain(0).ratingDelta)
        assertEquals("then moves in the usual steps", 16, gain(20).ratingDelta)
    }
}
