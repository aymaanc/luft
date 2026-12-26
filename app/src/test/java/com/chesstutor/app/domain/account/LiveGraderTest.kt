package com.chesstutor.app.domain.account

import com.chesstutor.app.core.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveGraderTest {

    private val moves = listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")
    private val positions = GameReviewer.positions(Position.STARTING_FEN, moves)
    private val evals = listOf(
        PlyEval(0, 30, null, "e2e4"), PlyEval(1, 25, null, "e7e5"), PlyEval(2, 30, null, "g1f3"), PlyEval(3, -20, null, "b8c6"),
        PlyEval(4, -20, null, "g1f3"), PlyEval(5, -10, null, "g7g6"), PlyEval(6, null, 1, "h5f7"),
        GameReviewer.terminalEval(7, positions.last())!!,
    )

    @Test
    fun liveGradesMatchTheReviewGivenTheSameEvaluations() {
        val review = GameReviewer.review(Position.STARTING_FEN, moves, evals, bookPlies = 2)
        val live = LiveGrader()
        live.put(0, evals[0])
        for (ply in 1..moves.size) {
            live.put(ply, evals[ply])
            assertEquals("ply $ply", review.move(ply)!!.quality, live.grade(ply, positions.take(ply + 1), moves.take(ply), bookPlies = 2))
        }
        assertEquals(MoveQuality.BLUNDER, live.all()[6])
        assertEquals(moves.size, live.all().size)
    }

    @Test
    fun aMoveWithoutBothSearchesHasNoGrade() {
        val live = LiveGrader()
        live.put(1, evals[1])
        assertNull(live.grade(1, positions, moves, 0))
        assertNull(live.grade(2, positions, moves, 0))
        assertNull(live.grade(0, positions, moves, 0))
        assertTrue(live.all().isEmpty())
    }

    @Test
    fun aTakebackForgetsTheMovesAfterIt() {
        val live = LiveGrader()
        evals.take(5).forEach { live.put(it.ply, it) }
        (1..4).forEach { live.grade(it, positions, moves, 0) }
        live.dropAfter(2)
        assertEquals(setOf(1, 2), live.all().keys)
        assertTrue(live.has(2))
        assertNull(live.eval(3))
    }
}
