package com.chesstutor.app.domain.account

import com.chesstutor.app.core.PieceColor

/**
 * Whose move is being talked about: the player's, the opponent's, or, when nobody on the board is
 * known to be the player, White's or Black's.
 */
class Voice(private val mover: PieceColor, private val player: PieceColor?) {
    private val mine = player == mover
    private fun side(color: PieceColor) = if (color == PieceColor.WHITE) "White" else "Black"

    /** Something of the mover's: "your knight", "your opponent's knight", "White's knight". */
    val whose: String = if (player == null) "${side(mover)}'s" else if (mine) "your" else "your opponent's"

    /** The mover as the start of a sentence: "You", "Your opponent", "White". */
    val who: String = if (player == null) side(mover) else if (mine) "You" else "Your opponent"

    /** The side facing the move, as the start of a sentence, and as its object. */
    val other: String = if (player == null) side(mover.opposite()) else if (mine) "Your opponent" else "You"
    val otherObject: String = if (player == null || mine) "them" else "you"

    /** The mover's own [piece] inside a sentence that is already about that side. */
    fun own(piece: String): String = "${if (player == null) "the" else if (mine) "your" else "their"} $piece"

    /** A piece the mover wins ("a knight", "your knight") or attacks ("the queen", "your queen"). */
    fun won(piece: String): String = "${if (player == null) "${side(mover.opposite())}'s" else if (mine) "a" else "your"} $piece"
    fun target(piece: String): String = "${if (player == null) "${side(mover.opposite())}'s" else if (mine) "the" else "your"} $piece"
}
