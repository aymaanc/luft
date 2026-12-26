package com.chesstutor.app.board

import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.data.settings.BoardOrientation

/**
 * The app's pieces. Luft ships one set, recorded in LICENSES.md; its source is in
 * `design/pieces/cburnett/`.
 */
enum class PieceSet(val id: String, val displayName: String, val credit: String) {
    CBURNETT("cburnett", "Classic", "Colin M.L. Burnett, GPLv2+");

    companion object {
        val DEFAULT = CBURNETT
    }
}

/**
 * Board colours (plan section 4.3), as plain ARGB values so they can be tested on the JVM.
 * Luft has one board. Coordinates are small text, so light and dark squares each have their
 * own ink; BoardThemeTest holds both to WCAG AA (4.5:1).
 */
enum class BoardColors(
    val id: String,
    val displayName: String,
    val light: Long,
    val dark: Long,
    val coordinateOnLight: Long,
    val coordinateOnDark: Long,
) {
    MONO("mono", "Mono", 0xFFEAD3AFL, 0xFFB3825AL, 0xFF5A3418L, 0xFF2A1708L);

    companion object {
        val DEFAULT = MONO
    }
}

/**
 * Translucent marks drawn over squares (design language section 2). Shared by every app and
 * board theme so meaning never changes: brass for the last move and the selection, a dark ink
 * for legal moves, red for check and mistakes, the move-grade colours for engine arrows.
 */
object BoardMarkColors {
    /** Brass at 48%. */
    const val LAST_MOVE = 0x7AD6AA4AL
    /** Brass at 66%. */
    const val SELECTED = 0xA8D6AA4AL
    /** A queued premove: a cool red at 55%, unlike any move already played. */
    const val PREMOVE = 0x8CC8504AL
    /** Dark ink at 26%: dots on empty squares, rings on captures. */
    const val LEGAL_DOT = 0x42281C0AL
    const val CHECK = 0xD9D9473BL
    /** The engine's best move: the "Best" grade green. */
    const val ARROW_BEST = 0xC72E8650L
    const val ARROW_HINT = 0xC7D6AA4AL
    /** Arrows the player draws: the "Brilliant" grade teal. */
    const val ARROW_USER = 0xC71C8AA3L
    /** Another good move: the "Great" grade blue. */
    const val ARROW_ALTERNATIVE = 0x994769CCL
    /** A wrong move in a puzzle, flashed on its target square: the "Blunder" red. */
    const val MISTAKE = 0xE6BF3728L
    /** Under a review's quality badge, so it stands out on any square. */
    const val BADGE_SHADOW = 0x66000000L
}

/** The colours and pieces every board is drawn with. */
data class BoardTheme(
    val colors: BoardColors = BoardColors.DEFAULT,
    val pieceSet: PieceSet = PieceSet.DEFAULT,
)

/**
 * Whether White sits at the bottom. The board faces the side you play (decision D2) unless
 * the player chose "White always at bottom".
 */
fun whiteAtBottom(orientation: BoardOrientation, playerSide: PieceColor): Boolean = when (orientation) {
    BoardOrientation.FOLLOW_SIDE -> playerSide == PieceColor.WHITE
    BoardOrientation.WHITE_ALWAYS_BOTTOM -> true
}
