package com.chesstutor.app.feature.account

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chesstutor.app.data.repository.InMemoryGameRepository
import com.chesstutor.app.design.CtTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class ImportScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val pgn = "[White \"Ann\"]\n[Black \"Bob\"]\n\n1. e4 e5 1-0\n\n[White \"Cat\"]\n[Black \"Ann\"]\n\n1. d4 d5 *\n\n" +
        "[White \"Cat\"]\n[Black \"Dan\"]\n\n1. c4 *\n\n[White \"Ann\"]\n[Black \"Eve\"]\n\n1. e5 *"

    @Test
    fun pastedGamesAreReadChosenAndSavedOnce() {
        val repository = InMemoryGameRepository()
        val model = ImportViewModel(repository, worker = Dispatchers.Main, clock = { 5 })
        var reviewed = false
        compose.setContent {
            val state by model.state.collectAsState()
            CtTheme(reduceMotion = true) {
                ImportScreen(state, onText = { t -> model.read { t } }, onFile = {}, onSave = model::save, onReview = { reviewed = true }, onAgain = model::again, onBack = {})
            }
        }
        compose.onNodeWithContentDescription("Or paste games here").performTextInput(pgn)
        compose.onNodeWithText("Read these games").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("3 games found").assertExists()
        compose.onNodeWithText("1 game without Ann will be left out.").assertExists()
        compose.onNodeWithText("4. Ann vs Eve: White's move 1 could not be read.").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/import_choose.png")
        compose.onNodeWithText("Add 2 games").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("2 games added").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/import_done.png")
        compose.onNodeWithText("Review the newest 2 now").performClick()
        assertTrue(reviewed)
        assertEquals(setOf("white", "black"), runBlocking { repository.observeGames().first() }.map { it.userColor }.toSet())

        compose.runOnIdle { model.again(); model.read { pgn } }
        compose.waitForIdle()
        compose.onNodeWithText("Add 2 games").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Nothing new").assertExists()
        compose.onNodeWithText("2 games were already here.").assertExists()
    }

    @Test
    fun aFileThatCannotBeReadSaysSo() {
        val model = ImportViewModel(InMemoryGameRepository(), worker = Dispatchers.Main)
        compose.setContent {
            val state by model.state.collectAsState()
            CtTheme(reduceMotion = true) { ImportScreen(state, {}, {}, {}, {}, {}, {}) }
        }
        compose.runOnIdle { model.read { null } }
        compose.onNodeWithText("That file could not be read", substring = true).assertExists()
        compose.runOnIdle { model.read { "" } }
        compose.onNodeWithText("No games were found in it.").assertExists()
        assertNull(ImportViewModel.textOf(ByteArray(ImportViewModel.MAX_BYTES + 1).inputStream()))
        assertEquals("1. e4", ImportViewModel.textOf("1. e4".byteInputStream()))
    }
}
