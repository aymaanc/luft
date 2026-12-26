package com.chesstutor.app.domain.account

import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.Move
import com.chesstutor.app.core.Piece
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.PieceType
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.SanFormatter
import com.chesstutor.app.core.Square
import com.chesstutor.app.domain.TacticalAnalysis

/**
 * What a move does, in words that follow "it" or "which": "wins a knight and gives check". Worked
 * out on the phone from the board and the engine's own line, and only from what they show: a move
 * with nothing certain to say gets null, never a guess.
 */
object MoveIdeas {
    private const val PIECE_CP = 200
    private const val PAWN_CP = 100
    private const val OPENING_MOVES = 12
    private const val MAX_IDEAS = 2
    private const val MORE_SQUARES = 3
    private const val AHEAD_CP = 200

    /**
     * [line] is the engine's line from [start], if [uci] is its first move. [previous] is the
     * position before the opponent's last move: without it a recapture looks like a win.
     * [mateIn] is given when the move leads to a forced mate for its own side. A [punishing] move
     * needs a reason that hurts, so even trades and quiet moves say nothing.
     */
    fun of(start: Position, uci: String, line: List<String>, voice: Voice, previous: Position? = null, mateIn: Int? = null, punishing: Boolean = false): String? {
        val move = MistakeCauses.legal(start, uci) ?: return null
        val piece = start.pieceAt(move.from) ?: return null
        val end = LegalMoveGenerator.makeMove(start, move)
        if (LegalMoveGenerator.isCheckmate(end)) return "is checkmate"
        if (mateIn != null && mateIn > 0) return "forces checkmate in $mateIn"
        val mover = start.sideToMove
        val safe = TacticalAnalysis.staticExchangeEvaluation(end, move.to, mover.opposite()) < PAWN_CP

        val fork = if (safe) fork(end, move.to, voice) else null
        val sharp = listOfNotNull(
            "makes a new ${end.pieceAt(move.to)?.type?.let(::pieceName)}".takeIf { piece.type == PieceType.PAWN && end.pieceAt(move.to)?.type != PieceType.PAWN && safe },
            capture(start, move, piece, line.takeIf { it.firstOrNull() == uci } ?: listOf(uci), voice, previous, trades = !punishing),
            fork,
            if (safe && fork == null) threat(start, end, move.to, voice) else null,
            if (safe) pin(end, move.to, voice) else null,
        )
        if (punishing) return sharp.take(MAX_IDEAS).takeIf { it.isNotEmpty() }?.let(::joined)
        val sound = listOfNotNull(
            "gets out of check".takeIf { LegalMoveGenerator.isKingInCheck(start) },
            rescue(start, end, move, piece, voice),
            // After a fork, one more attacked pawn is noise.
            pawns(start, end, move.to, safe, voice)?.takeUnless { fork != null && it.startsWith("attacks") },
        )
        // A fork already names the king.
        val check = "gives check".takeIf { LegalMoveGenerator.isKingInCheck(end) && fork?.contains("king") != true }
        val said = sharp + sound + listOfNotNull(check)
        // Quiet reasons only where there is little else to say, and not for a piece that is simply lost.
        val quiet = if (safe && (said - setOf("gives check", "gets out of check")).isEmpty()) quiet(start, end, move, piece, voice) else emptyList()
        return (said + quiet.filterNot { check != null && it.startsWith("gives") }).take(MAX_IDEAS).takeIf { it.isNotEmpty() }?.let(::joined)
    }

    /** "attacks the queen and the pawn on h2", not "attacks" twice. */
    private fun joined(ideas: List<String>): String {
        val target = ideas[0].removePrefix("attacks ")
        // "attacks the bishop and pins it to the king", not "the bishop" twice.
        if (ideas.size == 2 && target != ideas[0] && ideas[1].startsWith("pins $target to ")) return "${ideas[0]} and pins it to ${ideas[1].removePrefix("pins $target to ")}"
        return if (ideas.size == 2 && ideas.all { it.startsWith("attacks ") } && "at once" !in ideas[0]) "${ideas[0]} and ${ideas[1].removePrefix("attacks ")}" else ideas.joinToString(" and ")
    }

    /** The engine's line in notation, for a move with nothing certain to say about it: "Nf3 Nc6 Bb5". */
    fun plan(start: Position, line: List<String>, moves: Int = 3): String? {
        var position = start
        val sans = mutableListOf<String>()
        for (uci in line.take(moves)) {
            val move = MistakeCauses.legal(position, uci) ?: break
            sans += SanFormatter.format(position, move)
            position = LegalMoveGenerator.makeMove(position, move)
        }
        return sans.takeIf { it.size > 1 }?.joinToString(" ")
    }

    private fun capture(start: Position, move: Move, piece: Piece, line: List<String>, voice: Voice, previous: Position?, trades: Boolean): String? {
        val mover = start.sideToMove
        val taken = start.pieceAt(move.to)?.takeIf { it.color != mover } ?: return null
        val balance = MistakeCauses.material(start, mover)
        if (previous != null && previous.pieceAt(move.to)?.color == mover && MistakeCauses.material(previous, mover) > balance) return "takes back"
        val value = TacticalAnalysis.pieceValue(taken.type)
        val won = minOf(TacticalAnalysis.staticExchangeEvaluation(start, move.to, mover), MistakeCauses.gain(start, line, plies = 2))
        if (won >= PAWN_CP) {
            val price = pieceName(piece.type).takeIf { value - won >= PAWN_CP }
            return "wins ${voice.won(pieceName(taken.type))}" + (price?.let { " for a $it" } ?: "")
        }
        val end = LegalMoveGenerator.makeMove(start, move)
        val retaken = line.getOrNull(1)?.let { MistakeCauses.legal(end, it) }?.to == move.to
        if (!trades || !retaken || value != TacticalAnalysis.pieceValue(piece.type)) return null
        // With fewer pieces left, a lead counts for more.
        val ahead = if (balance >= AHEAD_CP && taken.type != PieceType.PAWN) " while ahead in material" else ""
        return if (taken.type == piece.type) "trades ${pieceName(piece.type)}s$ahead" else "trades a ${pieceName(piece.type)} for a ${pieceName(taken.type)}$ahead"
    }

    private fun fork(end: Position, at: Square, voice: Voice): String? {
        val targets = MistakeCauses.forkTargets(end, at)
        if (targets.size < 2) return null
        val names = targets.take(2).map(::pieceName)
        return "attacks ${voice.target(if (names[0] == names[1]) "two ${names[0]}s" else names.joinToString(" and "))} at once"
    }

    /** A piece of the mover's that could be won before the move, and no longer can. */
    private fun rescue(start: Position, end: Position, move: Move, piece: Piece, voice: Voice): String? {
        val before = loose(start, start.sideToMove)
        if (before.isEmpty()) return null
        val after = loose(end, start.sideToMove)
        if (move.from in before) return "gets ${voice.own(pieceName(piece.type))} out of danger".takeIf { move.to !in after }
        val kept = before.firstOrNull { it !in after && end.pieceAt(it) == start.pieceAt(it) } ?: return null
        return "protects ${voice.own(pieceName(end.pieceAt(kept)!!.type))}"
    }

    /** Something the moved piece now attacks that could not be won before. */
    private fun threat(start: Position, end: Position, at: Square, voice: Voice): String? {
        val other = end.sideToMove
        val already = loose(start, other)
        val target = loose(end, other).filter { it !in already && it in TacticalAnalysis.getSquaresAttackedByPieceAt(end, at) }
            .maxByOrNull { TacticalAnalysis.pieceValue(end.pieceAt(it)!!.type) } ?: return null
        return "attacks ${voice.target(pieceName(end.pieceAt(target)!!.type))}"
    }

    /** The moved piece holds an enemy piece in front of a more valuable one on the same line. */
    private fun pin(end: Position, at: Square, voice: Voice): String? {
        val pinner = end.pieceAt(at) ?: return null
        val straight = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        val slanted = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        val lines = when (pinner.type) {
            PieceType.ROOK -> straight
            PieceType.BISHOP -> slanted
            PieceType.QUEEN -> straight + slanted
            else -> return null
        }
        for ((df, dr) in lines) {
            val met = generateSequence(1) { it + 1 }.map { at.file + df * it to at.rank + dr * it }
                .takeWhile { (f, r) -> f in 0..7 && r in 0..7 }.mapNotNull { (f, r) -> end.pieceAt(f, r) }.take(2).toList()
            if (met.size < 2 || met.any { it.color == pinner.color }) continue
            val (held, behind) = met.map { it.type }
            if (held == PieceType.PAWN || held == PieceType.KING) continue
            // Pinned to the king it cannot move; to another piece it must be worth more than the pinner to matter.
            if (behind == PieceType.KING || (value(behind) > value(held) && value(behind) > value(pinner.type))) return "pins ${voice.target(pieceName(held))} to the ${pieceName(behind)}"
        }
        return null
    }

    /** A pawn that could be won and is defended now, or one that the moved piece now attacks and could win. */
    private fun pawns(start: Position, end: Position, at: Square, safe: Boolean, voice: Voice): String? {
        val mover = start.sideToMove
        val before = loosePawns(start, mover)
        if (before.isNotEmpty()) {
            val after = loosePawns(end, mover)
            before.firstOrNull { it !in after && end.pieceAt(it) == start.pieceAt(it) }?.let { return "defends ${voice.own("pawn")} on ${it.algebraic}" }
        }
        if (!safe) return null
        val already = loosePawns(start, mover.opposite())
        val attacked = TacticalAnalysis.getSquaresAttackedByPieceAt(end, at)
        return loosePawns(end, mover.opposite()).firstOrNull { it !in already && it in attacked }?.let { "attacks ${voice.target("pawn")} on ${it.algebraic}" }
    }

    private fun quiet(start: Position, end: Position, move: Move, piece: Piece, voice: Voice): List<String> {
        val home = if (piece.color == PieceColor.WHITE) 0 else 7
        val opening = start.fullmoveNumber <= OPENING_MOVES
        if (piece.type == PieceType.KING && kotlin.math.abs(move.to.file - move.from.file) == 2) return listOf("gets ${voice.own("king")} to safety", "brings a rook into play")
        val develops = opening && move.from.rank == home && move.to.rank != home && (piece.type == PieceType.KNIGHT || piece.type == PieceType.BISHOP)
        val openFile = piece.type == PieceType.ROOK && move.to.file != move.from.file && fileIsOpen(end, move.to.file) && !fileIsOpen(end, move.from.file)
        return listOfNotNull(
            "brings a ${pieceName(piece.type)} into play".takeIf { develops },
            "takes space in the centre".takeIf { opening && piece.type == PieceType.PAWN && move.to.file in 3..4 && move.to.rank in 3..4 },
            "clears the way to castle".takeIf { move.from.rank == home && !canCastle(start, piece.color) && canCastle(end, piece.color) },
            "pushes a passed pawn".takeIf { !opening && piece.type == PieceType.PAWN && isPassed(end, move.to, piece.color) },
            "puts a rook on an open file".takeIf { openFile },
            *StrategicIdeas.gains(start, end, move, piece, voice).filterNot { openFile && it.startsWith("puts a rook on a file") }.toTypedArray(),
            opensLine(start, end, move, piece, voice),
            "gives ${voice.own(pieceName(piece.type))} more squares".takeIf {
                !develops && !openFile && piece.type != PieceType.PAWN && piece.type != PieceType.KING && reach(end, move.to) - reach(start, move.from) >= MORE_SQUARES
            },
        )
    }

    /** Another piece of the mover's sees much further because this one stepped aside. */
    private fun opensLine(start: Position, end: Position, move: Move, piece: Piece, voice: Voice): String? {
        val freed = (0..63).map { Square.of(it % 8, it / 8) }.filter { at ->
            val other = end.pieceAt(at)
            at != move.to && other != null && other == start.pieceAt(at) && other.color == piece.color &&
                (other.type == PieceType.BISHOP || other.type == PieceType.ROOK || other.type == PieceType.QUEEN) && reach(end, at) - reach(start, at) >= MORE_SQUARES
        }.minByOrNull { value(end.pieceAt(it)!!.type) } ?: return null
        return "opens a line for ${voice.own(pieceName(end.pieceAt(freed)!!.type))}"
    }

    /** How many squares the piece on [at] can go to. */
    private fun reach(position: Position, at: Square): Int {
        val piece = position.pieceAt(at) ?: return 0
        return TacticalAnalysis.getSquaresAttackedByPieceAt(position, at).count { position.pieceAt(it)?.color != piece.color }
    }

    /** Whether [color] could castle now, were it to move. */
    private fun canCastle(position: Position, color: PieceColor): Boolean =
        LegalMoveGenerator.generateLegalMoves(if (position.sideToMove == color) position else position.copy(sideToMove = color, enPassantSquare = null))
            .any { position.pieceAt(it.from)?.type == PieceType.KING && kotlin.math.abs(it.to.file - it.from.file) == 2 }

    private fun value(type: PieceType): Int = TacticalAnalysis.pieceValue(type)

    private fun loosePawns(position: Position, color: PieceColor): Set<Square> =
        TacticalAnalysis.findHangingPieces(position, color).filter { it.piece == 'p' && it.netLossCp >= PAWN_CP }.mapTo(LinkedHashSet()) { Square.fromAlgebraic(it.square) }

    /** Squares of [color]'s pieces that can be won, a minor piece's worth or more. */
    internal fun loose(position: Position, color: PieceColor): Set<Square> =
        TacticalAnalysis.findHangingPieces(position, color).filter { it.netLossCp >= PIECE_CP }.mapTo(HashSet()) { Square.fromAlgebraic(it.square) }

    private fun fileIsOpen(position: Position, file: Int): Boolean = (0..7).none { position.pieceAt(file, it)?.type == PieceType.PAWN }

    private fun isPassed(position: Position, at: Square, color: PieceColor): Boolean {
        val ahead = if (color == PieceColor.WHITE) at.rank + 1..7 else 0 until at.rank
        return (at.file - 1..at.file + 1).filter { it in 0..7 }.all { file -> ahead.none { rank -> position.pieceAt(file, rank)?.let { it.type == PieceType.PAWN && it.color != color } == true } }
    }

    internal fun pieceName(type: PieceType): String = type.name.lowercase()
}
