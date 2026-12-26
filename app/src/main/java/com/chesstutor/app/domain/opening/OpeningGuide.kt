package com.chesstutor.app.domain.opening

import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.repetitionKey

/** What the opening overlay shows for the position on the board. */
sealed interface GuideStep {
    /** Still in the opening: [uci] is its next move, for whoever is to move. */
    data class Next(val uci: String) : GuideStep

    /** The chosen opening's lines are finished. */
    data object Finished : GuideStep

    /** [by] played a move outside the chosen opening; [related] is a named opening that still goes on from here, if any. */
    data class Left(val by: PieceColor, val related: String?, val bookGoesOn: Boolean) : GuideStep

    /** No book move is known from here. */
    data object OutOfBook : GuideStep
}

/**
 * The opening overlay: the next move of the chosen [openings] (family or line names,
 * each with every line named under it), or of any opening when none is chosen. It follows positions, not move orders,
 * so a game that comes back to the opening by another road is on the line again.
 */
class OpeningGuide(private val tree: OpeningTree, val openings: Set<String> = emptySet()) {
    private val edges: Map<String, Map<String, Int>>? = openings.takeIf { it.isNotEmpty() }?.let { OpeningTree.edgesFor(tree.linesWithin(it)) }

    /** [positions] is every position of the game so far, the standard start first, and [moves] its moves. */
    fun at(positions: List<Position>, moves: List<String>): GuideStep {
        val now = positions.last()
        val key = now.repetitionKey()
        val chosen = edges ?: return tree.bookMoves(key).firstLegal(now)?.let { GuideStep.Next(it) } ?: GuideStep.OutOfBook
        OpeningTree.sortedMoves(chosen[key].orEmpty()).firstLegal(now)?.let { return GuideStep.Next(it) }
        // Not on the line: find the last position that was, and whether the line went on from there.
        val last = (positions.size - 2 downTo 0).firstOrNull { chosen.containsKey(positions[it].repetitionKey()) } ?: return GuideStep.OutOfBook
        if (moves.getOrNull(last) in chosen.getValue(positions[last].repetitionKey())) return GuideStep.Finished
        val goesOn = tree.bookMoves(key).firstLegal(now) != null
        return GuideStep.Left(by = positions[last].sideToMove, related = if (goesOn) relatedTo(moves) else null, bookGoesOn = goesOn)
    }

    /** The opening this game has become, when its own lines still go on from here. */
    private fun relatedTo(moves: List<String>): String? {
        val match = tree.match(moves).opening ?: return null
        return listOf(match.name, match.family).distinct().firstOrNull { name ->
            name !in openings && tree.linesWithin(listOf(name)).any { it.moves.size > moves.size && it.moves.subList(0, moves.size) == moves }
        }
    }

    private fun List<BookMove>.firstLegal(position: Position): String? {
        if (isEmpty()) return null
        val legal = LegalMoveGenerator.generateLegalMoves(position).mapTo(HashSet()) { it.uci }
        return firstOrNull { it.uci in legal }?.uci
    }
}
