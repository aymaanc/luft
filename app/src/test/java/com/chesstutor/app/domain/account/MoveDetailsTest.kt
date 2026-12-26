package com.chesstutor.app.domain.account

import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The detailed level: the engine's numbers and lines in plain words, from the reader's side. */
class MoveDetailsTest {

    private val hanging = "4k3/8/8/3r4/8/2N5/8/4K3 w - - 0 1"

    /** White moves the knight to b5, where the rook takes it; taking the rook was there. */
    private fun parts(player: PieceColor?): Map<String, String> {
        val before = PlyEval(0, 300, null, "c3d5", line = listOf("c3d5", "e8d7"))
        val after = PlyEval(1, -500, null, "d5b5", line = listOf("d5b5", "e1d2"))
        val move = GameReviewer.review(hanging, listOf("c3b5"), listOf(before, after)).moves.single()
        return MoveDetails.of(move, before, after, player).associate { it.title to it.text }
    }

    @Test
    fun aSlipIsToldFromTheReadersSide() {
        val mine = parts(PieceColor.WHITE)
        assertEquals("Before this move you were winning, by about 3.0 pawns. Now your opponent is winning, by about 5.0 pawns.", mine["How the game changed"])
        assertEquals("Your knight on b5 can now be taken.", mine["What to watch"])
        assertEquals("1. Your opponent plays rook takes b5, which wins your knight.\n2. You play king to d2, which brings your king towards the centre, where it is strong in an endgame.\nYour opponent comes out ahead in this line, by 3 pawns' worth of pieces.", mine["What the engine expects next"])
        assertEquals("1. You play knight takes d5, which wins a rook.\n2. Your opponent plays king to d7, which brings their king towards the centre, where it is strong in an endgame.\nYou come out ahead in this line, by 5 pawns' worth of pieces.", mine["With knight takes d5 instead"])

        val theirs = parts(PieceColor.BLACK)
        assertEquals("Your opponent's knight on b5 can now be taken.", theirs["What to watch"])
        assertTrue(theirs.getValue("What the engine expects next").startsWith("1. You play rook takes b5, which wins a knight."))

        val nobody = parts(null)
        assertTrue(nobody.getValue("What the engine expects next").startsWith("1. Black plays rook takes b5, which wins White's knight."))
        assertTrue(nobody.getValue("How the game changed").endsWith("Now Black is winning, by about 5.0 pawns."))
    }

    @Test
    fun theBestMoveHasNoInstead() {
        val before = PlyEval(0, 30, null, "e2e4", line = listOf("e2e4", "e7e5"))
        val after = PlyEval(1, 30, null, "e7e5", line = listOf("e7e5", "g1f3", "b8c6"))
        val move = GameReviewer.review(Position.STARTING_FEN, listOf("e2e4"), listOf(before, after)).moves.single()
        val parts = MoveDetails.of(move, before, after, PieceColor.WHITE)
        assertEquals(listOf("How the game changed", "What the engine expects next"), parts.map { it.title })
        assertEquals("It stays the same: the game is about level.", parts.first().text)
    }

    /** From a real game (36...Rd2): the engine saw the loss only one move later. */
    @Test
    fun theBestMoveIsNotBlamedForWhatTheEngineSawLate() {
        val before = PlyEval(0, 0, null, "e2e4", line = listOf("e2e4"))
        val after = PlyEval(1, -430, null, "e7e5", line = listOf("e7e5"))
        val move = GameReviewer.review(Position.STARTING_FEN, listOf("e2e4"), listOf(before, after)).moves.single()
        assertEquals(
            "This move did not change it, but looking further ahead the engine now thinks your opponent is winning, by about 4.3 pawns. Before, it thought the game was about level.",
            MoveDetails.of(move, before, after, PieceColor.WHITE).first().text,
        )
    }

    /** Cut off after the first capture, the line would seem to win a bishop that is taken back next. */
    @Test
    fun aLineThatStopsInAnExchangeClaimsNothing() {
        val start = Position.fromFen("4k3/8/8/8/1b6/2N5/1P5P/4K3 b - - 0 1")
        assertFalse("ahead" in MoveDetails.story(start, listOf("b4c3"), PieceColor.BLACK)!!)
        assertFalse("an even trade", "ahead" in MoveDetails.story(start, listOf("b4c3", "b2c3"), PieceColor.BLACK)!!)
        assertNull(MoveDetails.story(start, emptyList(), PieceColor.BLACK))
    }

    @Test
    fun matesAndCastlingReadNaturally() {
        val fen = "6k1/5ppp/8/8/8/8/5PPP/R3K2R w KQ - 0 1"
        assertEquals("1. You play rook to a8, which is checkmate.", MoveDetails.story(Position.fromFen(fen), listOf("a1a8"), PieceColor.WHITE))
        assertTrue(MoveDetails.story(Position.fromFen(fen), listOf("e1g1"), PieceColor.BLACK)!!.startsWith("1. Your opponent castles short"))
        assertTrue(MoveDetails.story(Position.fromFen(fen), listOf("e1c1"), PieceColor.WHITE)!!.startsWith("1. You castle long"))
        val before = PlyEval(0, null, 1, "a1a8", line = listOf("a1a8"))
        val move = GameReviewer.review(fen, listOf("h2h3"), listOf(before, PlyEval(1, 500, null, "h7h6"))).moves.single()
        val text = MoveDetails.of(move, before, PlyEval(1, 500, null, "h7h6"), PieceColor.WHITE).first().text
        assertEquals("Before this move you had a forced checkmate in 1. Now you are winning, by about 5.0 pawns.", text)
    }
}
