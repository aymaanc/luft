package com.chesstutor.app.domain.account

import com.chesstutor.app.core.Move
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.SanFormatter
import com.chesstutor.app.domain.TacticalAnalysis
import java.util.Locale
import kotlin.math.abs

/** One titled part of a detailed explanation. */
data class DetailPart(val title: String, val text: String)

/**
 * The detailed level of an explanation, under the short one of [ReviewCommentary]: how the game
 * changed, what else the move does, and the engine's lines told move by move with what each move
 * does. Like [MoveIdeas] it is worked out on the phone, from the board and those lines alone.
 */
object MoveDetails {
    /** Plies told of a line: three moves each is as far as most readers follow, and the engine's later ones are less sure. */
    private const val STEPS = 6

    /** [before] and [after] are the engine's views around [move]; [previous] is the position a move before it. */
    fun of(move: ReviewedMove, before: PlyEval?, after: PlyEval?, player: PieceColor?, previous: Position? = null, insight: MoveInsight? = null): List<DetailPart> {
        val start = Position.tryFromFen(move.fenBefore).getOrNull() ?: return emptyList()
        val played = MistakeCauses.legal(start, move.uci) ?: return emptyList()
        val end = LegalMoveGenerator.makeMove(start, played)
        val expected = after?.line?.ifEmpty { listOf(after.bestMove) }.orEmpty()
        val better = before?.line.orEmpty().takeIf { it.isNotEmpty() && it.first() == move.bestMove && move.bestMove != move.uci }
        return listOfNotNull(
            change(move, before, after, player)?.let { DetailPart("How the game changed", it) },
            insight?.let { told(it, Voice(move.mover, player)) }?.let { DetailPart("What it does", it) },
            cost(start, end, played, Voice(move.mover, player))?.let { DetailPart("What to watch", it) },
            story(end, expected, player, start)?.let { DetailPart("What the engine expects next", it) },
            insight?.let { listOfNotNull(it.bestThreat) + it.bestDoes }?.takeIf { it.isNotEmpty() }?.let { DetailPart("What ${SpokenMove.inSentence(move.bestSan ?: move.bestMove)} would have done", sentences(it)) },
            better?.takeIf { (move.quality.isError || move.quality == MoveQuality.GOOD) && before?.mate == null && after?.mate == null }
                ?.let { compared(start, listOf(move.uci) + expected, it, move, Voice(move.mover, player)) }?.let { DetailPart("Compared with ${SpokenMove.inSentence(move.bestSan ?: move.bestMove)}", it) },
            better?.let { line -> story(start, line, player, previous)?.let { DetailPart("With ${SpokenMove.inSentence(move.bestSan ?: line.first())} instead", it) } },
        )
    }

    /** The engine's own choice in [position], told as a line. */
    fun ofChoice(position: Position, line: List<String>, player: PieceColor?, previous: Position? = null): List<DetailPart> =
        listOfNotNull(story(position, line, player, previous)?.let { DetailPart("What the engine expects", it) })

    /** The threat it faced, what it threatens, and what it changed, a line each. */
    private fun told(insight: MoveInsight, voice: Voice): String? {
        val faced = insight.facing?.let {
            val rival = voice.other
            "$rival ${if (rival == "You") "were" else "was"} threatening $it." + if (insight.ignored) " This move does not stop that." else ""
        }
        val own = (listOfNotNull(insight.threat) + insight.does).takeIf { it.isNotEmpty() }?.let(::sentences)
        return listOfNotNull(faced, own).takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    private fun sentences(clauses: List<String>): String = clauses.joinToString("\n") { "It $it." }

    /** A piece's room after the played move and after the better one: a fact to look at, not given as the reason. */
    private fun compared(start: Position, played: List<String>, better: List<String>, move: ReviewedMove, voice: Voice): String? {
        fun after(line: List<String>, plies: Int): Position? {
            if (line.size < plies) return null
            return line.take(plies).fold(start) { p, uci -> LegalMoveGenerator.makeMove(p, MistakeCauses.legal(p, uci) ?: return null) }
        }
        val found = StrategicIdeas.contrast(after(played, 1) ?: return null, after(better, 1) ?: return null, after(played, 3) ?: return null, after(better, 3) ?: return null, move.mover) ?: return null
        val name = "${MoveIdeas.pieceName(found.piece)} on ${found.at.algebraic}"
        val piece = (if (found.own) "${voice.whose} $name" else voice.target(name)).replaceFirstChar(Char::uppercaseChar)
        fun squares(n: Int) = if (n == 0) "no safe squares" else if (n == 1) "1 safe square" else "$n safe squares"
        return "$piece has ${squares(found.now)} to go to now. After ${SpokenMove.inSentence(move.bestSan ?: move.bestMove)} it would have ${if (found.instead == 0) "none" else "${found.instead}"}."
    }

    // ------------------------------------------------------------------ how the game changed

    private fun change(move: ReviewedMove, before: PlyEval?, after: PlyEval?, player: PieceColor?): String? {
        if (before == null || after == null) return null
        val then = standing(before, player, past = true)
        val now = standing(after, player)
        if (then.first == now.first) return "It stays the same: ${now.second}."
        // The best move there was cannot have changed the game: the engine sees further from the new position.
        if (move.uci == move.bestMove || move.quality == MoveQuality.FORCED) return "This move did not change it, but looking further ahead the engine now thinks ${now.second}. Before, it thought ${then.second}."
        return "Before this move ${then.second}. Now ${now.second}."
    }

    /** How the game stands, once without its size to compare, and in full. */
    private fun standing(eval: PlyEval, player: PieceColor?, past: Boolean = false): Pair<String, String> {
        val white = SideScore.of(eval, PieceColor.WHITE)
        val cp = white.cp ?: 0
        val mate = white.mate
        val ahead = if ((mate ?: cp) >= 0) PieceColor.WHITE else PieceColor.BLACK
        val voice = Voice(ahead, player)
        val who = voice.who.let { if (it.startsWith("You")) it.replaceFirstChar(Char::lowercaseChar) else it }
        val mine = player == ahead
        val verb = if (mine) (if (past) "were" else "are") else if (past) "was" else "is"
        if (eval.mate == 0) return "over $ahead" to "it is checkmate"
        if (mate != null) return "mate $ahead" to "$who ${if (past) "had" else if (mine) "have" else "has"} a forced checkmate in ${abs(mate)}"
        val size = "by about ${String.format(Locale.US, "%.1f", abs(cp) / 100.0)} pawns"
        val words = when {
            abs(cp) < 50 -> return "level" to "the game ${if (past) "was" else "is"} about level"
            abs(cp) < 150 -> "slightly better"
            abs(cp) < 300 -> "clearly better"
            else -> "winning"
        }
        return "$words $ahead" to "$who $verb $words, $size"
    }

    /** Pieces of the mover's that can be won now and could not before. */
    private fun cost(start: Position, end: Position, played: Move, voice: Voice): String? {
        val mover = start.sideToMove
        val before = MoveIdeas.loose(start, mover)
        // A piece that took something worth as much is part of a trade.
        val traded = start.pieceAt(played.to)?.let { TacticalAnalysis.pieceValue(it.type) >= TacticalAnalysis.pieceValue(end.pieceAt(played.to)!!.type) } == true
        val now = MoveIdeas.loose(end, mover).filter { it !in before && !(traded && it == played.to) }.sortedByDescending { TacticalAnalysis.pieceValue(end.pieceAt(it)!!.type) }
        if (now.isEmpty()) return null
        val names = now.take(2).map { "${MoveIdeas.pieceName(end.pieceAt(it)!!.type)} on ${it.algebraic}" }
        return "${voice.whose.replaceFirstChar(Char::uppercaseChar)} ${names.joinToString(" and ")} can now be taken."
    }

    // ------------------------------------------------------------------ a line, move by move

    /** [line] from [from] as numbered steps with what each move does, then the material it wins or loses. Null when there is no line. */
    internal fun story(from: Position, line: List<String>, player: PieceColor?, previous: Position? = null): String? {
        var position = from
        var earlier = previous
        val steps = mutableListOf<String>()
        var settled = true
        for ((i, uci) in line.take(STEPS).withIndex()) {
            val move = MistakeCauses.legal(position, uci) ?: break
            val voice = Voice(position.sideToMove, player)
            val idea = MoveIdeas.of(position, uci, line.drop(i), voice, earlier)
            steps += "${i + 1}. ${act(voice, SanFormatter.format(position, move), player == position.sideToMove)}${idea?.let { ", which $it" } ?: ""}."
            val next = LegalMoveGenerator.makeMove(position, move)
            // Stopping in the middle of an exchange would count a piece that is about to be taken back.
            settled = TacticalAnalysis.staticExchangeEvaluation(next, move.to, next.sideToMove) <= 0
            earlier = position
            position = next
        }
        if (steps.isEmpty()) return null
        val result = if (settled && !LegalMoveGenerator.isCheckmate(position)) material(from, position, player) else null
        return (steps + listOfNotNull(result)).joinToString("\n")
    }

    private fun act(voice: Voice, san: String, mine: Boolean): String {
        val castle = san.startsWith("O-O")
        val verb = if (castle) "castle" else "play"
        val what = if (!castle) SpokenMove.inSentence(san) else if (san.startsWith("O-O-O")) "long" else "short"
        return "${voice.who} $verb${if (mine) "" else "s"} $what"
    }

    private fun material(from: Position, to: Position, player: PieceColor?): String? {
        val side = player ?: PieceColor.WHITE
        val won = MistakeCauses.material(to, side) - MistakeCauses.material(from, side)
        if (won == 0) return null
        val gainer = Voice(if (won > 0) side else side.opposite(), player)
        val pawns = abs(won) / 100
        return "${gainer.who} ${if (player != null && won > 0) "come" else "comes"} out ahead in this line, by ${if (pawns == 1) "a pawn" else "$pawns pawns' worth of pieces"}."
    }
}
