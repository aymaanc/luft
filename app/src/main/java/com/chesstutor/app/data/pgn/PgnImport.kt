package com.chesstutor.app.data.pgn

import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.data.model.GameRecord
import com.chesstutor.app.data.model.GameSource
import com.chesstutor.app.domain.account.GameEnding
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** One game read from a PGN, before the player says which side was theirs. */
data class PgnGame(val tags: Map<String, String>, val uciMoves: List<String>, val finalFen: String, val result: String, val text: String) {
    val white: String get() = name("White")
    val black: String get() = name("Black")

    private fun name(tag: String): String = tags[tag].orEmpty().takeUnless { it == "?" }.orEmpty()
}

/** Why a game could not be read: [number] is its place in the text, from 1. */
data class PgnProblem(val number: Int, val title: String, val reason: String)

data class PgnReading(val games: List<PgnGame> = emptyList(), val problems: List<PgnProblem> = emptyList()) {
    /** Everyone named in the games, in most games first: the owner of a collection is in all of them. */
    val players: List<String> = games.flatMap { listOf(it.white, it.black).distinct() }
        .filter { it.isNotEmpty() }
        .groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }
}

/** Whose games they are: a named player, or whoever had one colour in every game. */
sealed interface PgnOwner {
    data class Named(val name: String) : PgnOwner
    data class Side(val color: PieceColor) : PgnOwner
}

/**
 * Reads games out of pasted text or a PGN file: any number of games, with comments, variations
 * and annotations skipped. A game that cannot be read to its end is reported and left out, so a
 * half-read game never counts in the reviews.
 */
object PgnImport {
    /** More than this in one go would keep a cheap phone busy for minutes. */
    const val MAX_GAMES = 500

    /** [cancelled] is asked between games, so a long read can be dropped. */
    fun read(text: String, cancelled: () -> Boolean = { false }): PgnReading {
        val games = mutableListOf<PgnGame>()
        val problems = mutableListOf<PgnProblem>()
        val raw = split(text)
        for ((index, game) in raw.take(MAX_GAMES).withIndex()) {
            if (cancelled()) break
            val problem = readOne(game) { games += it } ?: continue
            problems += PgnProblem(index + 1, titleOf(game.tags), problem)
        }
        if (raw.size > MAX_GAMES) problems += PgnProblem(MAX_GAMES + 1, "The rest", "Only the first $MAX_GAMES games are read at once. Split the file to add the other ${raw.size - MAX_GAMES}.")
        return PgnReading(games, problems)
    }

    /** The games of [owner] as saved games, ready for the review; games they did not play are left out. */
    fun records(games: List<PgnGame>, owner: PgnOwner, now: Long): List<GameRecord> = games.mapNotNull { game ->
        val color = when (owner) {
            is PgnOwner.Side -> owner.color
            is PgnOwner.Named -> when {
                game.white.equals(owner.name, ignoreCase = true) -> PieceColor.WHITE
                game.black.equals(owner.name, ignoreCase = true) -> PieceColor.BLACK
                else -> return@mapNotNull null
            }
        }
        val white = color == PieceColor.WHITE
        GameRecord(
            id = idOf(game),
            dateMillis = dateOf(game.tags) ?: now,
            botName = (if (white) game.black else game.white).ifEmpty { "Opponent" },
            botRating = game.tags[if (white) "BlackElo" else "WhiteElo"]?.toIntOrNull() ?: 0,
            result = game.result,
            pgn = game.text,
            moveCount = game.uciMoves.size,
            userColor = if (white) "white" else "black",
            finalFen = game.finalFen,
            uciMoves = game.uciMoves.joinToString(" "),
            source = GameSource.IMPORTED,
            termination = terminationOf(game),
            timeClass = timeClassOf(game.tags["TimeControl"]),
        )
    }.distinctBy { it.id }

    private class RawGame(val tags: Map<String, String>, val moves: String, val text: String)

    private fun readOne(game: RawGame, add: (PgnGame) -> Unit): String? {
        val variant = game.tags["Variant"]?.lowercase()
        if (variant != null && variant !in STANDARD) return "It is a ${game.tags["Variant"]} game. Only normal chess can be reviewed."
        val startFen = game.tags["FEN"]
        if (startFen != null && Position.tryFromFen(startFen).isFailure) return "Its starting position could not be read."
        val moves = PgnMoves.toUci(game.moves, startFen)
        val uci = moves.uciMoves.split(' ').filter { it.isNotEmpty() }
        if (moves.incomplete) {
            val start = startFen?.let { Position.fromFen(it) } ?: Position.initial()
            val ply = uci.size + if (start.sideToMove == PieceColor.BLACK) 1 else 0
            val number = start.fullmoveNumber + ply / 2
            return "${if (ply % 2 == 0) "White" else "Black"}'s move $number could not be read."
        }
        if (uci.isEmpty()) return "It has no moves."
        val result = RESULTS.firstOrNull { it == game.tags["Result"]?.trim() }
            ?: RESULTS.firstOrNull { it == game.moves.trim().substringAfterLast(' ') }
            ?: "*"
        add(PgnGame(game.tags, uci, moves.finalFen, result, game.text.trim()))
        return null
    }

    /**
     * Cuts [text] into games. A game starts at the first tag after moves, or after a result. Comments go here, in
     * one pass over the whole text, since a clock note such as "[%clk 0:05:00]" inside one can
     * begin a line and look like a tag, and a ";" inside braces does not start a comment.
     */
    private fun split(text: String): List<RawGame> {
        val games = mutableListOf<RawGame>()
        var tags = LinkedHashMap<String, String>()
        val moves = StringBuilder()
        val source = StringBuilder()
        var inComment = false
        fun close() {
            if (tags.isNotEmpty() || moves.isNotBlank()) games += RawGame(tags, moves.toString(), source.toString())
            tags = LinkedHashMap()
            moves.clear()
            source.clear()
        }
        for (line in text.removePrefix("\uFEFF").lineSequence()) {
            val tag = if (inComment) null else TAG.matchEntire(line.trim())
            if (tag != null) {
                if (moves.isNotBlank()) close()
                tags[tag.groupValues[1]] = tag.groupValues[2].replace("\\\"", "\"").trim()
                source.append(line.trimEnd()).append('\n')
                continue
            }
            source.append(line.trimEnd()).append('\n')
            if (!inComment && line.startsWith("%")) continue
            for (ch in line) {
                if (inComment) {
                    if (ch == '}') inComment = false
                } else if (ch == '{') {
                    inComment = true
                    moves.append(' ')
                } else if (ch == ';') {
                    break
                } else {
                    moves.append(ch)
                }
            }
            moves.append(' ')
            // The next game may have no tags, so a result ends this one; not inside a variation, though.
            if (!inComment && moves.trimEnd().toString().let { m -> ENDINGS.any { m == it || m.endsWith(" $it") } } && moves.count { it == '(' } <= moves.count { it == ')' }) close()
        }
        close()
        return games
    }

    private fun titleOf(tags: Map<String, String>): String =
        listOf(tags["White"], tags["Black"]).takeIf { names -> names.all { !it.isNullOrBlank() && it != "?" } }?.joinToString(" vs ") ?: "Unnamed game"

    /** The same game always gets the same id, so adding a file twice adds nothing. */
    private fun idOf(game: PgnGame): String {
        val key = listOf(game.white, game.black, game.tags["UTCDate"] ?: game.tags["Date"], game.tags["UTCTime"], game.tags["Round"], game.tags["FEN"], game.uciMoves.joinToString(" "))
        val digest = MessageDigest.getInstance("SHA-256").digest(key.joinToString("|").toByteArray())
        return "pgn_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun dateOf(tags: Map<String, String>): Long? = runCatching {
        val (year, month, day) = (tags["UTCDate"] ?: tags["Date"])!!.split('.', '-', '/').map { it.toInt() }
        val time = tags["UTCTime"]?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.NOON
        LocalDate.of(year, month, day).atTime(time).toInstant(ZoneOffset.UTC).toEpochMilli()
    }.getOrNull()

    /** In the words the app's own games use (see [GameEnding]); an ending the PGN does not state stays empty. */
    private fun terminationOf(game: PgnGame): String {
        val said = game.tags["Termination"].orEmpty().lowercase()
        return when {
            isCheckmate(game.finalFen) -> "checkmate"
            "time" in said -> "timeout"
            "resign" in said -> "resigned"
            else -> ""
        }
    }

    private fun isCheckmate(fen: String): Boolean =
        Position.tryFromFen(fen).getOrNull()?.let(LegalMoveGenerator::isCheckmate) == true

    /** "600+5" by how long 40 moves would take, which is how Lichess and Chess.com sort clocks. */
    private fun timeClassOf(control: String?): String {
        if (control == null || control == "-" || control == "?") return "untimed"
        if ("/" in control) return if (control.startsWith("1/")) "daily" else "classical"
        val parts = control.split('+')
        val base = parts[0].toIntOrNull() ?: return "untimed"
        val total = base + 40 * (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        return when {
            total < 180 -> "bullet"
            total < 600 -> "blitz"
            total < 1800 -> "rapid"
            else -> "classical"
        }
    }

    private val TAG = Regex("""\[(\w+)\s+"(.*)"\s*]""")
    private val RESULTS = listOf("1-0", "0-1", "1/2-1/2")
    private val ENDINGS = RESULTS + "*"
    private val STANDARD = setOf("standard", "chess", "normal", "from position")
}
