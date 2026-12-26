package com.chesstutor.app.engine

/** A part of a position that Stockfish 11 scores by itself, unlike the neural network of later versions. */
enum class Term { PAWNS, KING, ACTIVITY, PASSED, SPACE }

/** A score in pawns for the middlegame and for the endgame. */
data class TermScore(val middle: Double, val end: Double) {
    operator fun plus(other: TermScore) = TermScore(middle + other.middle, end + other.end)
}

/** Stockfish 11's named scores for one position, a set for each side, and its verdict in pawns for White. */
data class PositionTerms(val white: Map<Term, TermScore>, val black: Map<Term, TermScore>, val total: Double) {
    companion object {
        private val ROWS = mapOf(
            "Pawns" to Term.PAWNS,
            "King safety" to Term.KING,
            "Mobility" to Term.ACTIVITY,
            "Knights" to Term.ACTIVITY,
            "Bishops" to Term.ACTIVITY,
            "Rooks" to Term.ACTIVITY,
            "Queens" to Term.ACTIVITY,
            "Passed" to Term.PASSED,
            "Space" to Term.SPACE,
        )

        /** Reads what `eval` prints. Null when it gave no scores, as for a king in check, or anything unexpected. */
        fun parse(output: List<String>): PositionTerms? {
            val white = mutableMapOf<Term, TermScore>()
            val black = mutableMapOf<Term, TermScore>()
            val seen = mutableSetOf<String>()
            for (line in output) {
                val cells = line.split('|')
                if (cells.size != 4) continue
                val name = cells[0].trim()
                val term = ROWS[name] ?: continue
                white[term] = (white[term] ?: TermScore(0.0, 0.0)) + (score(cells[1]) ?: return null)
                black[term] = (black[term] ?: TermScore(0.0, 0.0)) + (score(cells[2]) ?: return null)
                seen += name
            }
            val total = output.firstOrNull { it.startsWith("Total evaluation:") }?.substringAfter(':')?.trim()?.substringBefore(' ')?.toDoubleOrNull()
            return if (seen == ROWS.keys && total != null) PositionTerms(white, black, total) else null
        }

        private fun score(cell: String): TermScore? {
            val numbers = cell.trim().split(Regex("\\s+")).map { it.toDoubleOrNull() ?: return null }
            return if (numbers.size == 2) TermScore(numbers[0], numbers[1]) else null
        }
    }
}
