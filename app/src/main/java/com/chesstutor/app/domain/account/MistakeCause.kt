package com.chesstutor.app.domain.account

import com.chesstutor.app.core.Square
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.Move
import com.chesstutor.app.core.Piece
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.PieceType
import com.chesstutor.app.core.Position
import com.chesstutor.app.domain.TacticalAnalysis
import kotlin.math.abs

/** Why a move was an error, for the review's explanation and the weakness coach. */
enum class MistakeCause(val label: String) {
    MISSED_MATE("Missed checkmates"),
    ALLOWED_MATE("Allowing checkmate"),
    HUNG_PIECE("Leaving pieces to be taken"),
    ALLOWED_FORK("Walking into forks"),
    MISSED_CAPTURE("Missing free pieces"),
    ENDGAME_SLIP("Endgame technique"),
    UNCLEAR("Other slips"),
}

/** A [cause] with what the explanation needs: the piece concerned, and for a fork the piece giving it and its targets. */
data class MistakeReason(
    val cause: MistakeCause,
    val piece: PieceType? = null,
    /** The piece was already loose before the move, which did nothing about it. */
    val alreadyLoose: Boolean = false,
    val forker: PieceType? = null,
    val targets: List<PieceType> = emptyList(),
    val mateIn: Int? = null,
)

/**
 * Names the cause of an error from the board and the engine's own lines. A cause is given only
 * when both agree: a piece counts as lost only if it can be taken at a profit and the engine's
 * line does lose it. Anything else is [MistakeCause.UNCLEAR], and nothing specific is said
 * beyond a pawn that is plainly lost.
 */
object MistakeCauses {
    /** At least about a minor piece, so a loose pawn is not called a hung piece. */
    private const val PIECE_CP = 200
    private const val PAWN_CP = 100

    /** [before] and [after] are the engine's views of the position the move was played from and the one it led to. */
    fun of(move: ReviewedMove, before: PlyEval?, after: PlyEval?): MistakeReason? {
        if (!move.quality.isError) return null
        val start = Position.tryFromFen(move.fenBefore).getOrNull() ?: return null
        val played = legal(start, move.uci) ?: return null
        val end = LegalMoveGenerator.makeMove(start, played)
        val mover = move.mover
        // What the move itself took: losing a bishop for the knight it just captured is a trade.
        val paid = capturedBy(start, played)?.let { TacticalAnalysis.pieceValue(it.type) } ?: 0
        val mateBefore = before?.let { SideScore.of(it, mover).mate }
        val mateAfter = after?.let { SideScore.of(it, mover).mate }
        return when {
            mateBefore != null && mateBefore > 0 && (mateAfter == null || mateAfter < 0) -> MistakeReason(MistakeCause.MISSED_MATE, mateIn = mateBefore)
            mateAfter != null && mateAfter < 0 && (mateBefore == null || mateBefore > 0) -> MistakeReason(MistakeCause.ALLOWED_MATE, mateIn = abs(mateAfter))
            else -> hungPiece(start, end, after, paid)
                ?: fork(end, after, paid)
                ?: missedCapture(start, played, before)
                ?: MistakeReason(
                    cause = if (move.phase == GamePhase.ENDGAME) MistakeCause.ENDGAME_SLIP else MistakeCause.UNCLEAR,
                    piece = PieceType.PAWN.takeIf { losesPawn(end, after, paid) },
                )
        }
    }

    private fun hungPiece(start: Position, end: Position, after: PlyEval?, paid: Int): MistakeReason? {
        val reply = after?.bestMove?.let { legal(end, it) } ?: return null
        val taken = capturedBy(end, reply)?.type ?: return null
        val opponent = end.sideToMove
        if (TacticalAnalysis.staticExchangeEvaluation(end, reply.to, opponent) < PIECE_CP) return null
        if (gain(end, line(after), plies = 2) - paid < PIECE_CP) return null
        val loose = start.pieceAt(reply.to) == end.pieceAt(reply.to) &&
            TacticalAnalysis.findHangingPieces(start, opponent.opposite()).any { it.square == reply.to.algebraic && it.netLossCp >= PIECE_CP }
        return MistakeReason(MistakeCause.HUNG_PIECE, piece = taken, alreadyLoose = loose)
    }

    private fun losesPawn(end: Position, after: PlyEval?, paid: Int): Boolean {
        val reply = after?.bestMove?.let { legal(end, it) } ?: return false
        return capturedBy(end, reply)?.type == PieceType.PAWN &&
            TacticalAnalysis.staticExchangeEvaluation(end, reply.to, end.sideToMove) >= PAWN_CP &&
            gain(end, line(after), plies = 2) - paid >= PAWN_CP
    }

    /** The reply attacks two things at once, and the engine's line then takes one of them. */
    private fun fork(end: Position, after: PlyEval?, paid: Int): MistakeReason? {
        val line = after?.let(::line) ?: return null
        val reply = line.getOrNull(0)?.let { legal(end, it) } ?: return null
        val forked = LegalMoveGenerator.makeMove(end, reply)
        val forker = forked.pieceAt(reply.to) ?: return null
        val targets = forkSquares(forked, reply.to)
        if (targets.size < 2) return null
        val escape = line.getOrNull(1)?.let { legal(forked, it) } ?: return null
        val escaped = LegalMoveGenerator.makeMove(forked, escape)
        val take = line.getOrNull(2)?.let { legal(escaped, it) } ?: return null
        if (take.from != reply.to || take.to !in targets || gain(end, line, plies = 4) - paid < PIECE_CP) return null
        return MistakeReason(MistakeCause.ALLOWED_FORK, forker = forker.type, targets = targets.mapNotNull { forked.pieceAt(it)?.type }.sortedByDescending(TacticalAnalysis::pieceValue))
    }

    private fun forkSquares(position: Position, at: Square): List<Square> {
        val forker = position.pieceAt(at) ?: return emptyList()
        val own = TacticalAnalysis.pieceValue(forker.type)
        return TacticalAnalysis.getSquaresAttackedByPieceAt(position, at).filter { square ->
            val target = position.pieceAt(square)?.takeIf { it.color != forker.color } ?: return@filter false
            val value = TacticalAnalysis.pieceValue(target.type)
            value > own || (value >= PIECE_CP && TacticalAnalysis.getAttackers(position, square, target.color).isEmpty())
        }
    }

    /** What the piece on [at] attacks that is worth attacking, the most valuable first. */
    internal fun forkTargets(position: Position, at: Square): List<PieceType> =
        forkSquares(position, at).mapNotNull { position.pieceAt(it)?.type }.sortedByDescending(TacticalAnalysis::pieceValue)

    private fun missedCapture(start: Position, played: Move, before: PlyEval?): MistakeReason? {
        val best = before?.bestMove?.let { legal(start, it) } ?: return null
        val taken = capturedBy(start, best)?.type ?: return null
        if (played.to == best.to) return null
        if (TacticalAnalysis.staticExchangeEvaluation(start, best.to, start.sideToMove) < PIECE_CP) return null
        if (gain(start, line(before), plies = 2) < PIECE_CP) return null
        return MistakeReason(MistakeCause.MISSED_CAPTURE, piece = taken)
    }

    private fun line(eval: PlyEval): List<String> = eval.line.ifEmpty { listOf(eval.bestMove) }

    /**
     * What the side to move wins, in centipawns, over the first [plies] of [line]. A capture on the
     * last ply looked at is checked for a recapture on that square, so an even trade is not a win.
     */
    internal fun gain(from: Position, line: List<String>, plies: Int): Int {
        val side = from.sideToMove
        var position = from
        var last: Move? = null
        for (uci in line.take(plies)) {
            val move = legal(position, uci) ?: break
            position = LegalMoveGenerator.makeMove(position, move)
            last = move
        }
        val won = material(position, side) - material(from, side)
        val exposed = last != null && position.sideToMove != side
        return if (exposed) won - TacticalAnalysis.staticExchangeEvaluation(position, last!!.to, position.sideToMove).coerceAtLeast(0) else won
    }

    internal fun material(position: Position, side: PieceColor): Int = position.squares.sumOf { piece ->
        if (piece == null || piece.type == PieceType.KING) 0
        else TacticalAnalysis.pieceValue(piece.type) * (if (piece.color == side) 1 else -1)
    }

    private fun capturedBy(position: Position, move: Move): Piece? = position.pieceAt(move.to)?.takeIf { it.color != position.sideToMove }

    internal fun legal(position: Position, uci: String): Move? = LegalMoveGenerator.generateLegalMoves(position).firstOrNull { it.uci == uci }
}
