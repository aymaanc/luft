package com.chesstutor.app.domain.account

import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.engine.EngineLine
import com.chesstutor.app.engine.EngineService
import com.chesstutor.app.engine.PositionTerms
import com.chesstutor.app.engine.Term
import com.chesstutor.app.engine.TermScore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What both engines say about a move: only what they agree on, and only what is clear. */
class MoveInsightTest {

    /** [free] answers for positions in which a side got a free move; [score] is Stockfish 11's word on a position. */
    private class TwoEngines(val free: (Position) -> EngineLine?, val score: (Position) -> PositionTerms? = { null }) : EngineService by GameAnalyzerTest.FakeEngine() {
        var searches = 0
        override suspend fun analyseWithin(fen: String, lines: Int, depth: Int, movetimeMs: Int): List<EngineLine> {
            searches++
            return listOfNotNull(free(Position.fromFen(fen)))
        }
        override suspend fun terms(fens: List<String>) = fens.map { score(Position.fromFen(it)) }
    }

    private fun insight(fen: String, uci: String, before: PlyEval, after: PlyEval, engines: TwoEngines, player: PieceColor? = PieceColor.BLACK) = runBlocking {
        val move = GameReviewer.review(fen, listOf(uci), listOf(before, after)).moves.single()
        MoveInsights(engines).of(move, before, after, player)!! to move
    }

    /** After 1.e4 e5 2.Bc4 Nc6 3.Qh5: White threatens mate on f7. */
    private val scholar = "r1bqkbnr/pppp1ppp/2n5/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR b KQkq - 3 3"
    private val mateOnF7 = TwoEngines({ p -> if (p.sideToMove == PieceColor.WHITE) EngineLine(1, listOf("h5f7"), mateInMoves = 1) else EngineLine(1, listOf("a7a6"), 0) })

    @Test
    fun aThreatThatWasMissedIsNamed() {
        val before = PlyEval(0, 30, null, "g7g6", line = listOf("g7g6", "h5f3"))
        val after = PlyEval(1, null, 1, "h5f7", line = listOf("h5f7"))
        val (found, move) = insight(scholar, "g8f6", before, after, mateOnF7)
        assertEquals("queen takes f7, checkmate", found.facing)
        assertTrue(found.ignored)
        assertFalse(found.stopped)
        val end = Position.fromFen(scholar).let { p -> LegalMoveGenerator.makeMove(p, MistakeCauses.legal(p, "g8f6")!!) }
        assertEquals(
            "It allows mate in 1, starting with queen takes f7. It was already a threat before this move. Best was pawn to g6, which attacks the queen and defends your pawn on f7.",
            ReviewCommentary.comment(move, after, end, before = before, player = PieceColor.BLACK, insight = found).detail,
        )
        val told = MoveDetails.of(move, before, after, PieceColor.BLACK, insight = found).single { it.title == "What it does" }
        assertEquals("Your opponent was threatening queen takes f7, checkmate. This move does not stop that.", told.text)
    }

    @Test
    fun endingAMateThreatIsAReason() {
        val before = PlyEval(0, 30, null, "d8e7", line = listOf("d8e7", "g1f3"))
        val after = PlyEval(1, 30, null, "g1f3", line = listOf("g1f3", "g8f6"))
        val (found, _) = insight(scholar, "d8e7", before, after, mateOnF7)
        assertTrue(found.stopped)
        assertFalse(found.ignored)
    }

    /** From a real game (7...Nf6 8.Qd3 Nxe4): the knight had threatened a free bishop, and now it is a trade. */
    @Test
    fun aThreatThatWasMetIsNotCalledIgnored() {
        val fen = "r1bqkb1r/pp2pppp/2p2n2/8/3PB3/5N2/PPP2PPP/R1BQK2R w KQkq - 1 8"
        val takes = TwoEngines({ p -> if (p.sideToMove == PieceColor.BLACK) EngineLine(1, listOf("f6e4", "e1g1"), -300) else EngineLine(1, listOf("a2a3"), 0) })
        val before = PlyEval(0, 30, null, "e4d3", line = listOf("e4d3", "c8g4"))
        val (met, _) = insight(fen, "d1d3", before, PlyEval(1, -70, null, "f6e4", line = listOf("f6e4", "d3e4")), takes, player = PieceColor.WHITE)
        assertEquals("knight takes e4, winning a bishop", met.facing)
        assertFalse(met.ignored)
        val (missed, _) = insight(fen, "a2a3", before, PlyEval(1, -300, null, "f6e4", line = listOf("f6e4", "e1g1")), takes, player = PieceColor.WHITE)
        assertTrue(missed.ignored)
    }

    @Test
    fun aThreatNeedsPiecesAndTheEngineToAgree() {
        val start = "4k3/8/8/3r4/8/8/4B3/4K3 w - - 0 1"
        val before = PlyEval(0, 0, null, "e2f3", line = listOf("e2f3", "d5d6"))
        val after = PlyEval(1, 0, null, "d5d6", line = listOf("d5d6", "e1e2"))
        fun threat(score: Int) = insight(start, "e2f3", before, after, TwoEngines({ p -> if (p.sideToMove == PieceColor.WHITE) EngineLine(1, listOf("f3d5"), score) else null })).first.threat
        assertEquals("threatens bishop takes d5, winning a rook", threat(400))
        assertNull("the engine sees no gain in it", threat(40))
    }

    // ------------------------------------------------------------------ named changes

    private fun terms(king: Double, total: Double) = Term.entries.associateWith { TermScore(0.0, 0.0) }.let { flat ->
        PositionTerms(flat + (Term.KING to TermScore(king, king)), flat, total)
    }

    private val castled = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7"
    private val best = PlyEval(0, 30, null, "h2h3", line = listOf("h2h3", "h7h6", "a2a3", "a7a6"))
    private val played = PlyEval(1, -120, null, "h7h6", line = listOf("h7h6", "a2a3", "a7a6"))

    /** White's king loses [near] when the g-pawn moves, of which [far] is left later on. */
    private fun g4(near: Double, far: Double, total: Double) = insight(
        castled, "g2g4", best, played,
        TwoEngines({ null }) { p ->
            val pushed = p.pieceAt(6, 1) == null
            val later = p.pieceAt(0, 1) == null
            if (!pushed) terms(0.0, 0.0) else terms(-(if (later) far else near), total)
        },
        player = PieceColor.WHITE,
    ).first

    @Test
    fun aClearAndLastingLossIsNamed() {
        assertEquals(listOf("loosens the pawns around your king"), g4(near = 0.6, far = 0.5, total = -0.5).does)
    }

    @Test
    fun aPassingSmallOrDisputedLossIsNot() {
        assertTrue("gone a few moves later", g4(near = 0.6, far = 0.0, total = -0.5).does.isEmpty())
        assertTrue("too small", g4(near = 0.1, far = 0.1, total = -0.5).does.isEmpty())
        assertTrue("Stockfish 11 likes the move", g4(near = 0.6, far = 0.5, total = 0.4).does.isEmpty())
    }

    @Test
    fun withoutStockfish11OrAnAnswerNothingIsClaimed() {
        val (found, _) = insight(castled, "g2g4", best, played, TwoEngines({ null }))
        assertEquals(MoveInsight(), found)
    }

    @Test
    fun aPositionIsAskedAboutOnce() = runBlocking {
        val engines = TwoEngines({ EngineLine(1, listOf("h5f7"), mateInMoves = 1) })
        val insights = MoveInsights(engines)
        val before = PlyEval(0, 30, null, "g8f6", line = listOf("g8f6"))
        val after = PlyEval(1, 30, null, "g1f3", line = listOf("g1f3"))
        val move = GameReviewer.review(scholar, listOf("g8f6"), listOf(before, after)).moves.single()
        insights.of(move, before, after, null)
        val first = engines.searches
        insights.of(move, before, after, null)
        assertTrue(first > 0)
        assertEquals(first, engines.searches)
    }
}
