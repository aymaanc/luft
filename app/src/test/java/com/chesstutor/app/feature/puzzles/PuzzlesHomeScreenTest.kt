package com.chesstutor.app.feature.puzzles

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chesstutor.app.design.CtTheme
import com.chesstutor.app.domain.puzzle.PuzzleStats
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h900dp-xxhdpi")
class PuzzlesHomeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val state = PuzzlesHomeState(
        loading = false,
        stats = PuzzleStats(rating = 1248, solved = 80, solvedToday = true),
    )

    @Test
    fun homeShowsTheRatingPractiseAndItsTiles() {
        var practised = false
        var mistakes = false
        compose.setContent {
            CtTheme(reduceMotion = true) {
                PuzzlesHomeScreen(
                    state = state,
                    dueReviewCount = 3,
                    onPractise = { practised = true },
                    onOpenModes = {},
                    onReviewMistakes = { mistakes = true },
                )
            }
        }
        compose.onNodeWithText("1248").assertExists()
        compose.onNodeWithText("At your level, around 1248").assertExists()
        compose.onNodeWithText("Level", substring = false).assertDoesNotExist()
        compose.onRoot().captureRoboImage()

        compose.onNodeWithText("Practise").performClick()
        assertEquals(true, practised)
        compose.onNodeWithText("Mistakes to fix").performClick()
        assertEquals(true, mistakes)
    }

    @Test
    fun aMissingPackSaysSo() {
        compose.setContent {
            CtTheme {
                PuzzlesHomeScreen(state.copy(packAvailable = false), 0, {}, {}, {})
            }
        }
        compose.onNodeWithText("Puzzles are missing").assertExists()
    }
}
