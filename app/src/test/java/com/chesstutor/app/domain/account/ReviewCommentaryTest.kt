package com.chesstutor.app.domain.account

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewCommentaryTest {

    private val start = Position.STARTING_FEN
    private val moves = listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7")
    private val positions = GameReviewer.positions(start, moves)
    private val evals = listOf(
        PlyEval(0, 20, null, "e2e4"), PlyEval(1, 20, null, "e7e5"), PlyEval(2, 20, null, "g1f3"),
        PlyEval(3, 20, null, "g8f6"), PlyEval(4, 30, null, "d1h5"), PlyEval(5, 50, null, "g7g6"),
        PlyEval(6, null, 1, "h5f7"), GameReviewer.terminalEval(7, positions.last())!!,
    )
    private val review = GameReviewer.review(start, moves, evals, bookPlies = 2)

    private fun comment(ply: Int, opening: String? = null) = ReviewCommentary.comment(review.move(ply)!!, evals[ply], positions[ply], opening)

    @Test
    fun commentsFollowTheMovesQuality() {
        assertEquals(MoveComment("Pawn to e4 is a book move", "A known move in the Italian Game. It takes space in the centre and opens a line for the bishop."), comment(1, "Italian Game: Giuoco Piano"))
        assertEquals("A known opening move. It takes space in the centre and opens a line for the bishop.", comment(2).detail)
        assertEquals(MoveComment("Bishop to c4 is best", "As strong as the engine's first choice, knight to f3. It brings a bishop into play."), comment(3))
        assertEquals(MoveComment("Knight to f6 is a blunder", "It allows mate in 1, starting with queen takes f7. Best was pawn to g6, which attacks White's queen and defends the pawn on f7."), comment(6))
        assertEquals(MoveComment("Queen takes f7 is best", "Checkmate!"), comment(7))
    }

    /** The same blunder, told to the one who made it, to the one who gains from it, and to a bystander. */
    @Test
    fun theWordsSayWhoseMoveItWas() {
        fun told(player: PieceColor?) = ReviewCommentary.comment(review.move(6)!!, evals[6], positions[6], before = evals[5], player = player)
        assertEquals("Your knight to f6 is a blunder", told(PieceColor.BLACK).headline)
        assertEquals("Your opponent's knight to f6 is a blunder", told(PieceColor.WHITE).headline)
        assertEquals("It allows mate in 1, starting with queen takes f7. Best was pawn to g6, which attacks your queen and defends their pawn on f7.", told(PieceColor.WHITE).detail)
        assertEquals("Knight to f6 is a blunder", told(null).headline)
    }

    /** An even trade used to be called a lost piece. */
    @Test
    fun anEvenTradeIsNotCalledALoss() {
        // 1.e4 d5: exd5 is met by Qxd5.
        val line = listOf("e2e4", "d7d5")
        val pos = GameReviewer.positions(start, line)
        val ev = listOf(PlyEval(0, 20, null, "e2e4"), PlyEval(1, 20, null, "e7e5"), PlyEval(2, 600, null, "e4d5", line = listOf("e4d5", "d8d5")))
        val move = GameReviewer.review(start, line, ev).move(2)!!
        assertEquals("Pawn takes d5 is the strong answer. Best was pawn to e5, which takes space in the centre and opens a line for the bishop.", ReviewCommentary.comment(move, ev[2], pos[2]).detail)
    }

    @Test
    fun aMoveThatHangsAPieceSaysWhatIsLost() {
        // 1.e4 f5?? (scored as a blunder): exf5 wins the pawn.
        val line = listOf("e2e4", "f7f5")
        val pos = GameReviewer.positions(start, line)
        val ev = listOf(PlyEval(0, 20, null, "e2e4"), PlyEval(1, 20, null, "e7e5"), PlyEval(2, 600, null, "e4f5"))
        val move = GameReviewer.review(start, line, ev).move(2)!!
        assertEquals(MoveQuality.BLUNDER, move.quality)
        assertEquals("It lets pawn takes f5 win a pawn. Best was pawn to e5, which takes space in the centre and opens a line for the bishop.", ReviewCommentary.comment(move, ev[2], pos[2]).detail)
    }

    @Test
    fun evaluationLabels() {
        assertEquals("+0.74", ReviewCommentary.evalLabel(PlyEval(0, 74, null, "")))
        assertEquals("-1.20", ReviewCommentary.evalLabel(PlyEval(0, -120, null, "")))
        assertEquals("0.00", ReviewCommentary.evalLabel(PlyEval(0, 0, null, "")))
        assertEquals("M3", ReviewCommentary.evalLabel(PlyEval(0, null, 3, "")))
        assertEquals("-M2", ReviewCommentary.evalLabel(PlyEval(0, null, -2, "")))
        assertEquals("1-0", ReviewCommentary.evalLabel(PlyEval(0, 10_000, 0, "")))
        assertEquals("", ReviewCommentary.evalLabel(null))
    }

    @Test
    fun theGameVerdictSpeaksToThePlayer() {
        assertEquals("The turning point was move 3, knight to f6. Pawn to g6 would have kept you in the game.", ReviewCommentary.summary(review, PieceColor.BLACK, GameOutcome.LOSS))
        assertEquals("A clean win: not a single mistake or blunder. Well played!", ReviewCommentary.summary(review, PieceColor.WHITE, GameOutcome.WIN))
    }

    /** During a game nothing may play it for the reader, whatever the grade and whoever moved. */
    @Test
    fun whilePlayingNoBetterMoveIsGivenAway() {
        val fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
        val start = Position.fromFen(fen)
        val before = PlyEval(0, 300, null, "h5f7", line = listOf("h5f7", "e8e7"))
        for (uci in listOf("a2a3", "h5f7", "h5f3", "g1f3")) for (score in listOf(300, 250, 150, 0, -900)) for (player in listOf(PieceColor.WHITE, PieceColor.BLACK)) {
            val end = LegalMoveGenerator.makeMove(start, MistakeCauses.legal(start, uci)!!)
            val reply = LegalMoveGenerator.generateLegalMoves(end).firstOrNull()?.uci ?: continue
            val after = PlyEval(1, score, null, reply, line = listOf(reply))
            val move = GameReviewer.review(fen, listOf(uci), listOf(before, after)).moves.single()
            val text = ReviewCommentary.comment(move, after, end, before = before, player = player, playing = true).detail
            for (spoiler in listOf("Best was", "expected line", "more precise", "Nearly as strong as queen", "would have")) assertFalse("$uci $score $player: $text", spoiler in text)
            if (uci != "h5f7") assertFalse(text, "takes f7" in text)
            // How to punish the opponent's slip is for the reader to find.
            if (player == PieceColor.BLACK && move.quality.isError) assertFalse(text, "strong answer" in text || "It lets" in text)
        }
    }

    @Test
    fun whilePlayingTheReadersOwnThreatIsNotSpelledOut() {
        val fen = "6k1/5ppp/8/8/8/8/5PPP/6K1 w - - 0 1"
        val evals = listOf(PlyEval(0, 0, null, "h2h3"), PlyEval(1, 0, null, "h7h6"))
        val move = GameReviewer.review(fen, listOf("h2h3"), evals).moves.single()
        val end = LegalMoveGenerator.makeMove(Position.fromFen(fen), MistakeCauses.legal(Position.fromFen(fen), "h2h3")!!)
        fun said(player: PieceColor, playing: Boolean) = ReviewCommentary.comment(
            move, evals[1], end, before = evals[0], player = player, insight = MoveInsight(threat = "threatens rook to d8, checkmate"), playing = playing,
        ).detail
        assertTrue(said(PieceColor.WHITE, playing = false), "rook to d8" in said(PieceColor.WHITE, playing = false))
        assertFalse(said(PieceColor.WHITE, playing = true), "rook to d8" in said(PieceColor.WHITE, playing = true))
        assertTrue("the opponent's threat is worth knowing", "rook to d8" in said(PieceColor.BLACK, playing = true))
    }

    @Test
    fun aQuietMoveSaysWhatKindOfMomentItWas() {
        val fen = "6k1/5ppp/8/8/8/8/5PPP/6K1 w - - 0 1"
        val evals = listOf(PlyEval(0, 0, null, "f2f3"), PlyEval(1, 0, null, "h7h6"))
        val start = Position.fromFen(fen)
        val move = GameReviewer.review(fen, listOf("f2f3"), evals).moves.single()
        val end = LegalMoveGenerator.makeMove(start, MistakeCauses.legal(start, "f2f3")!!)
        fun said(insight: MoveInsight) = ReviewCommentary.comment(move, evals[1], end, before = evals[0], player = PieceColor.WHITE, insight = insight).detail
        assertTrue(said(MoveInsight(moment = Moment.CALM)), "Several moves were about equally good here." in said(MoveInsight(moment = Moment.CALM)))
        assertTrue("You are far behind" in said(MoveInsight(moment = Moment.BEHIND)))
    }
}
