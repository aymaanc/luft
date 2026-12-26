package com.chesstutor.app.data.settings

import com.chesstutor.app.board.BoardTheme
import com.chesstutor.app.design.Appearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Which side of the board is at the bottom. */
enum class BoardOrientation {
    /** The side you are playing is at the bottom (the default, decision D2). */
    FOLLOW_SIDE,
    /** White is always at the bottom. */
    WHITE_ALWAYS_BOTTOM,
}

/** How deeply Stockfish looks at each position of a game review (Settings > Engine). */
enum class ReviewDepth(val label: String, val detail: String, val depth: Int, val movetimeMs: Int) {
    FAST("Fast", "About a minute for a 40-move game, rougher grades", 16, 800),
    NORMAL("Normal", "About two minutes for a 40-move game", 18, 1_500),
    DEEP("Deep", "Up to six minutes for a 40-move game, the finest grades", 22, 4_000),
}

/**
 * Everything the player can set once and have applied everywhere (plan section 4).
 */
data class AppSettings(
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val showCoordinates: Boolean = true,
    /** Every square carries its own name (e4), for learning to read moves. */
    val squareNames: Boolean = false,
    val showLegalDots: Boolean = true,
    val reduceMotion: Boolean = false,
    /** Frosted glass across the app (D106): parked in D109 and not offered; kept so a later frosted look can return. */
    val glass: Boolean = false,
    /** Review the five newest games in the background (D93, D107). */
    val autoReview: Boolean = true,
    val autoQueen: Boolean = false,
    /** Grade each move on the board while a game is going. */
    val liveGrades: Boolean = false,
    /** Say what was good or bad about each move during a game, without naming better ones. */
    val liveReasons: Boolean = false,
    /** Explain moves in depth in Explore and reviews: how the game changed and the engine's lines told move by move. */
    val detailedReasons: Boolean = true,
    /** Ask before a move that looks like a blunder is played. */
    val blunderGuard: Boolean = false,
    /** Ask before every move, against taps on the wrong square. */
    val confirmMoves: Boolean = false,
    /** Keep Quick match at the level of its last game. */
    val lockMatchLevel: Boolean = false,
    /** Show the opening's next move during a game, for the chosen [guideOpenings] (none means any opening). */
    val openingGuide: Boolean = false,
    val guideOpenings: Set<String> = emptySet(),
    val boardOrientation: BoardOrientation = BoardOrientation.FOLLOW_SIDE,
    /** Game review depth (Settings > Engine). */
    val reviewDepth: ReviewDepth = ReviewDepth.NORMAL,
    /** Light, dark, or the phone's setting (D36). */
    val appearance: Appearance = Appearance.DEFAULT,
    /** What the app calls the player (D46); empty until they give a name. */
    val playerName: String = "",
    /** The player's picture as [PlayerPicture.encoded] (D52); empty until they choose one. */
    val playerPicture: String = "",
) {
    val picture: PlayerPicture get() = PlayerPicture.decode(playerPicture)

    val boardTheme: BoardTheme get() = BoardTheme()
}

/**
 * Converts [AppSettings] to and from a flat key/value map (the shape DataStore stores).
 * Decoding never throws: a missing, mistyped or unknown value falls back to its default,
 * so a corrupted preference can never crash the app.
 */
object AppSettingsCodec {
    const val SOUND = "sound_enabled"
    const val HAPTICS = "haptics_enabled"
    const val COORDINATES = "show_coordinates"
    const val SQUARE_NAMES = "square_names"
    const val LEGAL_DOTS = "show_legal_dots"
    const val REDUCE_MOTION = "reduce_motion"
    const val GLASS = "glass_look"
    const val AUTO_REVIEW = "auto_review"
    const val AUTO_QUEEN = "auto_queen"
    const val LIVE_GRADES = "live_grades"
    const val LIVE_REASONS = "live_reasons"
    const val DETAILED_REASONS = "detailed_reasons"
    const val BLUNDER_GUARD = "blunder_guard"
    const val CONFIRM_MOVES = "confirm_moves"
    const val LOCK_MATCH_LEVEL = "lock_match_level"
    const val OPENING_GUIDE = "opening_guide"
    const val GUIDE_OPENINGS = "guide_openings"
    const val ORIENTATION = "board_orientation"
    const val REVIEW_DEPTH = "review_depth"
    const val APPEARANCE = "appearance"
    const val PLAYER_NAME = "player_name"
    const val PLAYER_PICTURE = "player_picture"

    /** Marks that settings formerly kept elsewhere were copied in (see [SettingsStore]). */
    const val LEGACY_IMPORTED = "legacy_imported_v1"

    fun decode(values: Map<String, Any?>, defaults: AppSettings = AppSettings()): AppSettings {
        fun bool(key: String, fallback: Boolean) = values[key] as? Boolean ?: fallback
        val orientation = (values[ORIENTATION] as? String)
            ?.let { name -> BoardOrientation.entries.firstOrNull { it.name == name } }
            ?: defaults.boardOrientation
        return AppSettings(
            soundEnabled = bool(SOUND, defaults.soundEnabled),
            hapticsEnabled = bool(HAPTICS, defaults.hapticsEnabled),
            showCoordinates = bool(COORDINATES, defaults.showCoordinates),
            squareNames = bool(SQUARE_NAMES, defaults.squareNames),
            showLegalDots = bool(LEGAL_DOTS, defaults.showLegalDots),
            reduceMotion = bool(REDUCE_MOTION, defaults.reduceMotion),
            glass = bool(GLASS, defaults.glass),
            autoReview = bool(AUTO_REVIEW, defaults.autoReview),
            autoQueen = bool(AUTO_QUEEN, defaults.autoQueen),
            liveGrades = bool(LIVE_GRADES, defaults.liveGrades),
            liveReasons = bool(LIVE_REASONS, defaults.liveReasons),
            detailedReasons = bool(DETAILED_REASONS, defaults.detailedReasons),
            blunderGuard = bool(BLUNDER_GUARD, defaults.blunderGuard),
            confirmMoves = bool(CONFIRM_MOVES, defaults.confirmMoves),
            lockMatchLevel = bool(LOCK_MATCH_LEVEL, defaults.lockMatchLevel),
            openingGuide = bool(OPENING_GUIDE, defaults.openingGuide),
            guideOpenings = (values[GUIDE_OPENINGS] as? String).orEmpty().split('\n').filterTo(LinkedHashSet()) { it.isNotBlank() },
            boardOrientation = orientation,
            reviewDepth = (values[REVIEW_DEPTH] as? String)?.let { name -> ReviewDepth.entries.firstOrNull { it.name == name } } ?: defaults.reviewDepth,
            appearance = Appearance.fromName(values[APPEARANCE] as? String),
            playerName = (values[PLAYER_NAME] as? String).orEmpty().trim().take(MAX_PLAYER_NAME),
            playerPicture = (values[PLAYER_PICTURE] as? String).orEmpty(),
        )
    }

    /** Booleans and strings only, so every value maps onto a DataStore key type. */
    fun encode(settings: AppSettings): Map<String, Any> = linkedMapOf(
        SOUND to settings.soundEnabled,
        HAPTICS to settings.hapticsEnabled,
        COORDINATES to settings.showCoordinates,
        SQUARE_NAMES to settings.squareNames,
        LEGAL_DOTS to settings.showLegalDots,
        REDUCE_MOTION to settings.reduceMotion,
        GLASS to settings.glass,
        AUTO_REVIEW to settings.autoReview,
        AUTO_QUEEN to settings.autoQueen,
        LIVE_GRADES to settings.liveGrades,
        LIVE_REASONS to settings.liveReasons,
        DETAILED_REASONS to settings.detailedReasons,
        BLUNDER_GUARD to settings.blunderGuard,
        CONFIRM_MOVES to settings.confirmMoves,
        LOCK_MATCH_LEVEL to settings.lockMatchLevel,
        OPENING_GUIDE to settings.openingGuide,
        GUIDE_OPENINGS to settings.guideOpenings.joinToString("\n"),
        ORIENTATION to settings.boardOrientation.name,
        REVIEW_DEPTH to settings.reviewDepth.name,
        APPEARANCE to settings.appearance.name,
        PLAYER_NAME to settings.playerName,
        PLAYER_PICTURE to settings.playerPicture,
    )

    const val MAX_PLAYER_NAME = 24
}

/** Where [AppSettings] live. The app uses DataStore; tests and previews use memory. */
interface SettingsStore {
    val settings: Flow<AppSettings>

    suspend fun update(transform: (AppSettings) -> AppSettings)

    /**
     * Copies the sound setting from the old learning profile, once. After that the profile
     * value is ignored, so a later change made here is never overwritten.
     */
    suspend fun importLegacyOnce(soundEnabled: Boolean)
}

class InMemorySettingsStore(initial: AppSettings = AppSettings()) : SettingsStore {
    private val state = MutableStateFlow(initial)
    private var legacyImported = false

    override val settings: StateFlow<AppSettings> = state.asStateFlow()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        state.update(transform)
    }

    override suspend fun importLegacyOnce(soundEnabled: Boolean) {
        if (legacyImported) return
        legacyImported = true
        state.update { it.copy(soundEnabled = soundEnabled) }
    }
}
