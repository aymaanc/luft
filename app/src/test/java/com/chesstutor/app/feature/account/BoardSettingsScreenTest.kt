package com.chesstutor.app.feature.account

import org.junit.Assert.assertTrue
import com.chesstutor.app.gallery.shootBoth
import com.chesstutor.app.gallery.GALLERY_PHONE
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.data.settings.BoardOrientation
import com.chesstutor.app.design.CtTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Board settings (step 1D): every control changes the saved settings. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xxhdpi")
class BoardSettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val isSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    private var settings by mutableStateOf(AppSettings())

    private fun show() {
        val actions = BoardSettingsActions(
            onShowCoordinates = { settings = settings.copy(showCoordinates = it) },
            onSquareNames = { settings = settings.copy(squareNames = it) },
            onShowLegalDots = { settings = settings.copy(showLegalDots = it) },
            onAutoQueen = { settings = settings.copy(autoQueen = it) },
            onOrientation = { settings = settings.copy(boardOrientation = it) },
        )
        compose.setContent { CtTheme { BoardSettingsScreen(settings = settings, actions = actions, onBack = {}) } }
    }

    @Test
    fun togglesFlipTheirSettings() {
        show()
        compose.onNode(hasText("Coordinates") and isSwitch).performScrollTo().assertIsOn().performClick()
        compose.onNode(hasText("White always at the bottom") and isSwitch).performScrollTo().assertIsOff().performClick()
        compose.onNode(hasText("Name every square") and isSwitch).performScrollTo().assertIsOff().performClick()
        compose.onNode(hasText("Move dots") and isSwitch).performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(settings.showCoordinates)
        assertFalse(settings.showLegalDots)
        assertTrue(settings.squareNames)
        assertEquals(BoardOrientation.WHITE_ALWAYS_BOTTOM, settings.boardOrientation)
        compose.onNode(hasText("Coordinates") and isSwitch).assertIsOff()
        // Sound, vibration and reduce motion are in Settings only.
        compose.onNode(hasText("Reduce motion")).assertDoesNotExist()
    }

    @Config(qualifiers = GALLERY_PHONE)
    @Test
    fun gallery() {
        compose.shootBoth("account", "08_board") { BoardSettingsScreen(settings = AppSettings(), actions = BoardSettingsActions({}, {}, {}, {}, {}), onBack = {}) }
    }
}
