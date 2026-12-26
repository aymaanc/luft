package com.chesstutor.app.data.pgn

import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.data.model.GameSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnImportTest {
    private val two = """
        [Event "Rated game"]
        [White "Ann"]
        [Black "Bob"]
        [Result "0-1"]
        [UTCDate "2024.03.05"]
        [UTCTime "18:30:00"]
        [WhiteElo "1210"]
        [BlackElo "1180"]
        [TimeControl "300+3"]

        1. f3 { [%clk 0:05:00] a weak start; really } 1... e5 2. g4?? (2. e4 Nf6 (2... Bc5) 3. d3) 2... Qh4# ${'$'}4 0-1

        [White "Cat"]
        [Black "Ann"]
        [Result "1/2-1/2"]
        [Date "????.??.??"]

        1.e4 c5 ; the Sicilian (not a game)
        2.Nf3 {a note
        [%clk 0:01:00]
        over lines} d6 1/2-1/2
    """.trimIndent()

    @Test
    fun severalGamesWithCommentsVariationsAndClocksAreRead() {
        val reading = PgnImport.read(two)
        assertEquals(emptyList<PgnProblem>(), reading.problems)
        assertEquals(listOf("f2f3 e7e5 g2g4 d8h4", "e2e4 c7c5 g1f3 d7d6"), reading.games.map { it.uciMoves.joinToString(" ") })
        assertEquals("the player in every game is offered first", "Ann", reading.players.first())
    }

    @Test
    fun eachGameIsSavedFromItsOwnersSide() {
        val (first, second) = PgnImport.records(PgnImport.read(two).games, PgnOwner.Named("ann"), now = 99)
        assertEquals("white", first.userColor)
        assertEquals("Bob", first.botName)
        assertEquals(1180, first.botRating)
        assertEquals("0-1", first.result)
        assertEquals("checkmate", first.termination)
        assertEquals("blitz", first.timeClass)
        assertEquals(1_709_663_400_000, first.dateMillis)
        assertEquals(4, first.moveCount)
        assertEquals(GameSource.IMPORTED, first.source)
        assertEquals("black", second.userColor)
        assertEquals("Cat", second.botName)
        assertEquals("no date in the file", 99, second.dateMillis)
        assertEquals("untimed", second.timeClass)
    }

    @Test
    fun gamesTheOwnerDidNotPlayAreLeftOutAndTheSameGameKeepsItsId() {
        val games = PgnImport.read(two).games
        assertEquals(listOf("Ann"), PgnImport.records(games, PgnOwner.Named("Bob"), 0).map { it.botName })
        val white = PgnImport.records(games, PgnOwner.Side(PieceColor.WHITE), 0)
        assertEquals(PgnImport.records(PgnImport.read(two).games, PgnOwner.Named("Ann"), 5).map { it.id }, white.map { it.id })
        assertNotEquals(white[0].id, white[1].id)
        assertEquals("a game twice in one file is one game", 2, PgnImport.records(games + games, PgnOwner.Side(PieceColor.WHITE), 0).size)
    }

    @Test
    fun aGameThatCannotBeReadIsReportedAndTheOthersStillCount() {
        val reading = PgnImport.read(
            """
            [White "A"]
            [Black "B"]

            1. e4 e5 2. Ke3 *

            [White "C"]
            [Black "D"]
            [Variant "Atomic"]

            1. e4 *

            [White "E"]
            [Black "F"]

            *

            1. d4 d5 *
            """.trimIndent(),
        )
        assertEquals(1, reading.games.size)
        assertEquals(listOf("A vs B", "C vs D", "E vs F"), reading.problems.map { it.title })
        assertEquals("White's move 2 could not be read.", reading.problems[0].reason)
        assertTrue(reading.problems[1].reason.startsWith("It is a Atomic") || "Atomic" in reading.problems[1].reason)
        assertEquals("It has no moves.", reading.problems[2].reason)
    }

    @Test
    fun aSetUpPositionStartsWhereItSays() {
        val pgn = """
            [FEN "4k3/8/8/8/8/8/4P3/4K3 b - - 0 30"]

            30... Kd7 31. e4 Kd9
        """.trimIndent()
        assertEquals("Black's move 31 could not be read.", PgnImport.read(pgn).problems.single().reason)
        assertEquals(listOf("e8d7", "e2e4"), PgnImport.read(pgn.replace("Kd9", "*")).games.single().uciMoves)
    }

    @Test
    fun plainMovesAndTextThatIsNotChess() {
        assertEquals("1-0", PgnImport.read("1. e4 e5 2. Nf3 1-0").games.single().result)
        assertEquals(PgnReading(), PgnImport.read("  \n "))
        assertTrue(PgnImport.read("hello there").let { it.games.isEmpty() && it.problems.size == 1 })
    }
}
