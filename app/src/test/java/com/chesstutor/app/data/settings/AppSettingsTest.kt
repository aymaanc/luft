package com.chesstutor.app.data.settings

import com.chesstutor.app.design.Appearance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun emptyStorageGivesDefaults() {
        assertEquals(AppSettings(), AppSettingsCodec.decode(emptyMap()))
    }

    @Test
    fun encodeThenDecodeRoundTrips() {
        val custom = AppSettings(
            glass = true,
            soundEnabled = false,
            hapticsEnabled = false,
            showCoordinates = false,
            squareNames = true,
            showLegalDots = false,
            reduceMotion = true,
            autoQueen = true,
            boardOrientation = BoardOrientation.WHITE_ALWAYS_BOTTOM,
            liveGrades = true,
            liveReasons = true,
            detailedReasons = false,
            blunderGuard = true,
            confirmMoves = true,
            lockMatchLevel = true,
            openingGuide = true,
            guideOpenings = setOf("Italian Game", "Sicilian Defense: Najdorf Variation"),
            appearance = Appearance.DARK,
            playerName = "Kenny",
        )
        assertEquals(custom, AppSettingsCodec.decode(AppSettingsCodec.encode(custom)))
    }

    @Test
    fun aStoredNameIsTrimmedAndKeptShort() {
        val long = "  " + "x".repeat(40) + "  "
        assertEquals(AppSettingsCodec.MAX_PLAYER_NAME, AppSettingsCodec.decode(mapOf(AppSettingsCodec.PLAYER_NAME to long)).playerName.length)
        assertEquals("", AppSettingsCodec.decode(emptyMap()).playerName)
    }

    @Test
    fun theAppFollowsThePhonesLightOrDark() {
        val decoded = AppSettingsCodec.decode(emptyMap())
        assertEquals(Appearance.SYSTEM, decoded.appearance)
    }

    @Test
    fun appearanceIsStoredByNameAndUnknownNamesFallBack() {
        val encoded = AppSettingsCodec.encode(AppSettings(appearance = Appearance.LIGHT))
        assertEquals("LIGHT", encoded[AppSettingsCodec.APPEARANCE])
        listOf("", "NAVY", "baize", 3).forEach { stored ->
            val decoded = AppSettingsCodec.decode(mapOf(AppSettingsCodec.APPEARANCE to stored))
            assertEquals("stored value $stored", Appearance.SYSTEM, decoded.appearance)
        }
    }

    @Test
    fun encodedValuesAreOnlyBooleansAndStrings() {
        assertTrue(AppSettingsCodec.encode(AppSettings()).values.all { it is Boolean || it is String })
    }

    @Test
    fun corruptedValuesFallBackToDefaultsInsteadOfCrashing() {
        val decoded = AppSettingsCodec.decode(
            mapOf(
                AppSettingsCodec.SOUND to "yes",
                AppSettingsCodec.ORIENTATION to "UPSIDE_DOWN",
                AppSettingsCodec.REDUCE_MOTION to true,
                "some_old_key" to 42,
            )
        )
        assertTrue(decoded.soundEnabled)
        assertEquals(BoardOrientation.FOLLOW_SIDE, decoded.boardOrientation)
        assertTrue(decoded.reduceMotion)
    }

    /** Phones that ran an earlier build still have these saved. */
    @Test
    fun choicesTheAppNoLongerHasAreIgnored() {
        val old = mapOf("mascot_id" to "sage", "bot_chat" to "LOTS", "sound_pack" to "retro", "app_theme" to "SLATE", "board_theme_id" to "neon", "piece_set_id" to "fantasy")
        assertEquals(AppSettings(), AppSettingsCodec.decode(old))
        assertEquals(PlayerPicture.None, PlayerPicture.decode("coach:sage"))
    }

    @Test
    fun legacySoundSettingIsImportedOnlyOnce() = runBlocking {
        val store = InMemorySettingsStore()
        store.importLegacyOnce(soundEnabled = false)
        assertFalse(store.settings.first().soundEnabled)

        store.update { it.copy(soundEnabled = true) }
        store.importLegacyOnce(soundEnabled = false)
        assertTrue("A later import must not overwrite the player's choice", store.settings.first().soundEnabled)
    }
}
