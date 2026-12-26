package com.chesstutor.app.domain.account

import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.PieceType
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.SanFormatter
import java.util.Locale

/** What the coach says about one move: a headline ("Knight to f6 is a blunder") and a sentence or two. */
data class MoveComment(val headline: String, val detail: String)

/**
 * The coach's words in a game review (plan 6.4): one comment per move from the engine's
 * verdicts, and a one-line verdict on the whole game. Pure, so it is unit tested.
 */
object ReviewCommentary {

    /**
     * [after] is the engine's view of the position after [move] (its best move is the
     * opponent's best reply), [positionAfter] that position, [openingName] the game's opening, and
     * [before] the engine's view of the position the move was played from. [player] is the side the
     * reader plays, so the words say whose move it was; null when nobody is playing. [previous]
     * is the position before the opponent's move that came before this one. [insight] fills in
     * where the board and the lines alone give no reason. While [playing], nothing is said that
     * would play the game for the reader: no better moves, no lines, and no way to use a slip.
     */
    fun comment(
        move: ReviewedMove,
        after: PlyEval?,
        positionAfter: Position?,
        openingName: String? = null,
        before: PlyEval? = null,
        player: PieceColor? = null,
        previous: Position? = null,
        insight: MoveInsight? = null,
        playing: Boolean = false,
    ): MoveComment {
        val san = move.san
        val voice = Voice(move.mover, player)
        val start = Position.tryFromFen(move.fenBefore).getOrNull()
        val mate = after?.let { SideScore.of(it, move.mover).mate }?.takeIf { it > 0 }?.let { it + 1 }
        val idea = start?.let { MoveIdeas.of(it, move.uci, before?.line.orEmpty(), voice, previous, mate) }
        val does = (idea ?: insight?.let { insightOf(it, hideThreat = playing && move.mover == player) })?.let { "It $it." }
        val moment = insight?.moment?.takeIf { does == null }?.let { momentOf(it, move, positionAfter, voice, player) }
        // What the engine's choice would have done, when it was another move.
        val bestIdea = start?.takeIf { move.bestMove.isNotEmpty() && move.bestMove != move.uci }
            ?.let { MoveIdeas.of(it, move.bestMove, before?.line.orEmpty(), voice, previous, before?.let { b -> SideScore.of(b, move.mover).mate }) }
            ?: insight?.bestThreat ?: insight?.bestDoes?.firstOrNull()
        // The coach names the pieces; the notation itself is under the board (beta review).
        val said = if (player == null) SpokenMove.of(san) else "${voice.whose.replaceFirstChar(Char::uppercaseChar)} ${SpokenMove.inSentence(san)}"
        val best = move.bestSan?.takeUnless { playing }?.let(SpokenMove::inSentence)
        val headline = when (move.quality) {
            MoveQuality.BOOK -> "$said is a book move"
            MoveQuality.FORCED -> "$said is forced"
            MoveQuality.BRILLIANT -> "$said is brilliant!"
            MoveQuality.GREAT -> "$said is a great move"
            MoveQuality.BEST -> "$said is best"
            MoveQuality.EXCELLENT -> "$said is excellent"
            MoveQuality.GOOD -> "$said is good"
            MoveQuality.INACCURACY -> "$said is an inaccuracy"
            MoveQuality.MISS -> "$said is a miss"
            MoveQuality.MISTAKE -> "$said is a mistake"
            MoveQuality.BLUNDER -> "$said is a blunder"
        }
        val detail = if (playing && move.quality.isError && move.mover != player) {
            if (move.winAfter <= 50.0) "There is a chance for ${voice.otherObject} here. Can you find it?" else "It is not as strong as it could be."
        } else when (move.quality) {
            MoveQuality.BOOK -> openingName?.let { "A known move in the ${it.substringBefore(':')}." } .let { it ?: "A known opening move." }.and(does)
            MoveQuality.BRILLIANT -> "A sacrifice that works: the material you give up comes back with interest.".and(does?.takeUnless { idea == null && it.endsWith("winning a pawn.") })
            MoveQuality.GREAT -> "The only good move here. Everything else let ${if (player == null) "the" else voice.whose} chances slip.".and(does)
            MoveQuality.BEST -> when {
                san.endsWith("#") -> "Checkmate!"
                san.endsWith("+") -> "A strong check, and the engine's first choice.".and(does.takeIf { idea != "gives check" })
                "x" in san -> "Taking was exactly right.".and(does ?: moment)
                move.uci != move.bestMove && playing -> "As strong as the engine's first choice.".and(does ?: moment)
                move.uci != move.bestMove && best != null -> "As strong as the engine's first choice, $best.".and(does ?: moment)
                else -> "The engine's first choice.".and(does ?: moment ?: start?.takeUnless { playing }?.let { MoveIdeas.plan(it, before?.line.orEmpty()) }?.let { "The expected line is $it." })
            }
            MoveQuality.FORCED -> "The only legal move."
            MoveQuality.EXCELLENT -> (best?.let { "Nearly as strong as $it." } ?: "Nearly as strong as the engine's first choice.").and(does ?: moment)
            MoveQuality.GOOD -> if (playing) "A solid move.".and(does ?: moment) else move.bestSan?.let { "A solid move.".and(does ?: moment) + " ${SpokenMove.of(it)} was a touch more precise${because(bestIdea.takeIf { it != idea })}." } ?: "A solid move."
            MoveQuality.MISS -> best?.let { "${voice.other} slipped, and $it would have made ${voice.otherObject} pay${because(bestIdea)}." } ?: "${voice.other} slipped, and this let ${voice.otherObject} off."
            else -> errorDetail(move, before, after, positionAfter, voice, player, bestIdea, insight, playing)
        }
        return MoveComment(headline, detail)
    }

    private fun String.and(more: String?): String = if (more == null) this else "$this $more"

    /** What a sound move does, when nothing on the board says it: ends a mate threat, makes a threat, or improves something. */
    private fun insightOf(insight: MoveInsight, hideThreat: Boolean): String? =
        if (insight.stopped && insight.facing != null) "stops ${insight.facing}"
        // During a game the reader's own threat may be the very next move to find.
        else insight.threat?.let { if (hideThreat) "makes a threat" else it } ?: insight.does.take(2).takeIf { it.isNotEmpty() }?.joinToString(" and ")

    /** With no reason of its own, how much hung on the move, and in a calm moment what could be improved next. */
    private fun momentOf(moment: Moment, move: ReviewedMove, end: Position?, voice: Voice, player: PieceColor?): String {
        val verb = if (voice.who == "You") "are" else "is"
        return when (moment) {
            Moment.CHOICE -> "It mattered: the next best move was clearly weaker."
            Moment.AHEAD -> "${voice.who} $verb far ahead, and several moves keep it that way."
            Moment.BEHIND -> "${voice.who} $verb far behind, and no move changes that."
            Moment.CALM -> "Several moves were about equally good here." + (end?.takeIf { player == move.mover }?.let { StrategicIdeas.leastActive(it, move.mover) }
                ?.let { " A quiet moment is a good time to help ${voice.own("least active piece")}, the $it." } ?: "")
        }
    }

    private fun because(idea: String?): String = idea?.let { ", because it $it" } ?: ""

    private fun errorDetail(move: ReviewedMove, before: PlyEval?, after: PlyEval?, positionAfter: Position?, voice: Voice, player: PieceColor?, bestIdea: String?, insight: MoveInsight?, playing: Boolean): String {
        val parts = mutableListOf<String>()
        var pointed = false
        val reason = MistakeCauses.of(move, before, after)
        val reply = replyOf(after, positionAfter)
        when {
            move.winBefore >= 100.0 || reason?.cause == MistakeCause.MISSED_MATE -> parts += "${voice.who} had a forced mate here."
            reason?.cause == MistakeCause.ALLOWED_MATE ->
                parts += "It allows mate in ${reason.mateIn ?: 1}" + (reply?.let { ", starting with ${SpokenMove.inSentence(it)}." } ?: ".")
            reason?.cause == MistakeCause.HUNG_PIECE && reply != null -> {
                val piece = MoveIdeas.pieceName(reason.piece ?: PieceType.PAWN)
                parts += if (reason.alreadyLoose) "${voice.whose.replaceFirstChar(Char::uppercaseChar)} $piece was already under attack, and this leaves it to ${SpokenMove.inSentence(reply)}."
                else "It lets ${SpokenMove.inSentence(reply)} win ${voice.whose} $piece."
            }
            reason?.cause == MistakeCause.ALLOWED_FORK && reply != null ->
                parts += "It allows a fork: ${SpokenMove.inSentence(reply)} attacks ${voice.whose} ${reason.targets.take(2).joinToString(" and ", transform = MoveIdeas::pieceName)} at once."
            reason?.cause == MistakeCause.MISSED_CAPTURE -> parts += "There was a ${MoveIdeas.pieceName(reason.piece ?: PieceType.PAWN)} to win."
            reason?.piece == PieceType.PAWN && reply != null -> parts += "It lets ${SpokenMove.inSentence(reply)} win a pawn."
            move.winBefore >= WINNING && move.winAfter <= UNCLEAR -> parts += "${voice.whose.replaceFirstChar(Char::uppercaseChar)} advantage slips away."
            reply != null -> {
                val point = positionAfter?.let { MoveIdeas.of(it, after!!.bestMove, after.line, Voice(move.mover.opposite(), player), previous = Position.tryFromFen(move.fenBefore).getOrNull(), punishing = true) } ?: insight?.replyThreat?.takeUnless { insight.ignored }
                pointed = point != null
                parts += "${SpokenMove.of(reply)} is the strong answer${because(point)}."
            }
        }
        // What is named above is the whole story of a lost piece; otherwise say what else went wrong.
        val named = reason != null && reason.cause != MistakeCause.UNCLEAR || reason?.piece != null
        if (insight?.ignored == true && reason?.alreadyLoose != true) parts += "It was already a threat before this move."
        else if (!named) {
            val start = Position.tryFromFen(move.fenBefore).getOrNull()
            val played = start?.let { MistakeCauses.legal(it, move.uci) }
            val harms = if (start != null && played != null && positionAfter != null) StrategicIdeas.harms(start, positionAfter, played, start.pieceAt(played.from)!!, voice) else emptyList()
            val said = (harms + insight?.does.orEmpty()).take(2)
            if (said.isNotEmpty()) parts += "This move ${said.joinToString(" and ")}."
            // No reason found: at least say that nothing drops off at once.
            else if (move.quality == MoveQuality.INACCURACY && !pointed && after != null && after.mate == null && positionAfter != null && MistakeCauses.gain(positionAfter, after.line, plies = 4) < SMALL_LOSS)
                parts += "Nothing is lost at once, but ${voice.whose} position gets a little worse."
        }
        // A missed mate or free piece has been named already.
        val point = bestIdea.takeIf { reason?.cause != MistakeCause.MISSED_MATE && reason?.cause != MistakeCause.MISSED_CAPTURE && move.winBefore < 100.0 }
        if (!playing) move.bestSan?.let { parts += "Best was ${SpokenMove.inSentence(it)}${point?.let { idea -> ", which $idea" } ?: ""}." }
        return parts.joinToString(" ")
    }

    private fun replyOf(after: PlyEval?, position: Position?): String? {
        val uci = after?.bestMove?.takeIf { it.length >= 4 } ?: return null
        val pos = position ?: return null
        val move = LegalMoveGenerator.generateLegalMoves(pos).firstOrNull { it.uci == uci } ?: return null
        return SanFormatter.format(pos, move)
    }

    /** "+0.74", "-1.20", "M3" (White mates), "-M2" (Black mates), "1-0" once mated. */
    fun evalLabel(eval: PlyEval?): String {
        eval ?: return ""
        val mate = eval.mate
        return when {
            mate == 0 -> if ((eval.centipawns ?: 0) >= 0) "1-0" else "0-1"
            mate != null -> if (mate > 0) "M$mate" else "-M${-mate}"
            else -> String.format(Locale.US, "%+.2f", (eval.centipawns ?: 0) / 100.0).replace("+0.00", "0.00")
        }
    }

    /** The coach's one-line verdict on the game, from the player's side, by [name] once given. */
    fun summary(review: GameReview, player: PieceColor, outcome: GameOutcome, name: String = ""): String {
        val verdict = verdict(review, player, outcome)
        return if (name.isBlank()) verdict else "$name, ${verdict.replaceFirstChar(Char::lowercaseChar)}"
    }

    private fun verdict(review: GameReview, player: PieceColor, outcome: GameOutcome): String {
        val mine = review.moves.filter { it.mover == player }
        if (mine.isEmpty()) return "Analyse the game to see how it went."
        val slips = mine.count { it.quality == MoveQuality.MISTAKE || it.quality == MoveQuality.BLUNDER }
        val worst = review.keyMoments(player, limit = 1).firstOrNull()
        val turning = worst?.let { "move ${it.moveNumber}, ${SpokenMove.inSentence(it.san)}" }
        val best = worst?.bestSan?.let(SpokenMove::inSentence)
        return when (outcome) {
            GameOutcome.WIN -> when {
                slips == 0 -> "A clean win: not a single mistake or blunder. Well played!"
                else -> "You won, with $slips slip${if (slips == 1) "" else "s"} on the way. The biggest was $turning" + (best?.let { "; $it was the move." } ?: ".")
            }
            GameOutcome.LOSS -> when {
                turning != null -> "The turning point was $turning" + (best?.let { ". ${it.replaceFirstChar(Char::uppercaseChar)} would have kept you in the game." } ?: ".")
                else -> "No big blunder from you: this one slipped away through small inaccuracies."
            }
            GameOutcome.DRAW -> when {
                turning != null -> "A draw. Your biggest chance to do better was $turning" + (best?.let { " ($it)." } ?: ".")
                else -> "A solid draw with no mistakes from you."
            }
            GameOutcome.UNKNOWN -> turning?.let { "Your biggest slip was $it." } ?: "No mistakes from you so far."
        }
    }

    private const val WINNING = 75.0
    private const val UNCLEAR = 60.0
    private const val SMALL_LOSS = 100
}
