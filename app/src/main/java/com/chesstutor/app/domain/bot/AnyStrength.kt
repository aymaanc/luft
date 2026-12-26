package com.chesstutor.app.domain.bot

import com.chesstutor.app.data.model.GameRecord

/**
 * Opponents made for a rating instead of picked from the roster. The rating is part of the id,
 * so an unfinished game against one can be found again after the app was closed.
 */
object AnyStrength {
    private const val COMPUTER = "computer_"
    private const val MATCH = "match_"

    /** The computer at [rating] for a custom game, with Bolt's face. */
    fun computer(rating: Int): RosterBot = of(COMPUTER, "Computer", rating, face = "bolt")

    /** Quick match's opponent at [level], with the face of the roster bot nearest to it. */
    fun match(level: Int): RosterBot = of(MATCH, "Rival", level, face = BotRoster.closestTo(level).id)

    fun byId(id: String): RosterBot? {
        val rating = id.substringAfter('_', "").toIntOrNull()?.takeIf { it in BotProfile.MIN_RATING..BotProfile.MAX_RATING } ?: return null
        return when {
            id.startsWith(COMPUTER) -> computer(rating)
            id.startsWith(MATCH) -> match(rating)
            else -> null
        }
    }

    fun isMatch(id: String): Boolean = id.startsWith(MATCH)

    private fun of(prefix: String, name: String, rating: Int, face: String) =
        RosterBot(BotProfile("$prefix$rating", name, rating, face = face), animal = face, tagline = "")
}

/**
 * Quick match's level. It follows the player's results one small step at a time, and only from
 * one game to the next, so an opponent never changes strength in the middle of a game.
 */
object QuickMatchLevel {
    const val STEP = 50

    /** Shorter games say nothing about strength, unless they end in mate. */
    private const val MIN_PLIES = 10

    /** [games] in any order; [locked] keeps the level of the last quick match. */
    fun next(games: List<GameRecord>, playerRating: Int, locked: Boolean): Int {
        val last = games.filter { AnyStrength.isMatch(it.id.removePrefix("bot_")) }.maxByOrNull { it.dateMillis }
            // A little below the player's rating, for a first game that can be won.
            ?: return clamp((playerRating - 100) / STEP * STEP)
        if (locked || (last.moveCount < MIN_PLIES && !last.termination.equals("checkmate", ignoreCase = true))) return last.botRating
        return clamp(
            last.botRating + when (last.userOutcomeLabel) {
                "Win" -> STEP
                "Loss" -> -STEP
                else -> 0
            },
        )
    }

    private fun clamp(level: Int) = level.coerceIn(BotProfile.MIN_RATING, BotProfile.MAX_RATING)
}
