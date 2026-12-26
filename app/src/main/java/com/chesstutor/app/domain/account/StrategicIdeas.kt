package com.chesstutor.app.domain.account

import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.Move
import com.chesstutor.app.core.Piece
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.PieceType
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.Square
import com.chesstutor.app.domain.TacticalAnalysis
import kotlin.math.abs
import kotlin.math.max

/**
 * The strategic side of a quiet move: patterns that can be read off the board and that this very
 * move brought about. Words follow "it", as in [MoveIdeas]. Whether the move is any good is the
 * engine's word, so [gains] is for sound moves and [harms] for errors.
 */
internal object StrategicIdeas {
    private const val PAWN_CP = 100
    private const val FEW_SQUARES = 1
    private const val ROOM_BEFORE = 3
    private const val BLOCKED_BY = 3
    private const val ENDGAME = 0.35
    private const val WIDE_GAP = 3
    private const val LASTING_GAP = 2

    /** What a sound move by the piece now on [move]'s square improved, the most telling first. */
    fun gains(start: Position, end: Position, move: Move, piece: Piece, voice: Voice): List<String> {
        val color = piece.color
        val rank = relative(move.to.rank, color)
        val rook = piece.type == PieceType.ROOK && !move.isCastling
        return listOfNotNull(
            "puts ${voice.own("knight")} on a strong square, where no pawn can chase it away".takeIf {
                piece.type == PieceType.KNIGHT && rank in 3..5 && pawnGuards(end, move.to, color) && !pawnCanAttack(end, move.to, color.opposite())
            },
            "brings ${voice.own("rook")} to the seventh rank, where it attacks from behind".takeIf { rook && rank == 6 && relative(move.from.rank, color) != 6 && seventhMatters(end, color) },
            shutsIn(start, end, color, voice),
            "blocks ${voice.target("passed pawn")}".takeIf { piece.type != PieceType.PAWN && blocksPasser(end, move.to, color) },
            if (rook) rookFile(start, end, move, color, voice) else null,
            "gives ${voice.own("king")} an escape square".takeIf { piece.type == PieceType.PAWN && escape(start, end, color) },
            if (piece.type == PieceType.PAWN) keepsOut(start, end, move, color, voice) else null,
            "connects ${voice.own("rooks")}".takeIf { piece.type != PieceType.ROOK && piece.type != PieceType.KING && rooksConnected(end, color) && !rooksConnected(start, color) },
            "brings ${voice.own("king")} towards the centre, where it is strong in an endgame".takeIf {
                piece.type == PieceType.KING && !move.isCastling && !LegalMoveGenerator.isKingInCheck(start) && end.squares.none { it?.type == PieceType.QUEEN } && MoveInsights.middlegame(end) < ENDGAME && fromCentre(move.to) < fromCentre(move.from)
            },
        )
    }

    /** What a poor move damaged. */
    fun harms(start: Position, end: Position, move: Move, piece: Piece, voice: Voice): List<String> {
        val color = piece.color
        return listOfNotNull(
            "gives up the right to castle".takeIf { !move.isCastling && (piece.type == PieceType.KING || piece.type == PieceType.ROOK) && mayCastle(start, color) && !mayCastle(end, color) },
            "leaves ${voice.own(name(piece))} on ${move.to.algebraic} with almost no safe squares".takeIf {
                piece.type != PieceType.PAWN && piece.type != PieceType.KING && relative(move.to.rank, color) != 0 &&
                    safeSquares(start, color)?.get(move.from)?.let { it >= ROOM_BEFORE } == true && safeSquares(end, color)?.let { (it[move.to] ?: 0) <= FEW_SQUARES } == true
            },
            if (piece.type == PieceType.PAWN) blocksBishop(start, end, color, voice) else null,
        )
    }

    /** The piece of [color] with the fewest squares to go to, when it has [FEW_SQUARES] or none: "the bishop on c8". */
    fun leastActive(position: Position, color: PieceColor): String? = pieces(position, color)
        .filter { (_, p) -> p.type == PieceType.KNIGHT || p.type == PieceType.BISHOP || p.type == PieceType.ROOK }
        .map { (at, p) -> Triple(at, p, reach(position, at)) }
        .filter { it.third <= FEW_SQUARES }
        // A piece still in its box is the usual one; a knight or bishop is easier to help than a rook.
        .minWithOrNull(compareBy({ it.third }, { it.second.type == PieceType.ROOK }))
        ?.let { (at, p, _) -> "${name(p)} on ${at.algebraic}" }

    /** A piece with clearly more or less room after the played move than after the better one. */
    data class Contrast(val piece: PieceType, val at: Square, val own: Boolean, val now: Int, val instead: Int)

    /**
     * The widest such difference between [played] and [better], both positions after a move from the
     * same start. It must work against the mover, on a piece neither move touched, and still be there
     * when the engine's lines ([laterPlayed], [laterBetter]) have gone on.
     */
    fun contrast(played: Position, better: Position, laterPlayed: Position, laterBetter: Position, mover: PieceColor): Contrast? {
        val against = widest(played, better, laterPlayed, laterBetter, mover) ?: return null
        // Half the truth misleads: 1.e4 leaves one bishop shut in where 1.d4 would not, but it lets the other one out.
        val inFavour = widest(better, played, better, played, mover)
        return against.takeIf { inFavour == null || abs(inFavour.instead - inFavour.now) < abs(against.instead - against.now) - 1 }
    }

    private fun widest(played: Position, better: Position, laterPlayed: Position, laterBetter: Position, mover: PieceColor): Contrast? =
        listOf(mover, mover.opposite()).flatMap { color ->
            val (now, instead, nowLater, insteadLater) = listOf(played, better, laterPlayed, laterBetter).map { safeSquares(it, color) ?: return@flatMap emptyList() }
            val sign = if (color == mover) 1 else -1
            pieces(played, color).filter { (at, p) ->
                p.type != PieceType.PAWN && p.type != PieceType.KING && listOf(better, laterPlayed, laterBetter).all { it.pieceAt(at) == p } &&
                    sign * ((instead[at] ?: 0) - (now[at] ?: 0)) >= WIDE_GAP && sign * ((insteadLater[at] ?: 0) - (nowLater[at] ?: 0)) >= LASTING_GAP
            }.map { (at, p) -> Contrast(p.type, at, color == mover, now[at] ?: 0, instead[at] ?: 0) }
        }.maxByOrNull { abs(it.instead - it.now) }

    // ------------------------------------------------------------------ pawns

    private fun pawnAt(position: Position, file: Int, rank: Int, color: PieceColor): Boolean =
        file in 0..7 && rank in 0..7 && position.pieceAt(file, rank)?.let { it.type == PieceType.PAWN && it.color == color } == true

    private fun forward(color: PieceColor) = if (color == PieceColor.WHITE) 1 else -1

    private fun pawnGuards(position: Position, at: Square, color: PieceColor): Boolean =
        listOf(-1, 1).any { pawnAt(position, at.file + it, at.rank - forward(color), color) }

    /** Whether a pawn of [color] attacks [at] or could walk up to where it does. */
    private fun pawnCanAttack(position: Position, at: Square, color: PieceColor): Boolean = listOf(-1, 1).any { side ->
        generateSequence(at.rank - forward(color)) { it - forward(color) }.takeWhile { it in 0..7 }.any { pawnAt(position, at.file + side, it, color) }
    }

    private fun isPassed(position: Position, at: Square, color: PieceColor): Boolean =
        generateSequence(at.rank + forward(color)) { it + forward(color) }.takeWhile { it in 0..7 }
            .none { rank -> (at.file - 1..at.file + 1).any { pawnAt(position, it, rank, color.opposite()) } }

    private fun blocksPasser(end: Position, at: Square, color: PieceColor): Boolean {
        val rank = at.rank + forward(color)
        return pawnAt(end, at.file, rank, color.opposite()) && relative(rank, color.opposite()) >= 3 && isPassed(end, Square.of(at.file, rank), color.opposite())
    }

    /** "keeps the bishop off g4": a square an enemy knight or bishop could safely go to in the mover's half, until this pawn covered it. */
    private fun keepsOut(start: Position, end: Position, move: Move, color: PieceColor, voice: Voice): String? {
        val before = moves(start, color.opposite()) ?: return null
        val rank = move.to.rank + forward(color)
        return listOf(-1, 1).filter { move.to.file + it in 0..7 && rank in 0..7 }.map { Square.of(move.to.file + it, rank) }.firstNotNullOfOrNull { square ->
            if (relative(square.rank, color) !in 2..4 || end.pieceAt(square) != null) return@firstNotNullOfOrNull null
            val visitor = before.firstOrNull { m ->
                m.to == square && start.pieceAt(m.from)?.type.let { it == PieceType.KNIGHT || it == PieceType.BISHOP } && isSafe(start, m, color.opposite())
            } ?: return@firstNotNullOfOrNull null
            "keeps ${voice.target(name(start.pieceAt(visitor.from)!!))} off ${square.algebraic}".takeUnless { isSafe(end, visitor, color.opposite()) }
        }
    }

    // ------------------------------------------------------------------ rooks and kings

    private fun seventhMatters(end: Position, color: PieceColor): Boolean {
        val rank = if (color == PieceColor.WHITE) 6 else 1
        val last = if (color == PieceColor.WHITE) 7 else 0
        return (0..7).any { pawnAt(end, it, rank, color.opposite()) } || (0..7).any { end.pieceAt(it, last)?.let { p -> p.type == PieceType.KING && p.color != color } == true }
    }

    private fun rookFile(start: Position, end: Position, move: Move, color: PieceColor, voice: Voice): String? {
        val at = move.to
        if (at.file == move.from.file) return null
        for (step in listOf(1, -1)) {
            val met = generateSequence(at.rank + step) { it + step }.takeWhile { it in 0..7 }.firstOrNull { end.pieceAt(at.file, it) != null } ?: continue
            val piece = end.pieceAt(at.file, met)!!
            val square = Square.of(at.file, met)
            if (piece.type == PieceType.PAWN && isPassed(end, square, piece.color) && step == forward(piece.color) && relative(met, piece.color) >= 3) {
                return "puts a rook behind ${if (piece.color == color) voice.own("passed pawn") else voice.target("passed pawn")}"
            }
            if (piece.type == PieceType.ROOK && piece.color == color && (0..7).none { pawnAt(end, at.file, it, color) }) return "doubles ${voice.own("rooks")} on the ${'a' + at.file}-file"
        }
        val clear = { p: Position, file: Int -> (0..7).none { pawnAt(p, file, it, color) } }
        return "puts a rook on a file with none of ${voice.own("pawns")} in the way".takeIf { clear(end, at.file) && !clear(start, move.from.file) }
    }

    /** A king that was boxed in on its first rank, and no longer is. */
    private fun escape(start: Position, end: Position, color: PieceColor): Boolean {
        val king = pieces(start, color).firstOrNull { it.second.type == PieceType.KING }?.first ?: return false
        // Boxed in matters where the king has castled and something can give mate along the rank.
        if (relative(king.rank, color) != 0 || king.file in 3..4) return false
        if (pieces(start, color.opposite()).none { it.second.type == PieceType.ROOK || it.second.type == PieceType.QUEEN }) return false
        fun way(position: Position) = (king.file - 1..king.file + 1).filter { it in 0..7 }.map { Square.of(it, king.rank + forward(color)) }
            .any { position.pieceAt(it)?.color != color && TacticalAnalysis.getAttackers(position, it, color.opposite()).isEmpty() }
        return !way(start) && way(end)
    }

    private fun rooksConnected(position: Position, color: PieceColor): Boolean {
        val home = if (color == PieceColor.WHITE) 0 else 7
        val files = (0..7).filter { position.pieceAt(it, home)?.let { p -> p.type == PieceType.ROOK && p.color == color } == true }
        return files.size == 2 && (files[0] + 1 until files[1]).all { position.pieceAt(it, home) == null }
    }

    private fun mayCastle(position: Position, color: PieceColor): Boolean =
        position.castlingRights.let { if (color == PieceColor.WHITE) it.whiteKingside || it.whiteQueenside else it.blackKingside || it.blackQueenside }

    // ------------------------------------------------------------------ room to move

    /** An enemy piece away from home that had room, and now has almost no safe square. */
    private fun shutsIn(start: Position, end: Position, color: PieceColor, voice: Voice): String? {
        val other = color.opposite()
        val after = safeSquares(end, other) ?: return null
        val tight = pieces(end, other).filter { (at, p) ->
            p.type != PieceType.PAWN && p.type != PieceType.KING && relative(at.rank, other) != 0 && start.pieceAt(at) == p && (after[at] ?: 0) <= FEW_SQUARES
        }
        if (tight.isEmpty()) return null
        val before = safeSquares(start, other) ?: return null
        val (at, piece) = tight.firstOrNull { (before[it.first] ?: 0) >= ROOM_BEFORE } ?: return null
        return "leaves ${voice.target(name(piece))} on ${at.algebraic} with almost no safe squares"
    }

    private fun blocksBishop(start: Position, end: Position, color: PieceColor, voice: Voice): String? =
        pieces(end, color).firstOrNull { (at, p) -> p.type == PieceType.BISHOP && start.pieceAt(at) == p && reach(start, at) - reach(end, at) >= BLOCKED_BY }
            ?.let { "blocks ${voice.own("bishop")} on ${it.first.algebraic}" }

    /** How many moves each piece of [color] has that do not lose it. Null while that side is in check. */
    private fun safeSquares(position: Position, color: PieceColor): Map<Square, Int>? =
        moves(position, color)?.filter { isSafe(position, it, color) }?.groupingBy { it.from }?.eachCount()

    /** The moves [color] would have, were it to move. */
    private fun moves(position: Position, color: PieceColor): List<Move>? =
        asTurnOf(position, color).takeUnless { LegalMoveGenerator.isKingInCheck(it) }?.let(LegalMoveGenerator::generateLegalMoves)

    private fun isSafe(position: Position, move: Move, color: PieceColor): Boolean {
        val end = LegalMoveGenerator.makeMove(asTurnOf(position, color), move)
        val taken = position.pieceAt(move.to)?.let { TacticalAnalysis.pieceValue(it.type) } ?: 0
        return TacticalAnalysis.staticExchangeEvaluation(end, move.to, color.opposite()) - taken < PAWN_CP
    }

    private fun asTurnOf(position: Position, color: PieceColor) = if (position.sideToMove == color) position else position.copy(sideToMove = color, enPassantSquare = null)

    private fun reach(position: Position, at: Square): Int {
        val piece = position.pieceAt(at) ?: return 0
        return TacticalAnalysis.getSquaresAttackedByPieceAt(position, at).count { position.pieceAt(it)?.color != piece.color }
    }

    // ------------------------------------------------------------------ small things

    private fun pieces(position: Position, color: PieceColor): List<Pair<Square, Piece>> =
        (0..63).map { Square.of(it % 8, it / 8) }.mapNotNull { at -> position.pieceAt(at)?.takeIf { it.color == color }?.let { at to it } }

    /** A rank as [color] counts it, its own first rank being 0. */
    private fun relative(rank: Int, color: PieceColor) = if (color == PieceColor.WHITE) rank else 7 - rank

    /** Steps from the four centre squares. */
    private fun fromCentre(at: Square) = max(abs(2 * at.file - 7), abs(2 * at.rank - 7)) / 2

    private fun name(piece: Piece) = MoveIdeas.pieceName(piece.type)
}
