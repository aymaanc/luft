package com.chesstutor.app.domain.account

import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceType
import com.chesstutor.app.core.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One small position per cause: the board and the engine's line both have to show it. */
class MistakeCauseTest {

    private fun eval(line: String, cp: Int? = 0, mate: Int? = null) = line.split(' ').let { PlyEval(0, cp.takeIf { mate == null }, mate, it.first(), line = it) }

    private fun check(fen: String, played: String, before: PlyEval, after: PlyEval): Pair<MistakeReason?, String> {
        val move = GameReviewer.review(fen, listOf(played), listOf(before.copy(ply = 0), after.copy(ply = 1))).moves.single()
        val start = Position.fromFen(fen)
        val end = LegalMoveGenerator.makeMove(start, LegalMoveGenerator.generateLegalMoves(start).first { it.uci == played })
        return MistakeCauses.of(move, before, after) to ReviewCommentary.comment(move, after, end, before = before, player = move.mover).detail
    }

    @Test
    fun aPieceMovedWhereItCanBeTaken() {
        val (reason, text) = check("4k3/8/8/3r4/8/2N5/8/4K3 w - - 0 1", "c3b5", eval("c3d5", 300), eval("d5b5", -500))
        assertEquals(MistakeCause.HUNG_PIECE, reason?.cause)
        assertEquals(PieceType.KNIGHT, reason?.piece)
        assertFalse(reason!!.alreadyLoose)
        assertTrue(text, text.startsWith("It lets rook takes b5 win your knight."))
    }

    /** It used to say "your knight" whoever had lost it. */
    @Test
    fun theOpponentsLostPieceIsNotCalledYours() {
        val fen = "4k3/8/8/3r4/8/2N5/8/4K3 w - - 0 1"
        val move = GameReviewer.review(fen, listOf("c3b5"), listOf(eval("c3d5", 300), eval("d5b5", -500).copy(ply = 1))).moves.single()
        val end = LegalMoveGenerator.makeMove(Position.fromFen(fen), LegalMoveGenerator.generateLegalMoves(Position.fromFen(fen)).first { it.uci == "c3b5" })
        val text = ReviewCommentary.comment(move, eval("d5b5", -500), end, before = eval("c3d5", 300), player = PieceColor.BLACK).detail
        assertTrue(text, text.startsWith("It lets rook takes b5 win your opponent's knight."))
    }

    @Test
    fun aPieceLeftWhereItWasAlreadyAttacked() {
        val (reason, text) = check("3r3k/8/8/8/3N4/8/8/4K3 w - - 0 1", "e1f1", eval("d4e6", 0), eval("d8d4", -500))
        assertEquals(MistakeCause.HUNG_PIECE, reason?.cause)
        assertTrue(reason!!.alreadyLoose)
        assertTrue(text, text.startsWith("Your knight was already under attack"))
    }

    @Test
    fun anEvenTradeIsNotALostPiece() {
        val (reason, text) = check("4k3/8/8/8/1b6/2N5/1P5P/4K3 w - - 0 1", "h2h3", eval("e1d2", 100), eval("b4c3 b2c3", -400))
        assertEquals("only what is certain is said", MistakeCause.ENDGAME_SLIP, reason?.cause)
        assertFalse(text, "win" in text)
    }

    /** From a real game (4...Bxf3 5.Qxf3): the bishop had just taken a knight there. */
    @Test
    fun beingTakenBackAfterTakingIsNotALostPiece() {
        val fen = "rn1qkbnr/ppp2ppp/3p4/4P3/4P1b1/5N2/PPP2PPP/RNBQKB1R b KQkq - 0 4"
        val (reason, text) = check(fen, "g4f3", eval("b8d7 e5d6", 60), eval("d1f3 d6e5", 200))
        assertEquals(MistakeCause.UNCLEAR, reason?.cause)
        assertFalse(text, "win your bishop" in text)
    }

    @Test
    fun aForkIsNamedWithItsTargets() {
        val (reason, text) = check("4k3/8/8/8/3n4/8/7P/R3K3 w - - 0 1", "h2h3", eval("e1d2", 100), eval("d4c2 e1d1 c2a1", -400))
        assertEquals(MistakeCause.ALLOWED_FORK, reason?.cause)
        assertEquals(listOf(PieceType.KING, PieceType.ROOK), reason?.targets)
        assertTrue(text, text.startsWith("It allows a fork: ") && "attacks your king and rook at once" in text)
    }

    @Test
    fun aFreePieceNotTaken() {
        val (reason, text) = check("n3k3/8/8/8/8/8/7P/R3K3 w - - 0 1", "h2h3", eval("a1a8 e8d7", 900), eval("a8b6", 200))
        assertEquals(MistakeCause.MISSED_CAPTURE, reason?.cause)
        assertEquals(PieceType.KNIGHT, reason?.piece)
        assertTrue(text, text.startsWith("There was a knight to win."))
    }

    @Test
    fun matesMissedAndAllowed() {
        val fen = "4k3/8/4K3/8/8/8/8/R6R w - - 0 1"
        val missed = check(fen, "e6d6", eval("a1a8", mate = 1), eval("e8f7", 0)).first
        assertEquals(MistakeCause.MISSED_MATE, missed?.cause)
        assertEquals(1, missed?.mateIn)
        val allowed = check("4k3/8/8/2P5/8/7r/r7/6K1 w - - 0 1", "g1f1", eval("c5c6", 0), eval("h3h1", mate = -1)).first
        assertEquals(MistakeCause.ALLOWED_MATE, allowed?.cause)
        assertEquals(1, allowed?.mateIn)
    }

    @Test
    fun aGoodMoveHasNoCauseAndAQuietSlipIsUnclear() {
        val start = Position.STARTING_FEN
        assertNull(check(start, "e2e4", eval("e2e4", 30), eval("e7e5", 30)).first)
        val quiet = check(start, "g2g4", eval("e2e4", 30), eval("d7d5 h2h3", -120)).first
        assertEquals(MistakeCause.UNCLEAR, quiet?.cause)
        assertNull(quiet?.piece)
    }
}
