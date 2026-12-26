package com.chesstutor.app.feature.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chesstutor.app.design.CtTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Play page at phone size. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class PlayMenuScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun thePlayPageListsEveryWayToPlay() {
        compose.setContent {
            CtTheme(reduceMotion = true) {
                PlayMenuScreen(PlayMenuActions(), onBack = {})
            }
        }
        compose.onNodeWithText("Bots").assertExists()
        compose.onNodeWithText("Custom game").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/play_menu.png")
        compose.onNodeWithText("On this phone").assertDoesNotExist()
        compose.onNodeWithText("Nearby").assertDoesNotExist()
        compose.onNodeWithText("Watch two bots").assertExists()
        compose.onNodeWithText("Chess960").assertDoesNotExist()
    }
}
