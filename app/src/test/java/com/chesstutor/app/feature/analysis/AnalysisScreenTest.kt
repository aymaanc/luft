package com.chesstutor.app.feature.analysis

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CompletableDeferred
import android.net.Uri
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.SanFormatter
import com.chesstutor.app.domain.MoveChoice
import com.chesstutor.app.engine.EngineEvaluation
import com.chesstutor.app.engine.EngineHealthReport
import com.chesstutor.app.engine.EngineLine
import com.chesstutor.app.engine.EngineService
import com.chesstutor.app.engine.EngineStatus
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.design.CtTheme
import com.chesstutor.app.navigation.AppRoutes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Analyse" from a puzzle: the position and solution reach the analysis board intact. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w400dp-h1600dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalysisScreenTest {

    @get:Rule
    val compose = createComposeRule()

    /** Fool's mate after White's 2.g4: Black to move, the solution is ...Qh4#. */
    private val fen = "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq g3 0 2"

    @Test
    fun theRouteCarriesTheFenAndLineIntact() {
        val uri = Uri.parse(AppRoutes.analysis(fen, listOf("d8h4")))
        assertEquals(fen, uri.getQueryParameter(AppRoutes.ANALYSIS_FEN_ARG))
        assertEquals("d8h4", uri.getQueryParameter(AppRoutes.ANALYSIS_LINE_ARG))
        assertEquals("", Uri.parse(AppRoutes.analysis(fen)).getQueryParameter(AppRoutes.ANALYSIS_LINE_ARG))
    }

    @Test
    fun aPuzzleOpensAtItsPositionWithTheSolutionAsTheMainLine() {
        compose.setContent {
            CtTheme(reduceMotion = true) {
                AnalysisScreen(startFen = fen, settings = AppSettings(), line = listOf("d8h4"), engine = null, onFeedback = {}, onBack = {})
            }
        }
        compose.onNode(hasContentDescription("Chess board. Black to move. Black at the bottom.")).assertExists()
        compose.onNodeWithText("Qh4#").assertExists()
    }

    @Test
    fun anUnreadablePositionSaysSoInsteadOfShowingTheStart() {
        compose.setContent {
            CtTheme { AnalysisScreen(startFen = "not a position", settings = AppSettings(), engine = null, onFeedback = {}, onBack = {}) }
        }
        compose.onNodeWithText("This position could not be opened").assertExists()
    }

    /** Scores the start as level with 1.e4 best, and any position with White's f-pawn on f3 as lost. */
    private class JudgingEngine : EngineService {
        override val status = MutableStateFlow(EngineStatus())
        override suspend fun bestMove(fen: String, movetimeMs: Int): MoveChoice? {
            val position = Position.fromFen(fen)
            val move = LegalMoveGenerator.generateLegalMoves(position).first()
            return MoveChoice.fromCoreMove(move, SanFormatter.format(position, move), 'p')
        }
        override suspend fun evaluate(fen: String, movetimeMs: Int): EngineEvaluation? = null
        override suspend fun analyse(fen: String, lines: Int, movetimeMs: Int): List<EngineLine> {
            val position = Position.fromFen(fen)
            val first = LegalMoveGenerator.generateLegalMoves(position).firstOrNull()?.uci ?: return emptyList()
            return when {
                fen == Position.STARTING_FEN -> listOf(EngineLine(1, listOf("e2e4"), 30), EngineLine(2, listOf("d2d4"), 25))
                "5P2" in fen -> listOf(EngineLine(1, listOf(first), -450))
                else -> listOf(EngineLine(1, listOf(first), 30))
            }
        }
        override suspend fun botMove(fen: String, elo: Int): MoveChoice? = bestMove(fen, 0)
        override suspend fun healthCheck(): EngineHealthReport? = null
    }

    @Test
    fun everyMoveIsJudgedAndATakeBackIsOffered() {
        compose.setContent {
            CtTheme(reduceMotion = true) {
                AnalysisScreen(startFen = Position.STARTING_FEN, settings = AppSettings(), line = listOf("f2f3"), engine = JudgingEngine(), onFeedback = {}, onBack = {})
            }
        }
        compose.onNodeWithText("Play a move to see how good it was.").assertExists()
        compose.onNode(hasContentDescription("Next move")).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Pawn to f3 is a blunder", substring = true).assertExists()
        compose.onNode(hasContentDescription("1. f3 Blunder")).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/explore_blunder.png")
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("Play a move to see how good it was.").assertExists()
    }

    /** From a game: it opens where the game was, on the player's side, and says whose move is whose. */
    @Test
    fun aGameOpensWhereItWasAndKnowsThePlayer() {
        val engine = JudgingEngine()
        compose.setContent {
            CtTheme(reduceMotion = true) {
                AnalysisScreen(
                    startFen = Position.STARTING_FEN, settings = AppSettings(), line = listOf("f2f3", "e7e5", "a2a3"), engine = engine, onFeedback = {}, onBack = {},
                    player = PieceColor.BLACK, openAt = 1,
                )
            }
        }
        compose.waitForIdle()
        compose.onNode(hasContentDescription("Chess board. Black to move. Black at the bottom.")).assertExists()
        compose.onNodeWithText("You play Black").assertExists()
        compose.onNodeWithText("Your opponent's pawn to f3 is a blunder").assertExists()
        compose.onNodeWithText("What the engine expects next").assertExists()
        compose.onNode(hasContentDescription("Next move")).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your pawn to e5", substring = true).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/explore_player.png")
    }

    /** The first quick answer shows at once; the line under it says a deeper look is still going on, then what came of it. */
    @Test
    fun theSearchSaysItIsStillGoingOnAndWhatChanged() {
        val deeper = CompletableDeferred<Unit>()
        var report: ((List<EngineLine>) -> Unit)? = null
        val engine = object : EngineService by JudgingEngine() {
            override suspend fun analyse(fen: String, lines: Int, movetimeMs: Int) = listOf(EngineLine(1, listOf("d2d4"), 20, depth = 8))
            override suspend fun analyseLive(fen: String, lines: Int, depth: Int, movetimeMs: Int, onProgress: (List<EngineLine>) -> Unit): List<EngineLine> {
                report = onProgress
                deeper.await()
                return listOf(EngineLine(1, listOf("e2e4", "e7e5"), 30, depth = 18))
            }
        }
        compose.setContent {
            CtTheme(reduceMotion = true) { AnalysisScreen(startFen = Position.STARTING_FEN, settings = AppSettings(), engine = engine, onFeedback = {}, onBack = {}) }
        }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("White's best move is pawn to d4.").assertExists()
        compose.onNodeWithText("Still checking for better, depth 8").assertExists()
        report!!(listOf(EngineLine(1, listOf("a2a3"), 0, depth = 3)))
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("White's best move is pawn to d4.").assertExists()
        report!!(listOf(EngineLine(1, listOf("e2e4"), 30, depth = 12)))
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("White's best move is pawn to e4.").assertExists()
        compose.onNodeWithText("Still checking for better, depth 12").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/explore_thinking.png")
        deeper.complete(Unit)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Checked to depth 18. First choice was d4").assertExists()
        compose.onNodeWithText("It takes space in the centre and opens a line for the bishop.").assertExists()
    }

    /** 1.e4 e5 2.Bc4 Nc6 3.Qh5 Nf6: the explanation gains that the mate was already threatened. */
    @Test
    fun aMissedThreatIsAddedOnceBothEnginesWereAsked() {
        val engine = object : EngineService by JudgingEngine() {
            override suspend fun analyse(fen: String, lines: Int, movetimeMs: Int): List<EngineLine> =
                if (Position.fromFen(fen).sideToMove == PieceColor.WHITE) listOf(EngineLine(1, listOf("h5f7"), mateInMoves = 1)) else listOf(EngineLine(1, listOf("g7g6", "h5f3"), 30))
            override suspend fun analyseWithin(fen: String, lines: Int, depth: Int, movetimeMs: Int) = analyse(fen, lines, movetimeMs)
            override suspend fun analyseLive(fen: String, lines: Int, depth: Int, movetimeMs: Int, onProgress: (List<EngineLine>) -> Unit) = analyse(fen, lines, movetimeMs)
        }
        compose.setContent {
            CtTheme(reduceMotion = true) {
                AnalysisScreen(startFen = "r1bqkbnr/pppp1ppp/2n5/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR b KQkq - 3 3", settings = AppSettings(), line = listOf("g8f6"), engine = engine, onFeedback = {}, onBack = {}, player = PieceColor.BLACK, openAt = 1)
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("It was already a threat before this move", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Your opponent was threatening queen takes f7, checkmate. This move does not stop that.").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/explore_threat.png")
    }

    @Test
    fun theDetailedLevelCanBeSwitchedOff() {
        var settings by mutableStateOf(AppSettings())
        compose.setContent {
            CtTheme(reduceMotion = true) {
                AnalysisScreen(startFen = Position.STARTING_FEN, settings = settings, line = listOf("f2f3"), engine = JudgingEngine(), onFeedback = {}, onBack = {}, openAt = 1, onDetailed = { settings = settings.copy(detailedReasons = it) })
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("How the game changed").assertExists()
        compose.onNode(hasContentDescription("More options")).performClick()
        compose.onNodeWithText("Simple explanations").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("How the game changed").assertDoesNotExist()
        compose.onNodeWithText("Pawn to f3 is a blunder").assertExists()
    }

    @Test
    fun theRouteCarriesThePlayerAndThePlace() {
        val uri = Uri.parse(AppRoutes.analysis(Position.STARTING_FEN, listOf("e2e4", "e7e5"), player = PieceColor.BLACK, at = 2))
        assertEquals("black", uri.getQueryParameter(AppRoutes.ANALYSIS_PLAYER_ARG))
        assertEquals("2", uri.getQueryParameter(AppRoutes.ANALYSIS_AT_ARG))
        assertEquals(null, Uri.parse(AppRoutes.analysis(fen)).getQueryParameter(AppRoutes.ANALYSIS_PLAYER_ARG))
    }

    @Test
    fun theEngineAnswersForItsSide() {
        compose.setContent {
            CtTheme(reduceMotion = true) {
                AnalysisScreen(startFen = Position.STARTING_FEN, settings = AppSettings(), engine = JudgingEngine(), onFeedback = {}, onBack = {}, engineSide = PieceColor.WHITE, engineElo = 1200)
            }
        }
        compose.waitForIdle()
        // White (the engine) moved first; Black's pieces are at the bottom for the player.
        compose.onNode(hasContentDescription("Chess board. Black to move. Black at the bottom.")).assertExists()
    }

    @Test
    fun theRouteCarriesTheEnginesSideAndStrength() {
        val uri = Uri.parse(AppRoutes.analysis(Position.STARTING_FEN, engineSide = "black", engineElo = null))
        assertEquals("black", uri.getQueryParameter(AppRoutes.ANALYSIS_ENGINE_ARG))
        assertEquals("0", uri.getQueryParameter(AppRoutes.ANALYSIS_ELO_ARG))
        assertEquals(null, Uri.parse(AppRoutes.analysis(fen)).getQueryParameter(AppRoutes.ANALYSIS_ENGINE_ARG))
    }
}
