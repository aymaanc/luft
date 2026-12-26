package com.chesstutor.app.domain.account

import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The reasons given for a move, one small position each: said only when the board shows it. */
class MoveIdeasTest {

    private fun idea(fen: String, line: String, player: PieceColor? = Position.fromFen(fen).sideToMove, previous: String? = null, mateIn: Int? = null): String? {
        val start = Position.fromFen(fen)
        val moves = line.split(' ')
        return MoveIdeas.of(start, moves.first(), moves, Voice(start.sideToMove, player), previous?.let(Position::fromFen), mateIn)
    }

    @Test
    fun aFreePieceIsWonAndWhoseItIsIsSaid() {
        val fen = "n3k3/8/8/8/8/8/7P/R3K3 w - - 0 1"
        assertEquals("wins a knight and gives check", idea(fen, "a1a8 e8d7"))
        assertEquals("wins your knight and gives check", idea(fen, "a1a8 e8d7", player = PieceColor.BLACK))
        assertEquals("wins Black's knight and gives check", idea(fen, "a1a8 e8d7", player = null))
    }

    @Test
    fun aTradeIsNotAWinAndNeitherIsTakingBack() {
        // Bishop takes knight, pawn takes bishop.
        assertEquals("trades a bishop for a knight and gives check", idea("4k3/8/8/8/1b6/2N5/1P5P/4K3 b - - 0 1", "b4c3 b2c3"))
        // 1.e4 d5 2.exd5 Qxd5: the pawn is only taken back.
        val before = "rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
        val after = "rnbqkbnr/ppp1pppp/8/3P4/8/8/PPPP1PPP/RNBQKBNR b KQkq - 0 2"
        assertEquals("takes back", idea(after, "d8d5 b1c3", previous = before))
    }

    @Test
    fun aRookForABishopIsPriced() {
        assertEquals("wins a rook for a bishop", idea("6k1/5pp1/4p3/3r4/8/8/6B1/6K1 w - - 0 1", "g2d5 e6d5"))
    }

    @Test
    fun aForkNamesItsTargets() {
        assertEquals("attacks the king and rook at once", idea("4k3/8/8/8/3n4/8/7P/R3K3 b - - 0 1", "d4c2 e1d1"))
        assertEquals("attacks your king and rook at once", idea("4k3/8/8/8/3n4/8/7P/R3K3 b - - 0 1", "d4c2 e1d1", player = PieceColor.WHITE))
        // The same check where the queen just takes the knight is no fork.
        assertEquals("gives check", idea("4k3/8/8/8/3n4/8/3Q3P/R3K3 b - - 0 1", "d4c2 d2c2"))
    }

    @Test
    fun anAttackedPieceIsSavedOrProtected() {
        val fen = "3r2k1/5ppp/8/8/3N4/8/5PPP/6K1 w - - 0 20"
        assertEquals("gets your knight out of danger", idea(fen, "d4f3"))
        assertEquals("gets their knight out of danger", idea(fen, "d4f3", player = PieceColor.BLACK))
        assertEquals("protects your knight", idea("3r2k1/5ppp/8/8/3N4/8/2P2PPP/6K1 w - - 0 20", "c2c3"))
        // Moving it to another square where it is lost is no rescue.
        assertNull(idea("3r2k1/1p3ppp/8/8/3N4/8/5PPP/6K1 w - - 0 20", "d4c6")?.takeIf { "danger" in it })
    }

    @Test
    fun aThreatIsNamedOnlyWhenTheAttackerIsSafe() {
        val fen = "6k1/5ppp/8/3q4/8/8/2P2PPP/6K1 w - - 0 20"
        assertEquals("attacks the queen and gets your knight out of danger", idea("6k1/5ppp/8/3q4/8/8/N4PPP/6K1 w - - 0 20", "a2c3"))
        assertNull("the queen takes the pawn", idea(fen, "c2c4"))
    }

    @Test
    fun mates() {
        assertEquals("is checkmate", idea("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", "a1a8"))
        assertEquals("forces checkmate in 3", idea("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", "a1a7", mateIn = 3))
        assertEquals("being mated is not a reason", "gives check", idea("6k1/5pp1/8/8/8/8/5PPP/R5K1 w - - 0 1", "a1a8 g8h7", mateIn = -3))
    }

    @Test
    fun quietMovesInTheOpening() {
        assertEquals("takes space in the centre and opens a line for your bishop", idea(Position.STARTING_FEN, "e2e4"))
        assertEquals("brings a knight into play", idea(Position.STARTING_FEN, "g1f3"))
        assertEquals("gets your king to safety and brings a rook into play", idea("rnbqk2r/pppp1ppp/5n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4", "e1g1"))
        assertNull("nothing certain to say", idea(Position.STARTING_FEN, "a2a3"))
        assertEquals("brings a bishop into play and clears the way to castle", idea("r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3", "f1c4"))
    }

    @Test
    fun aPunishingMoveNeedsAReasonThatHurts() {
        val start = Position.initial()
        assertNull(MoveIdeas.of(start, "e2e4", listOf("e2e4"), Voice(PieceColor.WHITE, null), punishing = true))
    }

    @Test
    fun pinsNameBothPieces() {
        assertEquals("pins the knight to the queen", idea("rnbqkb1r/ppp2ppp/4pn2/3p4/3P4/2N5/PPP1PPPP/R1BQKBNR w KQkq - 0 4", "c1g5"))
        assertEquals("pins your knight to the king", idea("r1bqkbnr/ppp2ppp/2np4/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 4", "f1b5", player = PieceColor.BLACK))
    }

    @Test
    fun pawnsAttackedAndDefended() {
        assertEquals("attacks the pawn on e5", idea("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2", "g1f3"))
        assertEquals("defends your pawn on e5", idea("rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2", "b8c6"))
    }

    /** From a real game: 36...Rd2 hits the queen and a pawn. */
    @Test
    fun twoAttacksShareOneVerb() {
        assertEquals("attacks the queen and the pawn on h2", idea("3r3r/1R3p1p/6p1/1p6/2q5/5PP1/1Q5P/1K1k1B2 b - - 5 36", "d8d2"))
    }

    @Test
    fun anAttackedAndPinnedPieceIsNamedOnce() {
        assertEquals("attacks the knight and pins it to the king", idea("4k3/8/8/4n3/8/8/8/R5K1 w - - 0 30", "a1e1"))
    }

    @Test
    fun outOfCheck() {
        assertEquals("gets out of check", idea("6k1/8/8/8/8/8/6PP/r5K1 w - - 0 40", "g1f2"))
    }

    @Test
    fun quietMovesLater() {
        assertEquals("pushes a passed pawn", idea("6k1/5ppp/8/1P6/8/8/5PPP/6K1 w - - 0 30", "b5b6"))
        assertNull("a pawn on the next file can still stop it", idea("6k1/p4ppp/8/1P6/8/8/5PPP/6K1 w - - 0 30", "b5b6")?.takeIf { "passed" in it })
        assertEquals("puts a rook on an open file", idea("6k1/p4ppp/8/8/8/8/P4PPP/R5K1 w - - 0 20", "a1c1"))
    }

    @Test
    fun theExpectedLineIsWrittenOut() {
        assertEquals("e4 e5 Nf3", MoveIdeas.plan(Position.initial(), listOf("e2e4", "e7e5", "g1f3", "b8c6")))
        assertNull("one move is no line", MoveIdeas.plan(Position.initial(), listOf("e2e4")))
    }
}
