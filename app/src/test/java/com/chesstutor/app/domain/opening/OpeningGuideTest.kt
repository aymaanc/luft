package com.chesstutor.app.domain.opening

import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.domain.account.GameReviewer
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningGuideTest {

    private fun step(guide: OpeningGuide, moves: String): GuideStep {
        val list = moves.split(' ').filter { it.isNotEmpty() }
        val positions = GameReviewer.positions(Position.STARTING_FEN, list)
        assertEquals("the test's moves are legal", list.size + 1, positions.size)
        return guide.at(positions, list)
    }

    private val italian = OpeningGuide(tree, setOf("Italian Game"))

    @Test
    fun theChosenOpeningIsShownMoveByMove() {
        assertEquals(GuideStep.Next("e2e4"), step(italian, ""))
        assertEquals(GuideStep.Next("e7e5"), step(italian, "e2e4"))
        assertEquals(GuideStep.Next("g1f3"), step(italian, "e2e4 e7e5"))
        assertEquals(GuideStep.Next("f1c4"), step(italian, "e2e4 e7e5 g1f3 b8c6"))
    }

    @Test
    fun anotherMoveOrderIsStillOnTheLine() {
        assertTrue("the Bishop's Opening so far", step(italian, "e2e4 e7e5 f1c4 b8c6") is GuideStep.Left)
        assertTrue(step(italian, "e2e4 e7e5 f1c4 b8c6 g1f3") is GuideStep.Next)
    }

    @Test
    fun leavingSaysWhoLeftAndWhatTheGameBecame() {
        val left = step(italian, "e2e4 c7c5") as GuideStep.Left
        assertEquals(PieceColor.BLACK, left.by)
        assertEquals("Sicilian Defense", left.related)
        assertTrue(left.bookGoesOn)
        assertTrue("following it shows moves again", step(OpeningGuide(tree, setOf(left.related!!)), "e2e4 c7c5") is GuideStep.Next)

        val odd = step(italian, "e2e4 e7e5 h2h4 h7h5 a2a4") as GuideStep.Left
        assertEquals("the first to leave is named", PieceColor.WHITE, odd.by)
        assertEquals(false, odd.bookGoesOn)
        assertEquals(null, odd.related)
    }

    @Test
    fun aLineThatRunsOutIsFinishedNotLeft() {
        val line = tree.openings.first { it.name == "Italian Game" }
        val short = OpeningTree.build(listOf(line))
        val guide = OpeningGuide(short, setOf("Italian Game"))
        assertEquals(GuideStep.Finished, step(guide, line.moves.joinToString(" ")))
        assertEquals(GuideStep.Finished, step(guide, line.moves.joinToString(" ") + " a7a6"))
    }

    @Test
    fun withNoChoiceAnyBookMoveIsShownUntilTheBookEnds() {
        val any = OpeningGuide(tree)
        assertTrue(step(any, "") is GuideStep.Next)
        assertTrue(step(any, "d2d4 d7d5") is GuideStep.Next)
        assertEquals(GuideStep.OutOfBook, step(any, "a2a4 h7h5 a4a5 h5h4 a1a4"))
    }

    private companion object {
        val tree: OpeningTree by lazy { File("src/main/assets/openings.tsv.gz").inputStream().use(OpeningTree::fromStream) }
    }
}
