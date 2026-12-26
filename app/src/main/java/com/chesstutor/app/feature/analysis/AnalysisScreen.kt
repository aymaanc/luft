package com.chesstutor.app.feature.analysis

import com.chesstutor.app.domain.account.ReviewCommentary
import com.chesstutor.app.domain.account.MoveDetails
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import com.chesstutor.app.domain.account.Voice
import com.chesstutor.app.domain.account.SpokenMove
import com.chesstutor.app.domain.account.MoveIdeas
import com.chesstutor.app.design.CtTextPanel
import com.chesstutor.app.core.SanFormatter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.chesstutor.app.design.CtControl
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import com.chesstutor.app.design.CtGroupLabel
import com.chesstutor.app.design.CtSegmented
import com.chesstutor.app.design.CtDialog
import com.chesstutor.app.design.CtOverflowMenu
import com.chesstutor.app.design.CtMenuItem
import com.chesstutor.app.design.CtBoardScreen
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.chesstutor.app.board.AnalysisMoveList
import com.chesstutor.app.board.AnalysisSession
import com.chesstutor.app.board.BoardArrow
import com.chesstutor.app.board.BoardEvalBar
import com.chesstutor.app.board.BoardFeedback
import com.chesstutor.app.board.BoardHost
import com.chesstutor.app.board.BoardSession
import com.chesstutor.app.board.BoardWithEvalBar
import com.chesstutor.app.board.MarkKind
import com.chesstutor.app.board.MoveMark
import com.chesstutor.app.board.SquareRing
import com.chesstutor.app.board.toggleArrow
import com.chesstutor.app.board.toggleRing
import com.chesstutor.app.core.Move
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.design.CtBadge
import com.chesstutor.app.design.CtButton
import com.chesstutor.app.design.CtEmptyState
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtTopBar
import com.chesstutor.app.design.CtType
import com.chesstutor.app.domain.account.ExploreJudge
import com.chesstutor.app.domain.account.JudgedMove
import com.chesstutor.app.domain.account.PlyEval
import com.chesstutor.app.engine.EngineLine
import com.chesstutor.app.engine.EngineService
import com.chesstutor.app.engine.EngineStatus
import com.chesstutor.app.feature.account.qualityBadge
import com.chesstutor.app.feature.account.qualityIcon
import com.chesstutor.app.feature.account.qualityColor
import com.chesstutor.app.feature.home.EXPLORE_STRENGTHS

/** A quick first look, so lines appear fast, before the search that grades the move. */
private const val GLANCE_MS = 300

/**
 * The search a move is graded on (D108): deep enough to see the bigger win a short look misses,
 * capped in time for slow phones. A position skipped too fast is looked at the same way.
 */
private const val SETTLE_DEPTH = 18
private const val SETTLE_MS = 3000

/** How long the engine thinks over its reply at full strength. */
private const val REPLY_MS = 800

private data class Drawn(val arrows: List<BoardArrow> = emptyList(), val rings: List<SquareRing> = emptyList())

/**
 * Explore (D32): a board for any position. Both sides move, or the engine answers for one
 * side ([engineSide], at [engineElo] or full strength when null). Every move is judged like a
 * move in a game review: its quality on the board and in the move list, and the coach's
 * comment. Side lines, take-backs, engine lines and drawn arrows work as in free analysis
 * (plan section 4.2). From a puzzle's "Analyse" it opens with the solution as the main line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalysisScreen(
    startFen: String,
    settings: AppSettings,
    line: List<String> = emptyList(),
    engine: EngineService?,
    onFeedback: (BoardFeedback) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    engineSide: PieceColor? = null,
    engineElo: Int? = null,
    /** The side the player has in the game this came from, so the words say whose move it was. */
    player: PieceColor? = null,
    /** How many moves of [line] are on the board to begin with. */
    openAt: Int = 0,
    /** Switches between the short explanations and the detailed ones. */
    onDetailed: (Boolean) -> Unit = {},
) {
    val parsed = remember(startFen) { Position.tryFromFen(startFen).getOrNull() }
    if (parsed == null) {
        CtScreenBackground(modifier) {
            Column(Modifier.fillMaxSize()) {
                CtTopBar(title = "Explore", onBack = onBack)
                CtEmptyState(icon = Icons.Rounded.Warning, title = "This position could not be opened", body = "The position was not valid, so there is nothing to explore.")
            }
        }
        return
    }
    val start: Position = parsed
    val session = remember(start, line) {
        AnalysisSession(start).apply {
            // Load the line as the main line, then go back to where it is opened, to step through it.
            line.forEach { uci -> runCatching { Move.fromUci(uci) }.getOrNull()?.let(::onMove) }
            toStart()
            repeat(openAt) { forward() }
        }
    }
    var opponent by remember { mutableStateOf(engineSide) }
    val me = opponent?.opposite() ?: player
    var strength by remember { mutableStateOf(engineElo) }
    // The engine answers right after the player's own move (never while stepping through a line).
    var replyDue by remember { mutableStateOf(if (line.isEmpty() && engineSide == start.sideToMove) session.currentId else null) }
    val board = remember(session) {
        object : BoardSession by session {
            override fun onMove(move: Move): BoardFeedback = session.onMove(move).also { replyDue = session.currentId }
        }
    }
    val state by session.state.collectAsState()
    val view by session.view.collectAsState()
    var whiteAtBottom by remember { mutableStateOf((engineSide?.opposite() ?: player ?: start.sideToMove) == PieceColor.WHITE) }
    var drawing by remember { mutableStateOf(false) }
    // Engine lines give the answer away in a game against the engine, so they start hidden there.
    var showLines by remember { mutableStateOf(engineSide == null) }
    var thinking by remember { mutableStateOf(false) }
    val drawn = remember { mutableStateMapOf<Int, Drawn>() }
    val evals = remember { mutableStateMapOf<Int, PlyEval>() }
    // Only finished searches grade a move, so a verdict does not change while the engine deepens (Phase 13B).
    val settled = remember { mutableStateMapOf<Int, PlyEval>() }
    val judged = remember { mutableStateMapOf<Int, JudgedMove>() }
    val engineStatus by (engine?.status?.collectAsState() ?: remember { mutableStateOf(EngineStatus()) })

    var lines by remember { mutableStateOf<List<EngineLine>>(emptyList()) }
    var search by remember { mutableStateOf<SearchProgress?>(null) }
    LaunchedEffect(state.version, opponent, strength) {
        lines = emptyList()
        search = null
        val node = session.currentId
        val parentId = session.parentId
        val previous = state.previous
        val position = state.position
        if (engine == null) return@LaunchedEffect
        val lite = { engine.status.value.isDegraded }
        if (state.legalMoves.isNotEmpty()) search = SearchProgress(null)
        // The position before the last move needs the engine's view too, to judge that move.
        if (parentId != null && previous != null && evals[parentId] == null) {
            ExploreJudge.evalOf(previous, engine.analyseWithin(previous.toFen(), lines = 3, depth = SETTLE_DEPTH, movetimeMs = SETTLE_MS), lite())?.let {
                evals[parentId] = it
                if (settled[parentId] == null) settled[parentId] = it
            }
        }
        if (state.legalMoves.isEmpty()) {
            ExploreJudge.evalOf(position, emptyList())?.let {
                evals[node] = it
                settled[node] = it
            }
            return@LaunchedEffect
        }
        val fen = position.toFen()
        var firstPick: String? = null
        for (settle in listOf(false, true)) {
            val result = if (!settle) engine.analyse(fen, lines = 3, movetimeMs = GLANCE_MS)
            else coroutineScope {
                val found = MutableStateFlow<List<EngineLine>>(emptyList())
                val watching = launch {
                    found.collect { seen ->
                        val depth = seen.firstOrNull()?.depth ?: return@collect
                        // The search starts again from nothing: what the first look already saw is not news.
                        if (depth <= (lines.firstOrNull()?.depth ?: 0)) return@collect
                        lines = seen
                        search = SearchProgress(depth)
                    }
                }
                engine.analyseLive(fen, lines = 3, depth = SETTLE_DEPTH, movetimeMs = SETTLE_MS) { found.value = it }.also { watching.cancel() }
            }
            if (result.isNotEmpty()) {
                lines = result
                val pick = result.first().firstMove
                if (!settle) firstPick = pick
                search = SearchProgress(result.first().depth, done = settle, changedFrom = firstPick.takeIf { settle && it != pick })
                ExploreJudge.evalOf(position, result, lite())?.let {
                    evals[node] = it
                    if (settle) settled[node] = it
                }
            } else if (settle) search = null
        }
        if (opponent == position.sideToMove && replyDue == node) {
            thinking = true
            val choice = strength?.let { engine.botMove(fen, it) } ?: engine.bestMove(fen, REPLY_MS)
            thinking = false
            replyDue = null
            state.legalMoves.firstOrNull { it.uci == choice?.uci }?.let { onFeedback(session.onMove(it)) }
        }
    }

    // The move on the board, judged once both positions have the engine's view.
    val current = session.currentId
    val parentId = session.parentId
    val verdict = remember(state.version, settled[parentId], settled[current], me) {
        val before = parentId?.let { settled[it] }
        val after = settled[current]
        val previous = state.previous
        val move = state.lastMove
        if (before == null || after == null || previous == null || move == null) null
        else ExploreJudge.judge(previous, move.uci, before, after, player = me, previous = session.positionBeforePrevious)
    }
    LaunchedEffect(verdict) { verdict?.let { judged[current] = it } }
    val insight = rememberInsight(engine, verdict?.move, parentId?.let { settled[it] }, settled[current], me, ready = search?.done != false && !thinking)

    val best = lines.firstOrNull()
    val engineArrows = if (!showLines) emptyList() else lines.mapIndexedNotNull { i, line ->
        val move = line.firstMove?.let { runCatching { Move.fromUci(it) }.getOrNull() } ?: return@mapIndexedNotNull null
        BoardArrow(move.from, move.to, if (i == 0) MarkKind.BEST else MarkKind.ALTERNATIVE)
    }
    val mine = drawn[current] ?: Drawn()
    val shown = remember(verdict, judged[current], insight) {
        val plain = verdict ?: judged[current]
        if (insight == null || plain == null) plain
        else plain.copy(comment = ReviewCommentary.comment(plain.move, settled[current], state.position, before = parentId?.let { settled[it] }, player = me, previous = session.positionBeforePrevious, insight = insight))
    }
    val quality = shown?.move?.quality
    val badge = shown?.let { j ->
        state.lastMove?.let { qualityBadge(it.to, j.move.quality) }
    }
    val marks = judged.mapValues { (_, j) -> MoveMark(j.move.quality.symbol, qualityColor(j.move.quality), j.move.quality.label, icon = qualityIcon(j.move.quality)) }

    // Whose move the engine's choice is, and why, from its own line.
    val bestSan = best?.firstMove?.let { uci -> state.legalMoves.firstOrNull { it.uci == uci } }?.let { SanFormatter.format(state.position, it) }
    val advice = remember(state.version, best, me) {
        val san = bestSan ?: return@remember null
        val voice = Voice(state.position.sideToMove, me)
        val mate = best.mateInMoves?.let { if (state.position.sideToMove == PieceColor.WHITE) it else -it }
        val idea = MoveIdeas.of(state.position, best.moves.first(), best.moves, voice, state.previous, mate)
        val why = idea?.let { "It $it." } ?: MoveIdeas.plan(state.position, best.moves)?.let { "The expected line is $it." }
        "${voice.whose.replaceFirstChar(Char::uppercaseChar)} best move is ${SpokenMove.inSentence(san)}." to why
    }
    // The detailed level, once the search is done: a line still being looked at would keep rewriting itself.
    val details = remember(shown, insight, advice, search?.done, settings.detailedReasons) {
        val previous = state.previous
        when {
            !settings.detailedReasons -> emptyList()
            shown != null -> MoveDetails.of(shown.move, parentId?.let { settled[it] }, settled[current], me, session.positionBeforePrevious, insight)
            search?.done == true && best != null -> MoveDetails.ofChoice(state.position, best.moves, me, previous)
            else -> emptyList()
        }
    }
    val changed = search?.changedFrom?.let { uci -> state.legalMoves.firstOrNull { it.uci == uci } }?.let { SanFormatter.format(state.position, it) }

    var engineOpen by remember { mutableStateOf(false) }
    val tryAgain: (() -> Unit)? = if (quality?.isError == true) session::back else null
    val menu = buildList {
        add(CtMenuItem("Flip board") { whiteAtBottom = !whiteAtBottom })
        add(CtMenuItem(if (showLines) "Hide engine lines" else "Show engine lines") { showLines = !showLines })
        add(CtMenuItem(detailLabel(settings.detailedReasons)) { onDetailed(!settings.detailedReasons) })
        add(CtMenuItem("Play the engine") { engineOpen = true })
        add(CtMenuItem(if (drawing) "Stop drawing" else "Draw arrows") { drawing = !drawing })
        if (view.inVariation) {
            add(CtMenuItem("Make main line", onClick = session::promoteCurrent))
            add(CtMenuItem("Delete line", destructive = true, onClick = session::deleteCurrent))
        }
    }

    CtBoardScreen(
        title = "Explore",
        subtitle = me?.let { "You play ${if (it == PieceColor.WHITE) "White" else "Black"}" },
        onBack = onBack,
        modifier = modifier,
        actions = { CtOverflowMenu(menu) },
        zone = {
            if (engineStatus.isDegraded) {
                CtBadge(text = "Lite engine: Stockfish is not answering", icon = Icons.Rounded.Warning)
            }
            val searching = @Composable {
                if (!thinking) search?.let { SearchLine(it, changed) }
                else SearchLine(SearchProgress(null), text = "The engine is choosing its move…")
            }
            CtTextPanel(about = current) {
                when {
                    shown != null -> {
                        Text(shown.comment.headline, style = CtType.TitleSmall)
                        searching()
                        Text(shown.comment.detail, style = CtType.Chat)
                        DetailParts(details)
                    }
                    // In a game against the engine its lines start hidden, and so does its advice.
                    showLines && advice != null && !(thinking || opponent == state.position.sideToMove) -> {
                        Text(advice.first, style = CtType.TitleSmall)
                        searching()
                        advice.second?.let { Text(it, style = CtType.Chat) }
                        if (state.lastMove == null) Text("Play a move to see how good it was.", style = CtType.Chat)
                        DetailParts(details)
                    }
                    else -> {
                        if (state.lastMove == null) Text("Play a move to see how good it was.", style = CtType.Chat)
                        searching()
                    }
                }
            }
        },
        under = { AnalysisMoveList(view = view, onSelect = session::goTo, marks = marks) },
        board = {
            BoardWithEvalBar(
                evalBar = { barModifier -> BoardEvalBar(best?.centipawns, best?.mateInMoves, whiteAtBottom, barModifier) },
            ) { boardModifier ->
                BoardHost(
                    session = board,
                    theme = settings.boardTheme,
                    modifier = boardModifier,
                    whiteAtBottom = whiteAtBottom,
                    showCoordinates = settings.showCoordinates,
                    showLegalDots = settings.showLegalDots,
                    autoQueen = settings.autoQueen,
                    arrows = engineArrows + mine.arrows,
                    rings = mine.rings,
                    onFeedback = onFeedback,
                    drawMode = drawing,
                    onDrawArrow = { from, to ->
                        val now = drawn[current] ?: Drawn()
                        drawn[current] = now.copy(arrows = toggleArrow(now.arrows, BoardArrow(from, to, MarkKind.USER)))
                    },
                    onDrawRing = { square ->
                        val now = drawn[current] ?: Drawn()
                        drawn[current] = now.copy(rings = toggleRing(now.rings, SquareRing(square)))
                    },
                    lastMoveColor = quality?.let { qualityColor(it).copy(alpha = 0.55f).toArgb().toLong() and 0xFFFFFFFFL },
                    badge = badge,
                )
            }
        },
        controls = {
            CtControl(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", description = "Previous move", onClick = session::back, enabled = view.canGoBack)
            CtControl(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next", description = "Next move", onClick = session::forward, enabled = view.canGoForward)
            if (tryAgain != null) CtControl(Icons.AutoMirrored.Rounded.Undo, "Try again", onClick = tryAgain)
        },
        overlay = {
            CtDialog(visible = engineOpen, onDismiss = { engineOpen = false }) {
                Text("Play the engine", style = CtType.Headline)
                OpponentPicker(
                    opponent = opponent,
                    strength = strength,
                    onOpponent = { side ->
                        opponent = side
                        // Choosing the side to move hands the engine the next move at once.
                        replyDue = if (side == state.position.sideToMove) session.currentId else null
                        if (side != null) whiteAtBottom = side == PieceColor.BLACK
                    },
                    onStrength = { strength = it },
                )
                CtButton(text = "Done", onClick = { engineOpen = false }, modifier = Modifier.fillMaxWidth())
            }
        },
    )
}

/** "+0.9", "−2.3" or "M3" from White's side; null before the engine answers. */
internal fun evalText(cp: Int?, mate: Int?): String? = when {
    mate != null && mate != 0 -> "M${kotlin.math.abs(mate)}"
    cp != null -> (if (cp >= 0) "+" else "−") + String.format(java.util.Locale.UK, "%.1f", kotlin.math.abs(cp) / 100.0)
    else -> null
}

/** Who the engine plays, and how strongly. */
@Composable
private fun OpponentPicker(opponent: PieceColor?, strength: Int?, onOpponent: (PieceColor?) -> Unit, onStrength: (Int?) -> Unit) {
    Column {
        CtGroupLabel("The engine plays")
        CtSegmented(options = listOf(null, PieceColor.WHITE, PieceColor.BLACK), selected = opponent, label = { it?.let { c -> if (c == PieceColor.WHITE) "White" else "Black" } ?: "Nobody" }, onSelect = onOpponent)
        if (opponent != null) {
            CtGroupLabel("Strength")
            CtSegmented(options = EXPLORE_STRENGTHS, selected = strength, label = { it?.toString() ?: "Full" }, onSelect = onStrength)
        }
    }
}
