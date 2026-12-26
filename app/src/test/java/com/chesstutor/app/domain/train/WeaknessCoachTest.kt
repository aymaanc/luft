package com.chesstutor.app.domain.train

import com.chesstutor.app.data.model.GameRecord
import com.chesstutor.app.domain.account.GameLibrary
import com.chesstutor.app.domain.account.GameReviewer
import com.chesstutor.app.domain.account.GameSummary
import com.chesstutor.app.domain.account.MistakeCause
import com.chesstutor.app.domain.account.PlyEval
import com.chesstutor.app.domain.opening.OpeningTree
import com.chesstutor.app.domain.puzzle.Puzzle
import com.chesstutor.app.engine.EngineLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeaknessCoachTest {
    private fun game(n: Int, color: String = "white", moves: String = "e2e4 e7e5"): GameSummary = GameLibrary.summarise(
        GameRecord(
            id = "g$n", dateMillis = n.toLong(), botName = "Bot $n", botRating = 1200, result = "*", pgn = "*",
            moveCount = 2, userColor = color, finalFen = "", uciMoves = moves,
        ),
        OpeningTree.EMPTY,
    )

    private fun slip(game: GameSummary, cause: MistakeCause, loss: Double = 40.0) = OwnMistake(
        game.id, game.opponent, game.dateMillis, 3, cause, "4k3/8/8/8/8/8/8/4K3 w - - 0 1", "2. Ke2", "Kd2", "e1d2", "4k3/8/8/8/8/8/8/4K3 b - - 0 1", "e8e7", loss,
    )

    private fun games(n: Int, slips: (Int) -> List<MistakeCause>) = (1..n).map { game(it) }.associateWith { g -> slips(g.dateMillis.toInt()).map { slip(g, it) } }

    @Test
    fun nothingIsClaimedFromAFewGames() {
        val report = WeaknessCoach.report(games(3) { listOf(MistakeCause.HUNG_PIECE) })
        assertEquals(emptyList<Weakness>(), report.weaknesses)
        assertEquals(2, report.gamesNeeded)
    }

    @Test
    fun aSlipFromOneGameIsNoWeaknessAndOnlyThreeAreNamed() {
        val report = WeaknessCoach.report(
            games(6) { n ->
                buildList {
                    add(MistakeCause.HUNG_PIECE)
                    if (n <= 5) add(MistakeCause.ALLOWED_FORK)
                    if (n <= 4) add(MistakeCause.MISSED_CAPTURE)
                    if (n <= 3) add(MistakeCause.ENDGAME_SLIP)
                    if (n == 1) repeat(9) { add(MistakeCause.MISSED_MATE) }
                }
            },
        )
        assertEquals(listOf(MistakeCause.HUNG_PIECE, MistakeCause.ALLOWED_FORK, MistakeCause.MISSED_CAPTURE), report.weaknesses.map { it.cause })
        assertNull("six games are too few for a trend", report.weaknesses.first().trend)
    }

    @Test
    fun theTrendComparesTheNewerHalfWithTheOlder() {
        fun trend(slips: (Int) -> List<MistakeCause>) = WeaknessCoach.report(games(12, slips)).weaknesses.single().trend
        val hung = listOf(MistakeCause.HUNG_PIECE)
        assertEquals(WeaknessTrend.BETTER, trend { if (it <= 6) hung else emptyList() })
        assertEquals(WeaknessTrend.WORSE, trend { if (it > 6) hung else emptyList() })
        assertEquals(WeaknessTrend.STEADY, trend { hung })
    }

    @Test
    fun onlyThePlayersOwnMistakesWithAKnownCauseCount() {
        // 1.f3 e5 2.g4 lets Qh4 mate: White's mistake, not Black's.
        val moves = "f2f3 e7e5 g2g4 d8h4"
        val evals = listOf(
            PlyEval(0, 20, null, "e2e4"), PlyEval(1, -40, null, "e7e5"), PlyEval(2, -50, null, "b1c3"),
            PlyEval(3, null, -1, "d8h4", listOf("d8h4")), PlyEval(4, null, 0, ""),
        )
        fun mistakes(color: String): List<OwnMistake> {
            val game = game(1, color, moves)
            return WeaknessCoach.mistakes(game, GameReviewer.review(com.chesstutor.app.core.Position.STARTING_FEN, game.moves, evals, 0), evals.associateBy { it.ply })
        }
        val own = mistakes("white").single()
        assertEquals(MistakeCause.ALLOWED_MATE, own.cause)
        assertEquals("2. g4", own.played)
        assertEquals("e7e5", own.leadInUci)
        assertEquals(emptyList<OwnMistake>(), mistakes("black"))
    }

    private val mistake = slip(game(1), MistakeCause.HUNG_PIECE)

    @Test
    fun anOwnPositionTakesEveryMoveAsGoodAsTheBest() {
        val lines = listOf(EngineLine(1, listOf("e1d2"), 300), EngineLine(2, listOf("e1f2"), 290), EngineLine(3, listOf("e1d1"), -200), EngineLine(4, listOf("e1f1"), -300))
        val puzzle = WeaknessPractice.puzzle(mistake, lines, 1000)!!
        assertEquals(listOf("e8e7", "e1d2"), puzzle.moves)
        assertEquals(setOf("e1f2"), puzzle.alternativesAt(0))
        assertTrue(WeaknessPractice.isOwn(puzzle))
        assertNull("no clear answer", WeaknessPractice.puzzle(mistake, lines.map { it.copy(centipawns = 10) }, 1000))
        assertNull("no engine", WeaknessPractice.puzzle(mistake, emptyList(), 1000))
    }

    @Test
    fun ownPositionsAreScatteredAndNeverFirst() {
        fun puzzle(id: String) = Puzzle(id, "", listOf("a1a2", "a2a3"), 1000, "fork", emptySet())
        val pack = List(10) { puzzle("p$it") }
        val own = List(3) { puzzle("own_$it") }
        val runs = (1L..20L).map { WeaknessPractice.mix(pack, own, it) }
        runs.forEach { run ->
            assertEquals(10, run.size)
            assertEquals(3, run.count(WeaknessPractice::isOwn))
            assertFalse(WeaknessPractice.isOwn(run.first()))
        }
        assertNotEquals(runs[0].map(WeaknessPractice::isOwn), runs[1].map(WeaknessPractice::isOwn))
    }

    @Test
    fun everyNamedCauseHasPuzzles() {
        MistakeCause.entries.filter { it != MistakeCause.UNCLEAR }.forEach { assertTrue("$it", WeaknessCoach.themes(it).isNotEmpty()) }
    }
}
