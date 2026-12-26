package com.chesstutor.app.feature.play

import androidx.compose.ui.test.performScrollTo
import org.robolectric.RuntimeEnvironment
import androidx.compose.ui.test.onNodeWithContentDescription
import com.chesstutor.app.domain.game.TimeControl
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.isRoot
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.data.repository.InMemoryGameRepository
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.design.CtTheme
import com.chesstutor.app.domain.MoveChoice
import com.chesstutor.app.domain.bot.BotBrain
import com.chesstutor.app.domain.bot.BotRoster
import com.chesstutor.app.domain.game.GameRules
import com.chesstutor.app.domain.game.GameSetup
import com.chesstutor.app.domain.opening.OpeningTree
import com.chesstutor.app.engine.EngineEvaluation
import com.chesstutor.app.engine.EngineHealthReport
import com.chesstutor.app.engine.EngineLine
import com.chesstutor.app.engine.EngineService
import com.chesstutor.app.engine.EngineStatus
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The game page's own additions, on a five-inch screen, where room is shortest. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class PlayScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private class Engine : EngineService {
        var whiteScore = 0
        override val status: StateFlow<EngineStatus> = MutableStateFlow(EngineStatus())
        override suspend fun bestMove(fen: String, movetimeMs: Int): MoveChoice? = null
        override suspend fun evaluate(fen: String, movetimeMs: Int) = EngineEvaluation(centipawns = whiteScore)
        override suspend fun analyse(fen: String, lines: Int, movetimeMs: Int): List<EngineLine> =
            LegalMoveGenerator.generateLegalMoves(Position.fromFen(fen)).take(1).map { EngineLine(1, listOf(it.uci), whiteScore) }
        override suspend fun botMove(fen: String, elo: Int): MoveChoice? = null
        override suspend fun healthCheck(): EngineHealthReport? = null
    }

    private val scheduler = TestCoroutineScheduler()
    private val engine = Engine()
    private var rules = GameRules()
    private val game by lazy { BotGame(
        GameSetup(BotRoster.byId("wayne")!!.profile.copy(mistakeLevel = 0f), PieceColor.WHITE, rules),
        BotBrain(engine, Random(7)), engine, { tree }, InMemoryGameRepository(), CoroutineScope(StandardTestDispatcher(scheduler)),
        clock = { scheduler.currentTime }, random = Random(11),
    ) }

    private fun step(ms: Long) = compose.runOnIdle {
        scheduler.advanceTimeBy(ms)
        scheduler.runCurrent()
    }

    private fun play(uci: String) {
        compose.runOnIdle { game.session.onMove(LegalMoveGenerator.generateLegalMoves(game.session.game.position).first { it.uci == uci }) }
        step(1)
    }

    private var settings by mutableStateOf(AppSettings(liveGrades = true, openingGuide = true, guideOpenings = setOf("Italian Game")))

    private fun show() {
        compose.setContent {
            CtTheme(reduceMotion = true) {
                PlayScreen(
                    game, settings, onFeedback = {}, onRematch = {}, onAnalyse = { _, _, _ -> }, onBack = {},
                    onOpeningGuide = { on, names -> settings = settings.copy(openingGuide = on, guideOpenings = names) },
                    onLiveGrades = { settings = settings.copy(liveGrades = it) },
                    onLiveReasons = { settings = settings.copy(liveReasons = it) },
                    onBlunderGuard = { settings = settings.copy(blunderGuard = it) },
                )
            }
        }
        compose.runOnIdle { game.start() }
        step(1_000)
    }

    @Test
    fun theOverlaySaysWhoLeftAndFollowsAnotherOpening() {
        show()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_guide.png")
        play("e2e4")
        step(5_000)
        compose.onNodeWithText("Wayne left the opening.").assertExists()
        compose.onNodeWithText("Any opening").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_left_with_grades.png")
        compose.onNodeWithText("Any opening").performClick()
        step(100)
        compose.onNodeWithText("Wayne left the opening.").assertDoesNotExist()
        compose.onNodeWithText("Scandinavian Defense", substring = true).assertExists()
    }

    @Test
    fun aBlunderIsQuestionedWithoutTheAnswer() {
        settings = AppSettings(blunderGuard = true)
        show()
        engine.whiteScore = -900
        play("g2g4")
        compose.onNodeWithText("Looks like a blunder. Sure?").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_blunder_guard.png")
        compose.onNodeWithText("Put it back").performClick()
        compose.onNodeWithText("Looks like a blunder. Sure?").assertDoesNotExist()
        compose.onNodeWithText("Resign").assertExists()
    }

    private fun explained(picture: String) {
        settings = AppSettings(liveReasons = true)
        rules = GameRules(timeControl = TimeControl(600_000, 0))
        show()
        compose.onNodeWithText("Each move is explained here.").assertIsDisplayed()
        play("e2e4")
        step(5_000)
        engine.whiteScore = -900
        play("e1e2")
        step(5_000)
        compose.onNodeWithText("Your king to e2 is a blunder").assertIsDisplayed()
        compose.onNodeWithContentDescription("White's clock", substring = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$picture.png")
        // Looking back shows that move's own explanation.
        compose.onNodeWithText("e4").performScrollTo().performClick()
        step(100)
        compose.onNodeWithText("Your king to e2 is a blunder").assertDoesNotExist()
        compose.onNodeWithText("Your pawn to e4", substring = true).assertIsDisplayed()
    }

    @Test
    fun theMovesAreExplainedOnAShortScreen() = explained("play_reasons_short")

    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    @Test
    fun theMovesAreExplainedOnATallScreen() = explained("play_reasons_tall")

    @Config(qualifiers = "w360dp-h728dp-xhdpi", fontScale = 1.3f)
    @Test
    fun theMovesAreExplainedAtALargerTextSize() = explained("play_reasons_large")

    @Test
    fun clocksCapturesAndMovesAllFitAShortScreen() {
        settings = AppSettings(liveGrades = true)
        rules = GameRules(timeControl = TimeControl(600_000, 0))
        show()
        play("e2e4")
        step(5_000)
        play("e4d5")
        step(5_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_short_clock.png")
        // The strip centres on the latest move, so an earlier one may have scrolled out of view.
        compose.onNodeWithText("exd5").assertIsDisplayed().assertHeightIsAtLeast(12.dp)
    }

    @Test
    fun theClocksStayWhileAnOpeningIsChosen() {
        rules = GameRules(timeControl = TimeControl(600_000, 0))
        show()
        play("e2e4")
        step(5_000)
        compose.onNodeWithText("Any opening").assertIsDisplayed()
        compose.onNodeWithContentDescription("White's clock", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Black's clock", substring = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_short_clock_choice.png")
    }

    /** Many people set larger text; the clocks, the choice and the moves must still fit. */
    @Test
    fun theShortScreenHoldsWithLargerText() {
        RuntimeEnvironment.setFontScale(1.3f)
        rules = GameRules(timeControl = TimeControl(600_000, 0), evalBar = true)
        show()
        play("e2e4")
        step(5_000)
        compose.onNodeWithText("Any opening").assertIsDisplayed()
        compose.onNodeWithContentDescription("White's clock", substring = true).assertIsDisplayed()
        compose.onNodeWithText("d5").assertIsDisplayed().assertHeightIsAtLeast(12.dp)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_short_large_text.png")
        engine.whiteScore = -900
        settings = settings.copy(blunderGuard = true)
        compose.waitForIdle()
        play("d1g4")
        step(1_600)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_short_large_text_guard.png")
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun onATallerScreenTheBotStaysBesideTheChoice() {
        show()
        play("e2e4")
        step(5_000)
        compose.onNodeWithText("Any opening").assertIsDisplayed()
        compose.onNodeWithText("Wayne").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_left_tall.png")
    }

    @Test
    fun theSwitchesAreInOptions() {
        settings = AppSettings()
        show()
        compose.onNodeWithText("Options").performClick()
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/play_options.png")
        compose.onNodeWithText("Warn before a blunder").performClick()
        compose.onNodeWithText("Show opening moves").performClick()
        compose.runOnIdle { check(settings.blunderGuard && settings.openingGuide) }
        compose.onNodeWithText("Opening to follow").assertExists()
    }

    private companion object {
        val tree: OpeningTree by lazy { File("src/main/assets/openings.tsv.gz").inputStream().use(OpeningTree::fromStream) }
    }
}
