package com.chesstutor.app.core

/** Chess960 positions (from a pasted FEN): the board and Stockfish castle them their own way. */
object Chess960 {
    /** True when [fen] is a Chess960 position (its castling names the rooks' files). */
    fun isChess960(fen: String): Boolean = fen.split(' ').getOrNull(2)?.any { it.lowercaseChar() in 'a'..'h' } == true
}
