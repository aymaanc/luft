package com.chesstutor.app.feature.play

import com.chesstutor.app.domain.account.ReviewCommentary
import com.chesstutor.app.domain.account.MoveInsights
import com.chesstutor.app.domain.account.MoveInsight
import com.chesstutor.app.domain.account.MoveComment
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import com.chesstutor.app.domain.opening.OpeningGuide
import com.chesstutor.app.domain.opening.GuideStep
import com.chesstutor.app.domain.account.PlyEval
import com.chesstutor.app.domain.account.MoveQuality
import com.chesstutor.app.domain.account.LiveGrader
import com.chesstutor.app.domain.account.GameReviewer
import com.chesstutor.app.domain.account.ExploreJudge
import com.chesstutor.app.board.BoardArrow
import com.chesstutor.app.board.BoardFeedback
import com.chesstutor.app.board.BoardSound
import com.chesstutor.app.board.HapticPattern
import com.chesstutor.app.board.MarkKind
import com.chesstutor.app.board.moveListOf
import com.chesstutor.app.core.GameStatus
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.Move
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.PieceType
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.SanFormatter
import com.chesstutor.app.core.repetitionKey
import com.chesstutor.app.data.model.GameRecord
import com.chesstutor.app.data.repository.GameRepository
import com.chesstutor.app.domain.PgnFormatter
import com.chesstutor.app.domain.bot.BotBrain
import com.chesstutor.app.domain.bot.BotProfile
import com.chesstutor.app.domain.bot.BotResign
import com.chesstutor.app.domain.bot.BotStrengthModel
import com.chesstutor.app.domain.game.GameEnd
import com.chesstutor.app.domain.game.GameResult
import com.chesstutor.app.domain.game.GameSetup
import com.chesstutor.app.domain.opening.BattleChoice
import com.chesstutor.app.domain.opening.BattlePlan
import com.chesstutor.app.domain.opening.OpeningBattles
import com.chesstutor.app.domain.opening.OpeningTree
import com.chesstutor.app.domain.opening.Repertoire
import com.chesstutor.app.engine.EngineService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.random.Random

enum class GamePhase { STARTING, PLAYER_TURN, BOT_TURN, OVER, /** Opening Battle drill: the line is finished. */ DRILL_DONE }

/** A sound for the screen to play once; [id] changes with every new event. */
data class GameSoundEvent(val id: Int, val feedback: BoardFeedback)

data class BotGameState(
    val setup: GameSetup,
    val phase: GamePhase = GamePhase.STARTING,
    val whiteMs: Long? = setup.rules.timeControl.initialMs,
    val blackMs: Long? = setup.rules.timeControl.initialMs,
    val result: GameResult? = null,
    /** The deepest named opening reached, and whether the game is still in the database. */
    val opening: String? = null,
    val inBook: Boolean = true,
    val hint: BoardArrow? = null,
    val hintsUsed: Int = 0,
    val takebacksUsed: Int = 0,
    /** White's view, only while the eval bar rule is on. */
    val evalCp: Int? = null,
    val evalMate: Int? = null,
    val canTakeBack: Boolean = false,
    val sound: GameSoundEvent? = null,
    val saved: Boolean = false,
    /** The saved game's id in the games list, once saved (for "Review this game"). */
    val savedGameId: String? = null,
    /** Opening Battle: the line or family being played, mistakes in a drill and the last drill note. */
    val battleTitle: String? = null,
    val drillMistakes: Int = 0,
    val drillMessage: String? = null,
    /** Watch mode only: the game is held. */
    val paused: Boolean = false,
    /** Live icons: the grade of each move judged so far, by ply; empty while they are off. */
    val grades: Map<Int, MoveQuality> = emptyMap(),
    /** Each judged move in words, by ply, giving nothing away; null while explanations are off. */
    val reasons: Map<Int, MoveComment>? = null,
    /** The opening overlay's word on this position, or null while it is off. */
    val guide: GuideStep? = null,
    /** The player's move on the board that is not played yet: it is being checked, or waits for an answer. */
    val pending: MoveCheck? = null,
) {
    val playerWon: Boolean get() = result?.winner == setup.playerColor
    /** The held move waits for the player: play it or put it back. */
    val awaitsAnswer: Boolean get() = pending == MoveCheck.CONFIRM || pending == MoveCheck.BLUNDER
    val isWatch: Boolean get() = setup.watch != null
    val botColor: PieceColor get() = setup.playerColor.opposite()
}

/** Why a move is held before it counts (settings "Confirm each move" and "Warn before a blunder"). */
enum class MoveCheck {
    /** The engine has a short look at it. */
    CHECKING,
    /** The player asked to confirm every move. */
    CONFIRM,
    /** It looks like a blunder. */
    BLUNDER,
}

/** Pauses and clock ticks (shortened in tests). */
data class GameTiming(val tickMs: Long = 100, val hintMovetimeMs: Int = 800, val evalMovetimeMs: Int = 400, val gradeMovetimeMs: Int = 600)

/**
 * One game against a bot (plan 6.1, step 3C): whose turn it is, the bot's moves through
 * [BotBrain], clocks, takebacks, hints, the optional eval bar, resigning, the result, and
 * saving the finished game to the games list.
 */
class BotGame(
    val setup: GameSetup,
    private val brain: BotBrain,
    private val engine: EngineService,
    private val openings: suspend () -> OpeningTree,
    private val games: GameRepository,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timing: GameTiming = GameTiming(),
    /** Moves to replay first, and the clocks as they were, for a resumed game. */
    private val resumeMoves: List<String> = emptyList(),
    resumeClocks: Pair<Long?, Long?>? = null,
    /** Set for an Opening Battle (step 3E); its book replaces the bot's own repertoire. */
    val battle: BattleChoice? = null,
    private val random: Random = Random.Default,
    /** Where the opening overlay reads its lines; null does it in place (tests). */
    private val background: CoroutineDispatcher? = null,
) {
    val session = PlaySession(Position.fromFen(setup.startFen), setOf(setup.playerColor), ::onPlayerMoved)

    private val mutableState = MutableStateFlow(
        BotGameState(setup).let { s -> resumeClocks?.let { (white, black) -> s.copy(whiteMs = white, blackMs = black) } ?: s }
    )
    val state: StateFlow<BotGameState> = mutableState.asStateFlow()

    private val standardStart = setup.startFen == Position.STARTING_FEN
    private var tree: OpeningTree = OpeningTree.EMPTY
    private var repertoire: Repertoire = Repertoire.NONE
    private var plan: BattlePlan? = null
    private val isDrill: Boolean get() = plan?.isDrill == true
    /** Where the player's current move starts, to judge it in a drill. */
    private var playerTurnStart: Position? = null
    private val botEvals = mutableListOf<Int>()
    /** Watch mode: the second bot's book and evaluations. */
    private var watchRepertoire: Repertoire = Repertoire.NONE
    private val watchEvals = mutableListOf<Int>()
    private var paused = false
    private var botJob: Job? = null
    private var evalJob: Job? = null
    private val grader = LiveGrader()
    private var liveGrades = false
    private var liveReasons = false
    private val insights = MoveInsights(engine)
    private val found = HashMap<Int, MoveInsight?>()
    private var bookPlies = 0
    private var guideOpenings: Set<String>? = null
    private var guide: OpeningGuide? = null
    private var guideJob: Job? = null
    private var confirmMoves = false
    private var blunderGuard = false
    private var checkJob: Job? = null
    private var ticker: Job? = null
    private var turnStartedAt = 0L
    private var soundId = 0
    private val startedAt = clock()

    fun start() {
        scope.launch {
            if (standardStart) {
                tree = runCatching { openings() }.getOrDefault(OpeningTree.EMPTY)
                refreshGuide()
                repertoire = Repertoire.of(tree, setup.bot.whiteOpenings, setup.bot.blackOpenings)
                setup.watch?.let { watchRepertoire = Repertoire.of(tree, it.whiteOpenings, it.blackOpenings) }
                battle?.let { choice ->
                    val battlePlan = OpeningBattles.plan(tree, choice, random)
                    plan = battlePlan
                    repertoire = battlePlan.repertoire
                    mutableState.update { it.copy(battleTitle = battlePlan.title) }
                }
            }
            for (uci in resumeMoves) {
                val legal = LegalMoveGenerator.generateLegalMoves(session.game.position).firstOrNull { it.uci == uci } ?: break
                session.play(legal)
            }
            updateOpening()
            turnStartedAt = clock()
            if (setup.rules.timeControl.initialMs != null) startTicker()
            if (!checkGameOver()) {
                nextTurn()
            }
        }
    }

    // ------------------------------------------------------------------ turns

    private fun nextTurn() {
        val playerToMove = session.game.position.sideToMove == setup.playerColor
        val watch = setup.watch
        session.open = playerToMove && watch == null
        if (playerToMove) playerTurnStart = session.game.position
        mutableState.update { it.copy(phase = if (playerToMove) GamePhase.PLAYER_TURN else GamePhase.BOT_TURN, canTakeBack = canTakeBack(playerToMove)) }
        if (paused) return
        // The engine does one thing at a time: the eval bar updates while the player thinks.
        botJob = when {
            playerToMove && watch != null -> scope.launch { moveFor(watch, setup.playerColor, watchRepertoire, watchEvals) }
            playerToMove -> null.also { refreshEval() }
            else -> scope.launch { moveFor(setup.bot, state.value.botColor, repertoire, botEvals) }
        }
    }

    private fun onPlayerMoved(move: Move) {
        mutableState.update { it.copy(hint = null) }
        val start = playerTurnStart
        if (isDrill && start != null) {
            val book = repertoire.movesFor(setup.playerColor, start.repetitionKey())
            if (book.none { it.uci == move.uci }) {
                rejectInDrill(start, book.firstOrNull()?.uci)
                return
            }
            mutableState.update { it.copy(drillMessage = null) }
        }
        if (!isDrill && (confirmMoves || guardNow)) hold() else afterMove(setup.playerColor)
    }

    // ------------------------------------------------------------------ held moves

    /** The blunder guard, while there is time for it. */
    private val guardNow: Boolean get() = blunderGuard && !isDrill && (remainingFor(setup.playerColor) ?: Long.MAX_VALUE) >= SHORT_CLOCK_MS

    /** Holds the player's move before it counts: [confirm] every move, or [guard] against blunders only. */
    fun setMoveChecks(confirm: Boolean, guard: Boolean) {
        confirmMoves = confirm
        val turnedOn = guard && !blunderGuard
        blunderGuard = guard
        // The guard compares with the position before the move, which is searched while the player thinks.
        if (turnedOn && state.value.phase == GamePhase.PLAYER_TURN && state.value.pending == null && setup.watch == null) refreshEval()
    }

    /** The side whose time runs: a held move has not been played yet. */
    private val turn: PieceColor get() = if (state.value.pending != null) setup.playerColor else session.game.position.sideToMove

    /** The game's moves without a held one, for saving. */
    val playedMoves: List<String> get() = session.moves.map { it.uci }.let { if (state.value.pending != null) it.dropLast(1) else it }

    private fun hold() {
        val guard = guardNow
        session.open = false
        mutableState.update { it.copy(pending = if (guard) MoveCheck.CHECKING else MoveCheck.CONFIRM, canTakeBack = false) }
        if (!guard) return
        val began = clock()
        checkJob = scope.launch {
            val blunder = looksLikeBlunder()
            // The wait was the app's, not the player's.
            turnStartedAt += clock() - began
            when {
                blunder -> mutableState.update { it.copy(pending = MoveCheck.BLUNDER) }
                confirmMoves -> mutableState.update { it.copy(pending = MoveCheck.CONFIRM) }
                else -> letThrough()
            }
        }
    }

    /** False as well when the engine is not ready in time: a slow phone must not hold up the game. */
    private suspend fun looksLikeBlunder(): Boolean = withTimeoutOrNull(GUARD_LIMIT_MS) {
        val ply = session.moves.size
        evalJob?.join()
        if (!grader.has(ply - 1) || lookAt(ply) == null) return@withTimeoutOrNull false
        grader.grade(ply, session.positions, session.moves.map { it.uci }, bookPlies) == MoveQuality.BLUNDER
    } ?: false

    private fun letThrough() {
        mutableState.update { it.copy(pending = null) }
        afterMove(setup.playerColor)
    }

    /** Plays the held move. */
    fun confirmMove() {
        if (state.value.awaitsAnswer) letThrough()
    }

    /** Puts the held move back; nothing was played, so it is not a takeback. */
    fun withdrawMove() {
        if (!state.value.awaitsAnswer) return
        session.undo(1)
        forgetAfter(session.moves.size)
        mutableState.update { it.copy(pending = null, canTakeBack = canTakeBack(playerToMove = true)) }
        session.open = true
    }

    /** A drill move off the line is taken back, and the book move is shown. */
    private fun rejectInDrill(start: Position, expected: String?) {
        session.undo(1)
        val legal = expected?.let { uci -> LegalMoveGenerator.generateLegalMoves(start).firstOrNull { it.uci == uci } }
        val san = legal?.let { SanFormatter.format(start, it) }
        sound(BoardFeedback(BoardSound.WRONG, HapticPattern.DOUBLE))
        mutableState.update {
            it.copy(
                drillMistakes = it.drillMistakes + 1,
                drillMessage = if (san != null) "Not the book move. The line goes on with $san. Try again." else "Not the book move. Try again.",
                hint = legal?.let { m -> BoardArrow(m.from, m.to, MarkKind.HINT) },
            )
        }
    }

    /** One move for the bot [profile] playing [color] (the opponent, or either side when watching). */
    private suspend fun moveFor(profile: BotProfile, color: PieceColor, book: Repertoire, evals: MutableList<Int>) {
        val position = session.game.position
        val began = clock()
        gradeSoFar(color)
        val clockMs = remainingFor(color)
        val bookDepth = if (plan != null) Int.MAX_VALUE else BotStrengthModel.bookDepth(profile.rating)
        val decision = brain.decide(
            position, session.moves.size, profile, book, clockMs, bookDepth,
            history = session.positions, fromStandardStart = standardStart,
        ) ?: return
        decision.evalForBot?.let { evals += it }
        if (BotResign.shouldResign(profile, evals)) {
            finish(GameResult(color.opposite(), GameEnd.RESIGNATION))
            return
        }
        val wait = decision.thinkMs - (clock() - began)
        if (wait > 0) delay(wait)
        val legal = LegalMoveGenerator.generateLegalMoves(position).firstOrNull { it.uci == decision.uci } ?: return
        sound(session.play(legal))
        afterMove(color)
    }

    private fun afterMove(mover: PieceColor) {
        chargeClock(mover)
        updateOpening()
        if (checkGameOver()) return
        if (isDrill && repertoire.movesFor(session.game.position.sideToMove, session.game.position.repetitionKey()).isEmpty()) {
            finishDrill()
            return
        }
        nextTurn()
    }

    private fun finishDrill() {
        ticker?.cancel()
        session.open = false
        val mistakes = state.value.drillMistakes
        mutableState.update {
            it.copy(
                phase = GamePhase.DRILL_DONE,
                canTakeBack = false,
                hint = null,
                drillMessage = if (mistakes == 0) "Line complete, without a single slip!" else "Line complete, with $mistakes ${if (mistakes == 1) "slip" else "slips"}.",
            )
        }
        sound(BoardFeedback(BoardSound.WIN, HapticPattern.LONG))
    }

    // ------------------------------------------------------------------ player actions

    fun takeBack() {
        val current = state.value
        if (!current.canTakeBack) return
        val plies = if (current.phase == GamePhase.BOT_TURN) 1 else 2
        botJob?.cancel()
        session.undo(plies)
        botEvals.clear()
        forgetAfter(session.moves.size)
        publishGrades()
        mutableState.update { it.copy(takebacksUsed = it.takebacksUsed + 1, hint = null) }
        updateOpening()
        turnStartedAt = clock()
        nextTurn()
    }

    fun hint() {
        val current = state.value
        if (!setup.rules.hints || current.phase != GamePhase.PLAYER_TURN || current.pending != null) return
        if (isDrill) {
            // In a drill the hint is the book move, not the engine's.
            val position = session.game.position
            val uci = repertoire.movesFor(setup.playerColor, position.repetitionKey()).firstOrNull()?.uci ?: return
            val move = LegalMoveGenerator.generateLegalMoves(position).firstOrNull { it.uci == uci } ?: return
            mutableState.update { it.copy(hint = BoardArrow(move.from, move.to, MarkKind.HINT), hintsUsed = it.hintsUsed + 1) }
            return
        }
        val fen = session.game.position.toFen()
        scope.launch {
            val best = runCatching { engine.bestMove(fen, timing.hintMovetimeMs) }.getOrNull() ?: return@launch
            if (session.game.position.toFen() != fen) return@launch
            val move = best.toCoreMove()
            mutableState.update { it.copy(hint = BoardArrow(move.from, move.to, MarkKind.HINT), hintsUsed = it.hintsUsed + 1) }
        }
    }

    fun resign() {
        if (state.value.phase == GamePhase.OVER || state.value.phase == GamePhase.DRILL_DONE) return
        finish(GameResult(state.value.botColor, GameEnd.RESIGNATION))
    }

    /** Watch mode: holds the game, or lets it go on. */
    fun togglePause() {
        if (setup.watch == null || state.value.phase == GamePhase.OVER) return
        paused = !paused
        mutableState.update { it.copy(paused = paused) }
        if (paused) botJob?.cancel() else nextTurn()
    }

    /** Stops the bot and the clock, for leaving the screen without ending the game. */
    fun pause() {
        botJob?.cancel()
        ticker?.cancel()
        evalJob?.cancel()
        guideJob?.cancel()
        checkJob?.cancel()
    }

    // ------------------------------------------------------------------ rules

    private fun canTakeBack(playerToMove: Boolean): Boolean {
        if (!setup.rules.takebacks || setup.watch != null) return false
        val playerMovesFirst = Position.fromFen(setup.startFen).sideToMove == setup.playerColor
        val plies = session.moves.size
        // On the player's turn two plies go (the bot's reply and the player's move); the bot's
        // own first move, when it starts, is never taken back.
        return if (playerToMove) plies >= (if (playerMovesFirst) 2 else 3) else plies >= 1
    }

    private fun checkGameOver(): Boolean {
        val game = session.game
        val mover = game.position.sideToMove.opposite()
        val result = when (game.status) {
            GameStatus.CHECKMATE -> GameResult(mover, GameEnd.CHECKMATE)
            GameStatus.STALEMATE -> GameResult(null, GameEnd.STALEMATE)
            GameStatus.DRAW_INSUFFICIENT_MATERIAL -> GameResult(null, GameEnd.INSUFFICIENT_MATERIAL)
            // Claimable draws end the game: the bot always claims them.
            GameStatus.DRAW_FIVEFOLD_REPETITION, GameStatus.DRAW_THREEFOLD_REPETITION -> GameResult(null, GameEnd.REPETITION)
            GameStatus.DRAW_75_MOVES, GameStatus.DRAW_50_MOVES -> GameResult(null, GameEnd.FIFTY_MOVES)
            else -> null
        } ?: return false
        finish(result)
        return true
    }

    private fun finish(result: GameResult) {
        if (state.value.phase == GamePhase.OVER) return
        val toMove = turn
        checkJob?.cancel()
        // Resigned or out of time while a move was held: it was never played.
        if (state.value.pending != null) session.undo(1)
        botJob?.cancel()
        ticker?.cancel()
        evalJob?.cancel()
        session.open = false
        gradeLastMove()
        // The turn in progress still costs time, so the final clocks are what was left.
        if (result.end != GameEnd.TIMEOUT) chargeClock(toMove, withIncrement = false)
        val win = result.winner == setup.playerColor
        val feedback = when {
            result.winner == null -> BoardFeedback(BoardSound.MOVE, HapticPattern.TICK)
            win -> BoardFeedback(BoardSound.WIN, HapticPattern.LONG)
            else -> BoardFeedback(BoardSound.LOSE, HapticPattern.DOUBLE)
        }
        mutableState.update { it.copy(phase = GamePhase.OVER, result = result, hint = null, canTakeBack = false, pending = null) }
        sound(feedback)
        // Drills are practice and watched games are not the player's: neither goes in the games list.
        if (isDrill || setup.watch != null) return
        scope.launch {
            val record = record(result)
            val ok = runCatching { games.saveGame(record) }.isSuccess
            mutableState.update { it.copy(saved = true, savedGameId = record.id.takeIf { ok }) }
        }
    }

    /** The finished game as PGN, to share; null while it is still going. */
    fun pgn(): String? = state.value.result?.let { record(it).pgn }

    private fun record(result: GameResult): GameRecord {
        val sans = moveListOf(session.start, session.moves).map { it.san }
        val playerWhite = setup.playerColor == PieceColor.WHITE
        val bot = setup.bot
        return GameRecord(
            id = "bot_${bot.id}_$startedAt",
            dateMillis = startedAt,
            botName = bot.name,
            botRating = bot.rating,
            result = result.pgn,
            pgn = PgnFormatter.formatPgn(
                moves = sans,
                whitePlayer = if (playerWhite) "You" else bot.name,
                blackPlayer = if (playerWhite) bot.name else "You",
                whiteElo = if (playerWhite) null else bot.rating,
                blackElo = if (playerWhite) bot.rating else null,
                result = result.pgn,
                date = Date(startedAt),
                event = "Luft: vs ${bot.name}",
                startFen = setup.startFen,
            ),
            moveCount = session.moves.size,
            userColor = if (playerWhite) "white" else "black",
            finalFen = session.game.position.toFen(),
            uciMoves = session.moves.joinToString(" ") { it.uci },
            termination = result.end.label,
            timeClass = setup.rules.timeControl.timeClass,
        )
    }

    // ------------------------------------------------------------------ clocks

    private fun startTicker() {
        ticker = scope.launch {
            while (isActive) {
                delay(timing.tickMs)
                val side = turn
                val left = remainingFor(side) ?: return@launch
                if (left <= 0) {
                    flag(side)
                    return@launch
                }
                publishClocks()
            }
        }
    }

    /** Time left for [side] right now, counting the turn in progress. */
    private fun remainingFor(side: PieceColor): Long? {
        val stored = (if (side == PieceColor.WHITE) state.value.whiteMs else state.value.blackMs) ?: return null
        val running = state.value.phase != GamePhase.OVER && turn == side
        return if (running) stored - (clock() - turnStartedAt) else stored
    }

    /** Live clocks for the screen; the stored values change only when a move is made. */
    val liveClocks: Pair<Long?, Long?> get() = remainingFor(PieceColor.WHITE) to remainingFor(PieceColor.BLACK)

    private val clockTick = MutableStateFlow(0L)
    /** Ticks every [GameTiming.tickMs] while a clock runs, so the screen redraws the clocks. */
    val clockTicks: StateFlow<Long> = clockTick.asStateFlow()

    private fun publishClocks() {
        clockTick.value = clock()
    }

    private fun chargeClock(mover: PieceColor, withIncrement: Boolean = true) {
        val increment = if (withIncrement) setup.rules.timeControl.incrementMs else 0L
        val spent = clock() - turnStartedAt
        mutableState.update { s ->
            when (mover) {
                PieceColor.WHITE -> s.copy(whiteMs = s.whiteMs?.let { it - spent + increment })
                PieceColor.BLACK -> s.copy(blackMs = s.blackMs?.let { it - spent + increment })
            }
        }
        turnStartedAt = clock()
    }

    private fun flag(side: PieceColor) {
        mutableState.update { s -> if (side == PieceColor.WHITE) s.copy(whiteMs = 0) else s.copy(blackMs = 0) }
        // A lone king cannot win on time.
        val opponentCanMate = session.game.position.squares.any { it != null && it.color != side && it.type != PieceType.KING }
        finish(GameResult(if (opponentCanMate) side.opposite() else null, GameEnd.TIMEOUT))
    }

    // ------------------------------------------------------------------ book and eval

    private fun updateOpening() {
        if (!standardStart || tree.isEmpty) {
            mutableState.update { it.copy(inBook = false) }
            return
        }
        val match = tree.match(session.moves.map { it.uci })
        bookPlies = match.bookPlies
        updateGuide()
        mutableState.update { it.copy(opening = match.opening?.name, inBook = match.leftBookAt == null) }
    }

    private fun refreshEval() {
        evalJob?.cancel()
        if (!setup.rules.evalBar && !liveGrades && !liveReasons && !blunderGuard) return
        val fen = session.game.position.toFen()
        evalJob = scope.launch {
            // Grading looks at this position anyway, so the bar shares its search.
            if (gradesNow || (blunderGuard && !isDrill)) {
                val ply = session.moves.size
                // Switched on in the middle of a game, the last two moves are explained at once.
                if (liveReasons) for (earlier in maxOf(0, ply - 2) until ply) lookAt(earlier)
                val seen = lookAt(ply)
                publishGrades()
                if (setup.rules.evalBar && seen != null) mutableState.update { it.copy(evalCp = seen.centipawns, evalMate = seen.mate) }
                if (liveReasons) lookDeeper(ply)
                if (seen != null || !setup.rules.evalBar) return@launch
            }
            val eval = runCatching { engine.evaluate(fen, timing.evalMovetimeMs) }.getOrNull() ?: return@launch
            mutableState.update { it.copy(evalCp = eval.centipawns, evalMate = eval.mateInMoves) }
        }
    }

    // ------------------------------------------------------------------ live icons

    /** A drill already says when a move is off the line. */
    private val gradesNow: Boolean get() = (liveGrades || liveReasons) && !isDrill

    /** Turns the live icons and the explanations ([reasons]) on or off, also in the middle of a game. */
    fun setLiveGrades(on: Boolean, reasons: Boolean = false) {
        if (on == liveGrades && reasons == liveReasons) return
        liveGrades = on
        liveReasons = reasons
        publishGrades()
        if (gradesNow && state.value.phase == GamePhase.PLAYER_TURN && setup.watch == null) refreshEval()
    }

    /** Grades the moves up to this position before the bot of [color] starts to think; skipped when its clock is short. */
    private suspend fun gradeSoFar(color: PieceColor) {
        if (!gradesNow || (remainingFor(color) ?: Long.MAX_VALUE) < SHORT_CLOCK_MS) return
        // A quick reply can arrive while the position before it is still being searched.
        evalJob?.join()
        val ply = session.moves.size
        if (ply > 0) lookAt(ply - 1)
        lookAt(ply)
        publishGrades()
    }

    /** The engine's view of the position at [ply], searched once; null if the engine did not answer or the move was taken back. */
    private suspend fun lookAt(ply: Int): PlyEval? {
        grader.eval(ply)?.let { return it }
        val position = session.positions.getOrNull(ply) ?: return null
        val eval = GameReviewer.terminalEval(ply, position)
            ?: runCatching { engine.analyseWithin(position.toFen(), lines = 2, depth = GRADE_DEPTH, movetimeMs = timing.gradeMovetimeMs) }
                .onFailure { if (it is CancellationException) throw it }.getOrNull()
                ?.let { ExploreJudge.evalOf(position, it, engine.status.value.isDegraded) }
            ?: return null
        if (session.positions.getOrNull(ply) !== position) return null
        grader.put(ply, eval)
        return eval
    }

    /** A mate or stalemate ends the game before the bot thinks, and needs no search. */
    private fun gradeLastMove() {
        if (!gradesNow) return
        val ply = session.moves.size
        GameReviewer.terminalEval(ply, session.game.position)?.let { grader.put(ply, it) }
        publishGrades()
    }

    private fun publishGrades() {
        if (!gradesNow) {
            mutableState.update { it.copy(grades = emptyMap(), reasons = null) }
            return
        }
        val moves = session.moves.map { it.uci }
        for (ply in maxOf(1, moves.size - 1)..moves.size) grader.grade(ply, session.positions, moves, bookPlies)
        mutableState.update { it.copy(grades = if (liveGrades) grader.all() else emptyMap(), reasons = if (liveReasons) reasons() else null) }
    }

    private fun reasons(): Map<Int, MoveComment> = grader.moves().mapValues { (ply, move) ->
        ReviewCommentary.comment(
            move, grader.eval(ply), session.positions.getOrNull(ply), state.value.opening, before = grader.eval(ply - 1),
            player = setup.playerColor.takeIf { setup.watch == null }, previous = session.positions.getOrNull(ply - 2),
            insight = found[ply], playing = setup.watch == null,
        )
    }

    /** What the last two moves threaten and change, asked while the player thinks, so the bot is never slowed down. */
    private suspend fun lookDeeper(latest: Int) {
        for (ply in listOf(latest - 1, latest)) {
            if (ply in found) continue
            val move = grader.moves()[ply] ?: continue
            val before = grader.eval(ply - 1) ?: continue
            val after = grader.eval(ply) ?: continue
            val insight = insights.of(move, before, after, setup.playerColor)
            if (session.moves.size < ply || session.moves[ply - 1].uci != move.uci) return
            found[ply] = insight
            publishGrades()
        }
    }

    private fun forgetAfter(ply: Int) {
        grader.dropAfter(ply)
        found.keys.removeAll { it > ply }
    }

    // ------------------------------------------------------------------ opening overlay

    /** True where the overlay makes sense: a normal game the player takes part in. */
    val canGuide: Boolean get() = standardStart && battle == null && setup.watch == null

    /** Shows the next move of [openings] (none means any opening), or hides the overlay when null. */
    fun setOpeningGuide(openings: Set<String>?) {
        if (openings == guideOpenings || !canGuide) return
        guideOpenings = openings
        if (!tree.isEmpty) refreshGuide()
    }

    private fun refreshGuide() {
        guideJob?.cancel()
        val openings = guideOpenings
        if (openings == null) {
            guide = null
            updateGuide()
            return
        }
        // Reading a big opening's lines takes a moment on a slow phone, so not on the screen's thread.
        guideJob = scope.launch {
            guide = if (background != null) withContext(background) { OpeningGuide(tree, openings) } else OpeningGuide(tree, openings)
            updateGuide()
        }
    }

    private fun updateGuide() {
        val step = guide?.at(session.positions, session.moves.map { it.uci })
        mutableState.update { it.copy(guide = step) }
    }

    private fun sound(feedback: BoardFeedback) {
        mutableState.update { it.copy(sound = GameSoundEvent(++soundId, feedback)) }
    }

    private companion object {
        /** Shallower than a review, so an answer is ready while the bot "thinks". */
        const val GRADE_DEPTH = 14
        const val SHORT_CLOCK_MS = 20_000L
        /** The guard's two short searches take less than this on most phones; past it the move is let through. */
        const val GUARD_LIMIT_MS = 1_500L
    }
}
