package com.chesstutor.app.domain.account

import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.Move
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.PieceType
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.SanFormatter
import com.chesstutor.app.core.Square
import com.chesstutor.app.domain.TacticalAnalysis
import com.chesstutor.app.engine.EngineFenGate
import com.chesstutor.app.engine.EngineService
import com.chesstutor.app.engine.PositionTerms
import com.chesstutor.app.engine.Term
import com.chesstutor.app.engine.TermScore
import kotlin.math.abs

/**
 * What the two engines together say about a move. Every text follows "it": "weakens your king".
 * [does] is what the move changed on the board, [bestDoes] what the better move would have changed.
 */
data class MoveInsight(
    val does: List<String> = emptyList(),
    val bestDoes: List<String> = emptyList(),
    /** What the move threatens to do next. */
    val threat: String? = null,
    /** What the other side was threatening before the move, as a move: "queen takes f7, checkmate". */
    val facing: String? = null,
    /** That threat is still the other side's best answer after the move. */
    val ignored: Boolean = false,
    /** The threat was checkmate, and the move ended it. */
    val stopped: Boolean = false,
    /** What the better move, and the other side's best answer, would threaten. */
    val bestThreat: String? = null,
    val replyThreat: String? = null,
    /** What kind of moment it was, for a sound move with no reason of its own. */
    val moment: Moment? = null,
)

/** How much hung on a move, from comparing the engine's best few. */
enum class Moment {
    /** Several moves were about equally good. */
    CALM,
    /** Several moves were, and the mover is far ahead or far behind with any of them. */
    AHEAD,
    BEHIND,
    /** The engine's choice was played, and the next best was clearly weaker. */
    CHOICE,
}

/**
 * Finds a [MoveInsight]. The main engine (Stockfish 19 in Full) is the judge: its lines are compared,
 * and it is asked what a side would do with a free move, which is what that side threatens.
 * Stockfish 11 only names what differs, and is believed only when the difference is clear, is still
 * there some moves along the main engine's lines, and its own verdict points the same way.
 */
class MoveInsights(private val engine: EngineService) {
    private val threats = object : LinkedHashMap<String, Threat>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Threat>?) = size > CACHE
    }

    /** [before] and [after] are the main engine's views around [move]. Null when the move cannot be read. */
    suspend fun of(move: ReviewedMove, before: PlyEval, after: PlyEval, player: PieceColor?): MoveInsight? {
        val start = Position.tryFromFen(move.fenBefore).getOrNull() ?: return null
        val played = MistakeCauses.legal(start, move.uci) ?: return null
        val end = LegalMoveGenerator.makeMove(start, played)
        if (after.bestMove.isEmpty()) return null
        val voice = Voice(move.mover, player)
        val (does, bestDoes) = positional(move, start, played, end, before, after, voice)
        val facing = threatIn(start, before)
        val made = threatIn(end, after)
        // The same capture may still be the best answer when it no longer wins anything: then the threat was met.
        val stillWorks = if (facing.mate) (SideScore.of(after, move.mover).mate ?: 0) < 0
        else MistakeCauses.gain(end, after.line.ifEmpty { listOf(after.bestMove) }, plies = 2) >= facing.gain - PAWN_CP / 2
        val ignored = facing.uci != null && facing.uci == after.bestMove && stillWorks
        // Only where the short text needs a reason for them: each is one more short search.
        val other = move.bestMove.isNotEmpty() && move.uci != move.bestMove
        val best = if (other) after(start, move.bestMove)?.let { threatIn(it, before).words } else null
        val reply = if (move.quality.isError) after(end, after.bestMove)?.let { threatIn(it, after).words } else null
        val stopped = facing.mate && (SideScore.of(after, move.mover).mate ?: 1) > 0
        val plain = !move.quality.isError && move.quality != MoveQuality.BOOK && move.quality != MoveQuality.FORCED &&
            does.isEmpty() && made.words == null && !stopped && MoveIdeas.of(start, move.uci, before.line, voice) == null
        return MoveInsight(
            moment = if (plain) moment(start, move) else null,
            bestThreat = best?.let { "threatens $it" },
            replyThreat = reply?.let { "threatens $it" },
            does = does,
            bestDoes = bestDoes,
            threat = made.words?.let { "threatens $it" },
            facing = facing.words,
            ignored = ignored && facing.words != null,
            stopped = stopped,
        )
    }

    private fun after(position: Position, uci: String): Position? = MistakeCauses.legal(position, uci)?.let { LegalMoveGenerator.makeMove(position, it) }

    /** Compares the best [CHOICES] moves in [start]: a review only looks at two, too few to say "several". */
    private suspend fun moment(start: Position, move: ReviewedMove): Moment? {
        val lines = engine.analyseWithin(start.toFen(), lines = CHOICES, depth = THREAT_DEPTH, movetimeMs = THREAT_MS)
        val chances = lines.mapNotNull { ExploreJudge.evalOf(start, listOf(it)) }.map { it.winFor(move.mover) }.sortedDescending()
        val best = chances.firstOrNull() ?: return null
        return when {
            chances.count { best - it <= ABOUT_EQUAL } >= SEVERAL -> if (best >= FAR_AHEAD) Moment.AHEAD else if (best <= FAR_BEHIND) Moment.BEHIND else Moment.CALM
            chances.size > 1 && best - chances[1] >= CLEARLY_WEAKER && lines.first().moves.firstOrNull() == move.uci && move.uci == move.bestMove -> Moment.CHOICE
            else -> null
        }
    }

    // ------------------------------------------------------------------ threats

    private data class Threat(val uci: String? = null, val words: String? = null, val mate: Boolean = false, val gain: Int = 0)

    /** What the side that is not to move in [position] would do with a free move; [eval] is the position as it really is. */
    private suspend fun threatIn(position: Position, eval: PlyEval): Threat {
        val key = position.toFen()
        synchronized(threats) { threats[key] }?.let { return it }
        if (LegalMoveGenerator.isKingInCheck(position)) return Threat()
        val free = position.copy(sideToMove = position.sideToMove.opposite(), enPassantSquare = null)
        if (!EngineFenGate.isAcceptable(free.toFen()) || LegalMoveGenerator.generateLegalMoves(free).isEmpty()) return Threat()
        val line = engine.analyseWithin(free.toFen(), lines = 1, depth = THREAT_DEPTH, movetimeMs = THREAT_MS).firstOrNull() ?: return Threat()
        val seen = ExploreJudge.evalOf(free, listOf(line)) ?: return Threat()
        return threat(free, seen, eval).also { synchronized(threats) { threats[key] = it } }
    }

    companion object {
        private const val CACHE = 200
        private const val THREAT_DEPTH = 12
        private const val THREAT_MS = 300
        private const val PAWN_CP = 100

        /** For [moment], in percentage points of winning chances. */
        private const val CHOICES = 4
        private const val SEVERAL = 3
        private const val ABOUT_EQUAL = 3.0
        private const val CLEARLY_WEAKER = 8.0
        private const val FAR_AHEAD = 90.0
        private const val FAR_BEHIND = 10.0

        /** A clear difference, in pawns, right after the move and further along the lines. */
        private const val CLEAR = 0.20
        private const val LASTING = 0.15
        /** A side's own change since before the move that is worth calling the move's doing. */
        private const val OWN_CHANGE = 0.12
        /** Plies from the start that the lines are followed. */
        private const val AHEAD = 7
        private const val MAX_REASONS = 3
        private const val KINGS_MATTER_FROM = 5

        /** [free] is a position whose side to move got a free move, [seen] the engine's view of it, [real] of the position with the right side to move. */
        private fun threat(free: Position, seen: PlyEval, real: PlyEval): Threat {
            val side = free.sideToMove
            val move = MistakeCauses.legal(free, seen.bestMove) ?: return Threat()
            val said = SpokenMove.inSentence(SanFormatter.format(free, move).replace(Regex("=[QRBN]"), ""))
            val with = SideScore.of(seen, side)
            val without = SideScore.of(real, side)
            if ((without.mate ?: 0) > 0) return Threat()
            val mate = with.mate?.takeIf { it in 1..3 }
            if (mate != null) return Threat(move.uci, if (mate == 1) "$said, checkmate" else "$said, with checkmate in $mate", mate = true)
            val taken = free.pieceAt(move.to)?.takeIf { it.color != side } ?: return Threat()
            val gain = MistakeCauses.gain(free, seen.line.ifEmpty { listOf(move.uci) }, plies = 2)
            // The free move must be worth it to the engine too, not only on the count of pieces.
            val better = (with.cp ?: return Threat()) - (without.cp ?: return Threat())
            if (gain < PAWN_CP || better < PAWN_CP) return Threat()
            val name = MoveIdeas.pieceName(taken.type)
            val own = free.pieceAt(move.from)!!.type
            val value = TacticalAnalysis.pieceValue(taken.type)
            return Threat(
                move.uci,
                when {
                    gain >= value - PAWN_CP / 2 -> "$said, winning a $name"
                    abs(gain - (value - TacticalAnalysis.pieceValue(own))) <= PAWN_CP / 2 -> "$said, winning a $name for a ${MoveIdeas.pieceName(own)}"
                    else -> "$said, winning material"
                },
                gain = gain,
            )
        }

        /** Every position along [line] from [from], [from] first. */
        private fun walk(from: Position, line: List<String>): List<Position> {
            val all = mutableListOf(from)
            for (uci in line) all += LegalMoveGenerator.makeMove(all.last(), MistakeCauses.legal(all.last(), uci) ?: break)
            return all
        }

        /** No king in check and no capture left hanging, so a score without a search means something. */
        private fun calm(position: Position): Boolean =
            !LegalMoveGenerator.isKingInCheck(position) && TacticalAnalysis.findHangingPieces(position, position.sideToMove.opposite()).none { it.netLossCp >= PAWN_CP }

        /** How far this is a middlegame, 1 to 0, on Stockfish 11's own scale of the pieces left. */
        internal fun middlegame(position: Position): Double {
            val pieces = position.squares.sumOf {
                when (it?.type) {
                    PieceType.KNIGHT -> 781
                    PieceType.BISHOP -> 825
                    PieceType.ROOK -> 1276
                    PieceType.QUEEN -> 2538
                    else -> 0
                }.toInt()
            }
            return ((pieces - 3915) / (15258.0 - 3915)).coerceIn(0.0, 1.0)
        }
    }

    // ------------------------------------------------------------------ what changed on the board

    private class Scored(val position: Position, val terms: PositionTerms) {
        private val weight = middlegame(position)
        fun of(term: Term, side: PieceColor): Double {
            val score = (if (side == PieceColor.WHITE) terms.white else terms.black)[term] ?: TermScore(0.0, 0.0)
            return score.middle * weight + score.end * (1 - weight)
        }
        fun total(side: PieceColor) = if (side == PieceColor.WHITE) terms.total else -terms.total
    }

    private suspend fun positional(move: ReviewedMove, start: Position, played: Move, end: Position, before: PlyEval, after: PlyEval, voice: Voice): Pair<List<String>, List<String>> {
        val nothing = emptyList<String>() to emptyList<String>()
        val mover = move.mover
        if (after.mate != null || before.mate != null) return nothing
        val mine = walk(start, listOf(move.uci) + after.line.ifEmpty { listOf(after.bestMove) })
        val better = before.line.takeIf { it.isNotEmpty() && move.uci != move.bestMove && it.first() == move.bestMove }?.let { walk(start, it) }
        // The furthest point, equally many moves on in both lines, where nothing is about to be taken.
        val last = minOf(mine.lastIndex, better?.lastIndex ?: AHEAD, AHEAD)
        // When material differs, that is the story, and it is told elsewhere.
        val far = (last downTo 3).firstOrNull {
            calm(mine[it]) && (better == null || calm(better[it])) && MistakeCauses.material(mine[it], mover) == MistakeCauses.material(better?.get(it) ?: start, mover)
        } ?: return nothing
        val farBase = better?.get(far) ?: start
        val near = better?.get(1) ?: start
        val asked = listOf(start, end, near, mine[far], farBase).distinct()
        val answers = asked.zip(engine.terms(asked.map { it.toFen() })).associate { (p, t) -> p to t }
        fun scored(position: Position) = answers[position]?.let { Scored(position, it) }
        val s0 = scored(start)
        val s1 = scored(end) ?: return nothing
        val b1 = scored(near) ?: return nothing
        val s2 = scored(mine[far]) ?: return nothing
        val b2 = scored(farBase) ?: return nothing
        val overall = s2.total(mover) - b2.total(mover)
        // Stockfish 11 must see it as the main engine does: worse than the better move, or no worse than before.
        if (if (better != null) overall > -LASTING else overall < -LASTING) return nothing

        val does = mutableListOf<Pair<Double, String>>()
        val bestDoes = mutableListOf<Pair<Double, String>>()
        for (term in Term.entries) for (own in listOf(true, false)) {
            // With nearly every piece at home, king safety is a formality.
            if (term == Term.KING && start.fullmoveNumber < KINGS_MATTER_FROM) continue
            val side = if (own) mover else mover.opposite()
            val now = s1.of(term, side) - b1.of(term, side)
            val later = s2.of(term, side) - b2.of(term, side)
            if (abs(now) < CLEAR || abs(later) < LASTING || (now > 0) != (later > 0)) continue
            val good = (now > 0) == own
            if (better == null) {
                if (good) clause(term, own, up = now > 0, start, end, played, voice)?.let { does += abs(now) to it }
                continue
            }
            if (good || s0 == null) continue
            // Either the move did the harm, or the better move would have done the good.
            val changed = s1.of(term, side) - s0.of(term, side)
            val offered = b1.of(term, side) - s0.of(term, side)
            if (abs(changed) >= OWN_CHANGE && (changed > 0) == (now > 0)) clause(term, own, up = changed > 0, start, end, played, voice)?.let { does += abs(now) to it }
            else if (abs(offered) >= OWN_CHANGE && (offered > 0) != (now > 0)) {
                clause(term, own, up = offered > 0, start, near, MistakeCauses.legal(start, move.bestMove) ?: played, voice)?.let { bestDoes += abs(now) to it }
            }
        }
        fun best(list: List<Pair<Double, String>>) = list.sortedByDescending { it.first }.map { it.second }.distinct().take(MAX_REASONS)
        return best(does) to best(bestDoes)
    }

    /** What a change in [term] of the mover's side ([own]) or the other's means, in words after "it". */
    private fun clause(term: Term, own: Boolean, up: Boolean, start: Position, end: Position, move: Move, voice: Voice): String? {
        val pawnMove = start.pieceAt(move.from)?.type == PieceType.PAWN
        return when (term) {
            Term.KING -> when {
                own && up -> "makes ${voice.own("king")} safer"
                own -> {
                    val king = end.squares.indices.map(::Square).firstOrNull { end.pieceAt(it)?.type == PieceType.KING && end.pieceAt(it)?.color == start.sideToMove }
                    if (pawnMove && king != null && abs(king.file - move.from.file) <= 1) "loosens the pawns around ${voice.own("king")}" else "leaves ${voice.own("king")} less safe"
                }
                !up -> "puts pressure on ${voice.target("king")}"
                else -> "takes the pressure off ${voice.target("king")}"
            }
            Term.ACTIVITY -> when {
                own && up -> "makes ${voice.own("pieces")} more active"
                own -> "leaves ${voice.own("pieces")} less active"
                !up -> "restricts ${voice.target("pieces")}"
                else -> "gives ${voice.target("pieces")} more freedom"
            }
            Term.PAWNS -> when {
                // "Improves the pawns" would not tell anyone anything.
                own == up -> null
                own -> brokenPawn(start, end, start.sideToMove, voice) ?: "weakens ${voice.own("pawns")}"
                else -> "weakens ${voice.target("pawns")}"
            }
            Term.PASSED -> when {
                own && up -> "makes ${voice.own("passed pawn")} stronger"
                own -> null
                !up -> "holds back ${voice.target("passed pawn")}"
                else -> "helps ${voice.target("passed pawn")}"
            }
            Term.SPACE -> if (!own) null else if (up) "gains space" else "gives up space"
        }
    }

    /** The mover's pawn that has just become doubled or isolated, if that is what weakened them. */
    private fun brokenPawn(start: Position, end: Position, side: PieceColor, voice: Voice): String? {
        fun files(p: Position) = IntArray(8).also { n -> for (i in 0 until 64) if (p.pieceAt(Square(i))?.let { it.type == PieceType.PAWN && it.color == side } == true) n[Square(i).file]++ }
        val was = files(start)
        val now = files(end)
        fun alone(n: IntArray, f: Int) = n[f] > 0 && (f == 0 || n[f - 1] == 0) && (f == 7 || n[f + 1] == 0)
        (0..7).firstOrNull { now[it] > 1 && now[it] > was[it] }?.let { return "doubles ${voice.own("pawns")} on the ${'a' + it}-file" }
        (0..7).firstOrNull { alone(now, it) && !alone(was, it) }?.let { return "leaves ${voice.own("pawn")} on the ${'a' + it}-file with no pawn beside it to defend it" }
        return null
    }
}
