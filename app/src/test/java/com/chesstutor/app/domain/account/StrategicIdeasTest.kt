package com.chesstutor.app.domain.account

import org.junit.Assert.assertNull
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrategicIdeasTest {
    private fun after(fen: String, uci: String): Position = Position.fromFen(fen).let { LegalMoveGenerator.makeMove(it, MistakeCauses.legal(it, uci)!!) }

    private fun said(fen: String, uci: String, harms: Boolean = false): List<String> {
        val start = Position.fromFen(fen)
        val move = MistakeCauses.legal(start, uci)!!
        val voice = Voice(start.sideToMove, start.sideToMove)
        return if (harms) StrategicIdeas.harms(start, after(fen, uci), move, start.pieceAt(move.from)!!, voice) else StrategicIdeas.gains(start, after(fen, uci), move, start.pieceAt(move.from)!!, voice)
    }

    @Test
    fun aKnightIsSafeOnASquareNoPawnCanReach() {
        val strong = "puts your knight on a strong square, where no pawn can chase it away"
        assertTrue(strong in said("6k1/pp3ppp/8/8/4P3/2N5/PPP2PPP/6K1 w - - 0 20", "c3d5"))
        assertFalse("the c-pawn can still come to c6", strong in said("6k1/ppp2ppp/8/8/4P3/2N5/PPP2PPP/6K1 w - - 0 20", "c3d5"))
        assertTrue("the same for Black", strong in said("6k1/ppp2ppp/2n5/4p3/8/8/PP3PPP/6K1 b - - 0 20", "c6d4"))
    }

    @Test
    fun aPawnMoveCanGiveTheKingAWayOutOrKeepAPieceAway() {
        val out = "gives your king an escape square"
        assertTrue(out in said("3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 25", "h2h3"))
        assertFalse("it had one already", out in said("3r2k1/5ppp/8/8/8/7P/5PP1/3R2K1 w - - 0 25", "g2g3"))
        assertTrue("keeps the bishop off g4" in said("rnbqkbnr/ppp1pppp/3p4/8/3PP3/5N2/PPP2PPP/RNBQKB1R w KQkq - 0 3", "h2h3"))
    }

    @Test
    fun rooksAndTheKingFindTheirPlaces() {
        assertTrue(said("6k1/1p3ppp/8/8/8/8/5PPP/2R3K1 w - - 0 25", "c1c7").any { "seventh rank" in it })
        assertTrue("puts a rook behind your passed pawn" in said("6k1/5ppp/8/P7/8/8/5PPP/3R2K1 w - - 0 25", "d1a1"))
        assertTrue(said("8/5kpp/8/8/8/8/5KPP/8 w - - 0 40", "f2e3").any { "towards the centre" in it })
        assertFalse("not with queens on", said("3q2k1/5ppp/8/8/8/8/5KPP/3Q4 w - - 0 40", "f2e3").any { "towards the centre" in it })
    }

    @Test
    fun harmDoneIsNamed() {
        val fen = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
        assertEquals(listOf("gives up the right to castle"), said(fen, "e1e2", harms = true))
        assertTrue("blocks your bishop on f8" in said("rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2", "d7d6", harms = true))
        assertEquals(emptyList<String>(), said(fen, "a2a3", harms = true))
    }

    @Test
    fun twoMovesAreComparedByTheRoomTheyLeave() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        val shut = after(fen, "a7a6")
        val open = after(fen, "e7e5")
        val found = StrategicIdeas.contrast(shut, open, shut, open, PieceColor.BLACK)!!
        assertEquals(0, found.now)
        assertTrue(found.own && found.instead >= 4)
        assertNull("the better move is never made to look worse", StrategicIdeas.contrast(open, shut, open, shut, PieceColor.BLACK)?.takeIf { it.own })
        val (e4, d4) = listOf("e2e4", "d2d4").map { after(Position.STARTING_FEN, it) }
        assertNull("each lets one bishop out", StrategicIdeas.contrast(e4, d4, e4, d4, PieceColor.WHITE))
        assertNull("it has to last", StrategicIdeas.contrast(shut, open, shut, shut, PieceColor.BLACK))
    }

    @Test
    fun theDetailedViewComparesWithTheBetterMove() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        val before = PlyEval(0, 30, null, "e7e5", line = listOf("e7e5", "g1f3", "b8c6"))
        val poor = PlyEval(1, 230, null, "d2d4", line = listOf("d2d4", "b8c6"))
        val move = GameReviewer.review(fen, listOf("a7a6"), listOf(before, poor)).moves.single()
        val parts = MoveDetails.of(move, before, poor, PieceColor.BLACK).associate { it.title to it.text }
        assertTrue(parts.toString(), parts.getValue("Compared with pawn to e5").let { it.startsWith("Your ") && "to go to now. After pawn to e5 it would have" in it })
    }
}
