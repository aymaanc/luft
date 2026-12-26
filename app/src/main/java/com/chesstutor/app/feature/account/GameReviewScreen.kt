package com.chesstutor.app.feature.account

import com.chesstutor.app.feature.analysis.rememberInsight
import com.chesstutor.app.domain.account.MoveInsight
import com.chesstutor.app.feature.analysis.detailLabel
import com.chesstutor.app.feature.analysis.DetailParts
import com.chesstutor.app.domain.account.MoveDetails
import com.chesstutor.app.feature.analysis.SearchProgress
import com.chesstutor.app.feature.analysis.SearchLine
import com.chesstutor.app.domain.account.SpokenMove
import com.chesstutor.app.domain.account.PlyEval
import com.chesstutor.app.domain.account.GameAnalyzer
import com.chesstutor.app.domain.account.ExploreJudge
import com.chesstutor.app.domain.account.MistakeCauses
import com.chesstutor.app.domain.account.MistakeCause
import com.chesstutor.app.design.CtDialog
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.mutableIntStateOf
import com.chesstutor.app.design.CtTail
import com.chesstutor.app.design.CtTextPanel
import androidx.compose.ui.graphics.Brush
import com.chesstutor.app.board.SideTones
import com.chesstutor.app.design.CtSpeechBubble
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import com.chesstutor.app.design.CtMenuItem
import com.chesstutor.app.design.CtOverflowMenu
import com.chesstutor.app.design.CtControl
import com.chesstutor.app.design.GradeColor
import com.chesstutor.app.design.CtBoardScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.chesstutor.app.board.AnalysisSession
import com.chesstutor.app.board.BoardArrow
import com.chesstutor.app.board.BoardEvalBar
import com.chesstutor.app.board.BoardFeedback
import com.chesstutor.app.board.BoardHost
import com.chesstutor.app.board.BoardWithEvalBar
import com.chesstutor.app.board.EngineLinesPanel
import com.chesstutor.app.board.MarkKind
import com.chesstutor.app.board.NotationToken
import com.chesstutor.app.board.SquareBadge
import com.chesstutor.app.core.Square
import androidx.compose.ui.graphics.vector.ImageVector
import com.chesstutor.app.board.moveListOf
import com.chesstutor.app.board.toggleArrow
import com.chesstutor.app.core.Move
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.core.Position
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.design.CtBadge
import com.chesstutor.app.design.CtButton
import com.chesstutor.app.design.CtButtonStyle
import com.chesstutor.app.design.CtCard
import com.chesstutor.app.design.CtChip
import com.chesstutor.app.design.CtColors
import com.chesstutor.app.design.CtMetalIcon
import com.chesstutor.app.design.CtProgressBar
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtSectionHeader
import com.chesstutor.app.design.CtShapes
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtTopBar
import com.chesstutor.app.design.CtType
import com.chesstutor.app.design.ctPressable
import com.chesstutor.app.domain.account.GameReview
import com.chesstutor.app.domain.account.GameSummary
import com.chesstutor.app.domain.account.MoveQuality
import com.chesstutor.app.domain.account.ReviewCommentary
import com.chesstutor.app.domain.account.ReviewedMove
import com.chesstutor.app.engine.EngineLine
import com.chesstutor.app.engine.EngineService
import java.util.Locale

/** What the review screen can do. */
data class ReviewActions(
    val onAnalyse: () -> Unit = {},
    val onAnalyseAgain: () -> Unit = {},
    val onStop: () -> Unit = {},
    /** "Practise this mistake": adds the position to the mistakes review. */
    val onPractise: (ReviewedMove) -> Unit = {},
    val onFeedback: (BoardFeedback) -> Unit = {},
    val onBack: () -> Unit = {},
    /** Switches between the short explanations and the detailed ones. */
    val onDetailed: (Boolean) -> Unit = {},
    /** "Explore from here": Explore on this position, with the rest of the game as its main line. */
    val onExplore: (fen: String, line: List<String>) -> Unit = { _, _ -> },
)

/**
 * Game review (plan 6.4), in two steps like the big sites: a summary (the verdict in words,
 * the evaluation graph, both players' accuracy and move-quality counts, key moments), then
 * "Start review" walks through the game on the board in review mode (`BoardConfig.REVIEW`):
 * each move is explained, the move is tinted by its quality, a horizontal move list
 * follows the game, and "Best" plays the engine's move as a side line.
 */
@Composable
fun GameReviewScreen(
    state: ReviewState,
    settings: AppSettings,
    engine: EngineService?,
    actions: ReviewActions,
    modifier: Modifier = Modifier,
    /** Opens straight on the board at this ply (tests and deep links); null shows the summary. */
    startPly: Int? = null,
) {
    val game = state.game
    CtScreenBackground(modifier) {
        if (game == null) {
            Column(Modifier.fillMaxSize()) { CtTopBar(title = "Game review", subtitle = "This game is no longer saved", onBack = actions.onBack) }
            return@CtScreenBackground
        }
        var boardPly by rememberSaveable { mutableStateOf(startPly ?: -1) }
        if (boardPly < 0) {
            ReviewSummary(game, state, settings.playerName, actions, onStart = { ply -> boardPly = ply })
        } else {
            ReviewBoard(game, state, settings, engine, actions, startPly = boardPly, onSummary = { boardPly = -1 })
        }
    }
}

// ------------------------------------------------------------------ summary

@Composable
private fun BoxScope.ReviewSummary(game: GameSummary, state: ReviewState, playerName: String, actions: ReviewActions, onStart: (Int) -> Unit) {
    val review = state.review
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val practised = remember(game.id) { mutableStateListOf<Int>() }
    val white = if (game.userColor == PieceColor.WHITE) "You" else game.opponent
    val black = if (game.userColor == PieceColor.BLACK) "You" else game.opponent

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 128.dp)) {
        CtTopBar(title = "Game review", onBack = actions.onBack)
        Column(Modifier.padding(horizontal = CtSpacing.gutter), verticalArrangement = Arrangement.spacedBy(CtSpacing.md)) {
            AnalysisStatus(state, review, actions)
            // While the analysis runs, the graph growing across the width is the progress.
            if (review != null && (review.moves.isNotEmpty() || state.job?.running == true)) {
                CtSpeechBubble(modifier = Modifier.fillMaxWidth(), tail = CtTail.None) {
                    Text(
                        if (state.job?.running == true && !review.complete) "Checking your game move by move. The graph fills in along the way."
                        else ReviewCommentary.summary(review, game.userColor, game.outcome, playerName),
                        style = CtType.Body.copy(color = CtColors.Text),
                    )
                }
                EvalGraph(
                    points = review.graph,
                    totalPositions = review.totalPlies + 1,
                    currentPly = selected,
                    qualities = review.moves.associate { it.ply to it.quality },
                    onSelect = { ply -> selected = ply },
                )
                GraphReadout(review, state, selected, onOpen = onStart)
                PlayersAndCounts(review, white, black)
                val moments = review.keyMoments(game.userColor)
                if (moments.isNotEmpty()) {
                    CtSectionHeader(title = "Key moments")
                    moments.forEach { moment ->
                        KeyMoment(
                            move = moment,
                            added = moment.ply in practised,
                            onShow = { onStart(moment.ply) },
                            onPractise = {
                                practised += moment.ply
                                actions.onPractise(moment)
                            },
                        )
                    }
                }
            }
        }
    }
    // The page fades out under the button, and room is kept below the list, so nothing hides behind it (D104).
    val page = CtColors.Bg
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.35f to page))
            .navigationBarsPadding()
            .padding(start = CtSpacing.gutter, end = CtSpacing.gutter, top = CtSpacing.xl, bottom = CtSpacing.gutter),
    ) {
        CtButton(
            text = "Start review",
            icon = Icons.Rounded.PlayArrow,
            onClick = { onStart(1.coerceAtMost(review?.totalPlies ?: 0)) },
            enabled = game.moves.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** What the graph shows at the tapped point: the move, its quality and the evaluation. */
@Composable
private fun GraphReadout(review: GameReview, state: ReviewState, selected: Int?, onOpen: (Int) -> Unit) {
    val ply = selected ?: return
    val move = review.move(ply)
    Row(
        modifier = Modifier.fillMaxWidth().clip(CtShapes.CardSmall).background(CtColors.Surface).padding(CtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CtSpacing.sm),
    ) {
        if (move != null) QualityIcon(move.quality, size = 28)
        Column(Modifier.weight(1f)) {
            Text(move?.let { "${it.numberLabel} ${it.san}: ${it.quality.label.lowercase()}" } ?: "Start of the game", style = CtType.Label)
            Text("Evaluation ${ReviewCommentary.evalLabel(state.evals[ply]).ifEmpty { "–" }}, White's chances ${percent(review.graph.getOrNull(ply)?.times(100.0))}", style = CtType.Caption)
        }
        CtChip(text = "Show", onClick = { onOpen(ply) })
    }
}

@Composable
private fun PlayersAndCounts(review: GameReview, white: String, black: String) {
    val w = review.report(PieceColor.WHITE)
    val b = review.report(PieceColor.BLACK)
    CtCard(modifier = Modifier.fillMaxWidth()) {
        // Each player's name and accuracy in one box, over their column of counts.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            AccuracyBox(white, w.accuracy, light = true, modifier = Modifier.width(COLUMN))
            Spacer(Modifier.width(GAP))
            AccuracyBox(black, b.accuracy, light = false, modifier = Modifier.width(COLUMN))
        }
        Spacer(Modifier.height(CtSpacing.md))
        SUMMARY_ORDER.forEach { q ->
            Row(Modifier.fillMaxWidth().padding(vertical = CtSpacing.xxs), verticalAlignment = Alignment.CenterVertically) {
                Text(q.label, style = CtType.BodySmall.copy(color = CtColors.Text), modifier = Modifier.weight(1f))
                // Each count sits right under its player's accuracy box, the icon in the gap between.
                CountText(w.count(q), countColor(q), Modifier.width(COLUMN))
                Box(Modifier.width(GAP), contentAlignment = Alignment.Center) { QualityIcon(q, size = 26) }
                CountText(b.count(q), countColor(q), Modifier.width(COLUMN))
            }
        }
        if (!review.complete) Text("Counting so far: the analysis is not finished.", style = CtType.Caption)
    }
}

/** The summary's rows, best first, as Chess.com lists them. */
private val SUMMARY_ORDER = listOf(
    MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.BEST, MoveQuality.EXCELLENT, MoveQuality.GOOD, MoveQuality.BOOK,
    MoveQuality.FORCED, MoveQuality.INACCURACY, MoveQuality.MISS, MoveQuality.MISTAKE, MoveQuality.BLUNDER,
)

/** A count's colour: the quality's own, except Book's neutral chip colour, which would not read as text. */
@Composable
@ReadOnlyComposable
private fun countColor(quality: MoveQuality): Color = if (quality == MoveQuality.BOOK) CtColors.Text2 else qualityTextOnPage(quality)

/** The two player columns of the summary, and the gap between them that holds the quality icons. */
private val COLUMN = 88.dp
private val GAP = 36.dp

/** A player's name over their accuracy, in the colour they played, in both themes (D104). */
@Composable
private fun AccuracyBox(name: String, accuracy: Double?, light: Boolean, modifier: Modifier) {
    val ink = if (light) SideTones.OnWhite else SideTones.OnBlack
    Column(
        modifier = modifier
            .clip(CtShapes.CardSmall)
            .background(if (light) SideTones.White else SideTones.Black)
            .then(if (light) Modifier.border(1.dp, CtColors.Line, CtShapes.CardSmall) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = CtSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(name, style = CtType.Caption.copy(color = ink.copy(alpha = 0.75f)), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(accuracy?.let { String.format(Locale.UK, "%.1f", it) } ?: "–", style = CtType.Number.copy(color = ink))
    }
}

@Composable
private fun CountText(count: Int, color: Color, modifier: Modifier) {
    Text("$count", style = CtType.Label.copy(color = if (count == 0) CtColors.Text3 else color), textAlign = TextAlign.Center, modifier = modifier)
}

// ------------------------------------------------------------------ board

@Composable
private fun ReviewBoard(
    game: GameSummary,
    state: ReviewState,
    settings: AppSettings,
    engine: EngineService?,
    actions: ReviewActions,
    startPly: Int,
    onSummary: () -> Unit,
) {
    val startFen = game.startFen ?: Position.STARTING_FEN
    // The game is the main line; the node id of each of its positions is kept to match plies.
    val (session, mainIds) = remember(game.id) {
        val start = Position.tryFromFen(startFen).getOrElse { Position.initial() }
        val s = AnalysisSession(start)
        val ids = mutableListOf(s.currentId)
        for (uci in game.moves) {
            val move = runCatching { Move.fromUci(uci) }.getOrNull() ?: break
            if (s.state.value.legalMoves.none { it.uci == move.uci }) break
            s.onMove(move)
            ids += s.currentId
        }
        s.goTo(ids[startPly.coerceIn(0, ids.lastIndex)])
        s to ids.toList()
    }
    val entries = remember(game.id) {
        val start = Position.tryFromFen(startFen).getOrElse { Position.initial() }
        moveListOf(start, game.moves.mapNotNull { runCatching { Move.fromUci(it) }.getOrNull() })
    }
    val board by session.state.collectAsState()
    val view by session.view.collectAsState()
    var whiteAtBottom by rememberSaveable { mutableStateOf(game.userColor == PieceColor.WHITE) }
    var showLines by rememberSaveable { mutableStateOf(false) }
    var drawing by remember { mutableStateOf(false) }
    var gradesOpen by rememberSaveable { mutableStateOf(false) }
    val drawn = remember(game.id) { mutableStateMapOf<Int, List<BoardArrow>>() }
    val ply = mainIds.indexOf(view.currentId).takeIf { it >= 0 }
    val review = state.review
    val move = ply?.takeIf { it > 0 }?.let { review?.move(it) }
    val cached = ply?.let { state.evals[it] }

    // Live engine lines for side lines and positions not analysed yet (not while the analysis runs: it needs the engine).
    var live by remember { mutableStateOf<List<EngineLine>>(emptyList()) }
    var search by remember { mutableStateOf<SearchProgress?>(null) }
    LaunchedEffect(board.version, cached == null, state.job == null) {
        live = emptyList()
        search = null
        if (engine == null || cached != null || state.job != null || board.legalMoves.isEmpty()) return@LaunchedEffect
        val fen = board.position.toFen()
        for (movetime in listOf(300, 1200)) {
            search = SearchProgress(live.firstOrNull()?.depth)
            val result = engine.analyse(fen, lines = 3, movetimeMs = movetime)
            if (result.isNotEmpty()) live = result
        }
        search = SearchProgress(live.firstOrNull()?.depth, done = true)
    }
    val lines = if (cached != null && cached.bestMove.isNotEmpty()) {
        listOf(EngineLine(rank = 1, moves = cached.line.ifEmpty { listOf(cached.bestMove) }, centipawns = cached.centipawns, mateInMoves = cached.mate, depth = cached.depth))
    } else {
        live
    }
    val evalCp = cached?.centipawns ?: lines.firstOrNull()?.centipawns
    val evalMate = cached?.mate ?: lines.firstOrNull()?.mateInMoves
    val tint = move?.let { qualityColor(it.quality) }
    val badge = move?.let { m ->
        runCatching { Move.fromUci(m.uci) }.getOrNull()?.let { qualityBadge(it.to, m.quality) }
    }

    fun goToPly(target: Int) {
        mainIds.getOrNull(target)?.let(session::goTo)
    }

    // Play: steps through the game and stops at the next key moment (a capture, check,
    // castling or a slip), the end, or a side line.
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        while (playing) {
            delay(PLAY_STEP_MS)
            if (!session.view.value.canGoForward) break
            session.forward()
            val reached = mainIds.indexOf(session.currentId)
            if (reached <= 0 || isKeyMoment(entries.getOrNull(reached - 1)?.san.orEmpty(), review?.move(reached)?.quality)) break
        }
        playing = false
    }

    // Show why: the engine's line that proves the point, played out on the board.
    var why by remember { mutableStateOf<ReviewedMove?>(null) }
    var whyRun by remember { mutableIntStateOf(0) }
    LaunchedEffect(whyRun) {
        val m = why ?: return@LaunchedEffect
        val (from, line) = whyLine(m, state)
        goToPly(from)
        for (uci in line.take(WHY_PLIES)) {
            delay(PLAY_STEP_MS)
            if (why != m) break
            val next = session.state.value.legalMoves.firstOrNull { it.uci == uci } ?: break
            actions.onFeedback(session.onMove(next))
        }
    }

    // Retry: the position before a slip, to find something better.
    var retry by remember { mutableStateOf<ReviewedMove?>(null) }
    var verdict by remember { mutableStateOf<RetryVerdict>(RetryVerdict.Waiting) }
    LaunchedEffect(retry, view.currentId) {
        val m = retry ?: return@LaunchedEffect
        val from = mainIds[m.ply - 1]
        if (session.currentId == from) return@LaunchedEffect
        val uci = session.state.value.lastMove?.uci
        val before = Position.tryFromFen(m.fenBefore).getOrNull()
        // Anywhere but one move on from the start of the try means the player has gone elsewhere.
        if (uci == null || before == null || session.state.value.previous?.toFen() != before.toFen()) {
            retry = null
            return@LaunchedEffect
        }
        verdict = RetryVerdict.Checking
        verdict = judgeRetry(m, before, uci, session.state.value.position, state.evals[m.ply - 1], engine)
        if (verdict is RetryVerdict.No) {
            delay(RETRY_BACK_MS)
            if (retry == m) session.goTo(from)
        }
    }
    fun leaveModes() {
        playing = false
        why = null
        retry = null
    }

    val explained = why?.takeIf { ply == null } ?: move
    val insight = rememberInsight(engine, explained, explained?.let { state.evals[it.ply - 1] }, explained?.let { state.evals[it.ply] }, game.userColor, ready = state.job == null && retry == null && search?.done != false)
    val (headline, detail) = retry?.let { retryComment(it, verdict) }
        ?: why?.takeIf { ply == null }?.let { m ->
            val c = ReviewCommentary.comment(m, state.evals[m.ply], remember(game.id, m.ply) { GamePositions.after(game, m.ply) }, before = state.evals[m.ply - 1], player = game.userColor, previous = remember(game.id, m.ply) { GamePositions.after(game, m.ply - 2) }, insight = insight)
            "Why ${c.headline.replaceFirstChar(Char::lowercaseChar)}" to c.detail
        }
        ?: reviewComment(game, state, ply, move, insight)
    val san = ply?.takeIf { it > 0 }?.let { p -> entries.getOrNull(p - 1)?.let { e -> listOfNotNull(e.numberLabel, e.san).joinToString(" ") } }
    val showBest = {
        (retry ?: move)?.let { m ->
            leaveModes()
            goToPly(m.ply - 1)
            runCatching { Move.fromUci(m.bestMove) }.getOrNull()
                ?.takeIf { best -> session.state.value.legalMoves.any { it.uci == best.uci } }
                ?.let { actions.onFeedback(session.onMove(it)) }
        }
        Unit
    }
    CtBoardScreen(
        title = "Game review",
        onBack = actions.onBack,
        actions = {
            CtOverflowMenu(
                listOf(
                    CtMenuItem("Summary", onClick = onSummary),
                    CtMenuItem("Explore from here") {
                        playing = false
                        // On the game's line, what really happened next comes along to compare.
                        actions.onExplore(board.position.toFen(), ply?.let { game.moves.drop(it) }.orEmpty())
                    },
                    CtMenuItem(detailLabel(settings.detailedReasons)) { actions.onDetailed(!settings.detailedReasons) },
                    CtMenuItem("How grades work") { gradesOpen = true },
                    CtMenuItem("Flip board") { whiteAtBottom = !whiteAtBottom },
                    CtMenuItem(if (showLines) "Hide engine lines" else "Show engine lines") { showLines = !showLines },
                    CtMenuItem(if (drawing) "Stop drawing" else "Draw arrows") { drawing = !drawing },
                ),
            )
        },
        zone = {
            CtTextPanel(about = view.currentId) {
                // The verdict on this move: its grade, what it was and the evaluation after it, then the explanation.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CtSpacing.sm)) {
                    if (move != null && retry == null) QualityIcon(move.quality, size = 26)
                    Column(Modifier.weight(1f)) {
                        Text(headline, style = CtType.TitleSmall)
                        if (san != null && retry == null) Text(san, style = CtType.Caption, maxLines = 1)
                    }
                    if (move != null && retry == null) {
                        Text(
                            ReviewCommentary.evalLabel(state.evals[ply]),
                            style = CtType.Label,
                            modifier = Modifier.clip(CtShapes.Chip).background(CtColors.Bg).padding(horizontal = 10.dp, vertical = CtSpacing.xs),
                        )
                    }
                }
                Text(detail, style = CtType.Chat)
                if (retry == null) search?.let { SearchLine(it) }
                if (retry != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(CtSpacing.sm)) {
                        if (verdict !is RetryVerdict.Yes) CtChip(text = "Show answer", onClick = { showBest() })
                        CtChip(text = "Back to game", onClick = {
                            val m = retry
                            leaveModes()
                            if (m != null) goToPly(m.ply)
                        })
                    }
                } else if (move != null && move.quality.isError) {
                    Row(horizontalArrangement = Arrangement.spacedBy(CtSpacing.sm)) {
                        if (whyLine(move, state).second.isNotEmpty()) {
                            CtChip(text = "Show why", onClick = {
                                leaveModes()
                                why = move
                                whyRun++
                            })
                        }
                        if (move.mover == game.userColor) {
                            CtChip(text = "Retry", onClick = {
                                leaveModes()
                                verdict = RetryVerdict.Waiting
                                goToPly(move.ply - 1)
                                retry = move
                            })
                        }
                    }
                } else if (ply == null) {
                    CtChip(text = "Back to the game", onClick = {
                        val m = why
                        leaveModes()
                        if (m != null) {
                            goToPly(m.ply)
                            return@CtChip
                        }
                        goToPly(backToGamePly(mainIds, view.tokens.map { (it as? NotationToken.MoveToken)?.nodeId }, view.currentId))
                    })
                }
                // Not during a retry, where it would give the answer away.
                if (move != null && retry == null && settings.detailedReasons) {
                    DetailParts(remember(move, state.evals, insight) { MoveDetails.of(move, state.evals[move.ply - 1], state.evals[move.ply], game.userColor, GamePositions.after(game, move.ply - 2), insight) })
                }
            }
            if (showLines) {
                EngineLinesPanel(
                    position = board.position,
                    lines = lines,
                    engineName = if (cached != null) "Stockfish (saved)" else "Stockfish",
                    onPlayLine = { line ->
                        line.firstMove?.let { uci -> runCatching { Move.fromUci(uci) }.getOrNull() }
                            ?.takeIf { m -> board.legalMoves.any { it.uci == m.uci } }
                            ?.let { actions.onFeedback(session.onMove(it)) }
                    },
                )
            }
        },
        under = { MoveStrip(entries, review, current = ply, onSelect = { target -> leaveModes(); goToPly(target) }) },
        board = {
            BoardWithEvalBar(
                evalBar = { barModifier -> BoardEvalBar(evalCp, evalMate, whiteAtBottom, barModifier) },
            ) { boardModifier ->
                BoardHost(
                    session = session,
                    theme = settings.boardTheme,
                    modifier = boardModifier,
                    whiteAtBottom = whiteAtBottom,
                    showCoordinates = settings.showCoordinates,
                    showLegalDots = settings.showLegalDots,
                    autoQueen = settings.autoQueen,
                    arrows = drawn[view.currentId].orEmpty(),
                    onFeedback = actions.onFeedback,
                    drawMode = drawing,
                    onDrawArrow = { from, to -> drawn[view.currentId] = toggleArrow(drawn[view.currentId].orEmpty(), BoardArrow(from, to, MarkKind.USER)) },
                    lastMoveColor = tint?.copy(alpha = 0.55f)?.toArgb()?.toLong()?.and(0xFFFFFFFFL),
                    badge = badge,
                )
            }
        },
        controls = {
            CtControl(
                icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = if (playing) "Pause" else "Play",
                description = if (playing) "Pause" else "Play to the next key moment",
                enabled = playing || view.canGoForward,
                onClick = { val start = !playing; leaveModes(); playing = start },
            )
            CtControl(
                icon = Icons.Rounded.Star,
                label = "Best",
                description = "Show best",
                enabled = move != null && canShowBest(move),
                onClick = showBest,
            )
            CtControl(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                label = "Back",
                description = "Back one move",
                enabled = view.canGoBack,
                onClick = { leaveModes(); session.back() },
            )
            CtControl(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                label = "Next",
                description = "Next move",
                enabled = view.canGoForward,
                onClick = { leaveModes(); session.forward() },
            )
        },
        overlay = {
            CtDialog(visible = gradesOpen, onDismiss = { gradesOpen = false }) { HowGradesWork() }
        },
    )
}

/** Where "Show why" starts, and the engine's line it plays: what was missed, or how the move is punished. */
internal fun whyLine(move: ReviewedMove, state: ReviewState): Pair<Int, List<String>> {
    val before = state.evals[move.ply - 1]
    val after = state.evals[move.ply]
    val missed = when (MistakeCauses.of(move, before, after)?.cause) {
        MistakeCause.MISSED_MATE, MistakeCause.MISSED_CAPTURE -> true
        else -> move.quality == MoveQuality.MISS
    }
    val eval = if (missed) before else after
    val line = eval?.line?.ifEmpty { listOf(eval.bestMove) }.orEmpty().filter { it.isNotEmpty() }
    return (if (missed) move.ply - 1 else move.ply) to line
}

/** How a second try at a slip went. */
internal sealed interface RetryVerdict {
    data object Waiting : RetryVerdict
    data object Checking : RetryVerdict
    data class Yes(val best: Boolean) : RetryVerdict
    data class No(val same: Boolean) : RetryVerdict
}

/** The engine's first choice is right; any other move is judged as in a review, and must not be a slip. */
internal suspend fun judgeRetry(move: ReviewedMove, before: Position, uci: String, after: Position, beforeEval: PlyEval?, engine: EngineService?): RetryVerdict {
    if (uci == move.bestMove) return RetryVerdict.Yes(best = true)
    if (uci == move.uci) return RetryVerdict.No(same = true)
    if (engine == null || beforeEval == null) return RetryVerdict.No(same = false)
    val lines = engine.analyseWithin(after.toFen(), lines = 2, depth = GameAnalyzer.DEFAULT_DEPTH, movetimeMs = GameAnalyzer.DEFAULT_MOVETIME_MS)
    val eval = ExploreJudge.evalOf(after, lines) ?: return RetryVerdict.No(same = false)
    val judged = ExploreJudge.judge(before, uci, beforeEval, eval) ?: return RetryVerdict.No(same = false)
    return if (judged.move.quality.isError) RetryVerdict.No(same = false) else RetryVerdict.Yes(best = false)
}

private fun retryComment(move: ReviewedMove, verdict: RetryVerdict): Pair<String, String> = when (verdict) {
    RetryVerdict.Waiting -> "Find a better move" to "You played ${SpokenMove.inSentence(move.san)}. What would you play instead?"
    RetryVerdict.Checking -> "Checking your move" to "One moment."
    is RetryVerdict.Yes -> if (verdict.best) "That's the best move" to "It is the engine's first choice." else "That works" to "It keeps your chances, though it is not the engine's first choice."
    is RetryVerdict.No -> "Not this one" to if (verdict.same) "That is the move from the game. Try another." else "It gives something away too. Try another."
}

/** What the grades mean and what they leave out, in plain words. */
@Composable
private fun ColumnScope.HowGradesWork() {
    Text("How grades work", style = CtType.Headline)
    listOf(
        "Stockfish scores the position before and after each move, and the score is turned into winning chances. The grade says how much of those chances the move gave away.",
        "Best: up to 1 point in 100. Excellent: up to 2.5. Good: up to 5. Inaccuracy: up to 10. Mistake: up to 30. Blunder: more.",
        "Allowing a forced mate or losing a lot of material is graded worse, even in a game that is already decided.",
        "Miss: your opponent slipped and you let them off. Great: the only good move. Brilliant: a sacrifice that works.",
        "Grades shown while you play come from a shorter search, so the review can change them. Other apps draw the lines elsewhere, so their grades can differ too.",
        "There is no estimated rating for a game: one game says too little about how strong you are.",
    ).forEach { Text(it, style = CtType.BodySmall) }
}

/** The game ply to return to from a side line: the last main-line node before it in the notation. */
internal fun backToGamePly(mainIds: List<Int>, notationIds: List<Int?>, current: Int?): Int {
    val upTo = notationIds.indexOf(current).takeIf { it >= 0 } ?: return 0
    return notationIds.take(upTo + 1).filterNotNull().mapNotNull { id -> mainIds.indexOf(id).takeIf { it >= 0 } }.maxOrNull() ?: 0
}

/** The verdict and the explanation for a ply, both in the panel above the board. */
@Composable
private fun reviewComment(game: GameSummary, state: ReviewState, ply: Int?, move: ReviewedMove?, insight: MoveInsight?): Pair<String, String> = when {
    ply == null -> "A side line" to "Try any moves: the engine follows along. Go back to the game when you're done."
    ply == 0 -> "The starting position" to "Step forward to hear about each move."
    move == null -> "Not analysed yet" to "Run the analysis from the summary to see what each move was worth."
    else -> {
        val positionAfter = remember(game.id, ply) { GamePositions.after(game, ply) }
        val comment = ReviewCommentary.comment(move, state.evals[ply], positionAfter, game.openingName, before = state.evals[ply - 1], player = game.userColor, previous = remember(game.id, ply) { GamePositions.after(game, ply - 2) }, insight = insight)
        comment.headline to comment.detail
    }
}

/** Positions of a saved game, replayed when a comment needs one. */
internal object GamePositions {
    fun after(game: GameSummary, ply: Int): Position? =
        com.chesstutor.app.domain.account.GameReviewer.positions(game.startFen ?: Position.STARTING_FEN, game.moves).getOrNull(ply)
}

/** The game's moves in the shared strip, the current move held in the centre, each with its grade (D104). */
@Composable
internal fun MoveStrip(entries: List<com.chesstutor.app.board.MoveListEntry>, review: GameReview?, current: Int?, onSelect: (Int) -> Unit) {
    com.chesstutor.app.board.BoardMoveList(
        entries = entries,
        currentPly = current ?: 0,
        onSelect = onSelect,
        after = { ply, selected ->
            val quality = review?.move(ply)?.quality
            quality?.symbol?.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = CtType.Label.copy(color = if (selected) CtColors.OnGold else qualityTextOnPage(quality)))
            }
        },
    )
}

// ------------------------------------------------------------------ shared pieces

@Composable
private fun AnalysisStatus(state: ReviewState, review: GameReview?, actions: ReviewActions) {
    val job = state.job
    when {
        job?.error != null -> CtCard(modifier = Modifier.fillMaxWidth()) {
            Text(job.error, style = CtType.BodySmall)
            Spacer(Modifier.height(CtSpacing.sm))
            CtButton(text = "Try again", icon = Icons.Rounded.Refresh, onClick = actions.onAnalyse, modifier = Modifier.fillMaxWidth())
        }
        // The quick pass is done and the grades sharpen as each move is searched again (D86).
        job != null && job.deeper -> Column(verticalArrangement = Arrangement.spacedBy(CtSpacing.xs)) {
            Text("Checking each move more deeply", style = CtType.Caption)
            CtProgressBar(progress = job.progress)
        }
        // Running: no card, the graph filling in shows the progress (review of Phase 5).
        job != null -> Unit
        review == null || !review.complete -> CtCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CtMetalIcon(Icons.Rounded.Insights, size = 36.dp)
                Spacer(Modifier.width(CtSpacing.md))
                Column(Modifier.weight(1f)) {
                    Text(if (review?.moves.isNullOrEmpty()) "Analyse this game" else "Finish the analysis", style = CtType.TitleSmall)
                    Text("Stockfish checks every position and marks each move from best to blunder.", style = CtType.Caption)
                }
            }
            Spacer(Modifier.height(CtSpacing.sm))
            CtButton(text = "Analyse", icon = Icons.Rounded.Insights, onClick = actions.onAnalyse, modifier = Modifier.fillMaxWidth())
        }
        state.summary?.lite == true -> CtCard(modifier = Modifier.fillMaxWidth()) {
            CtBadge(text = "Checked by the Lite engine", icon = Icons.Rounded.Warning)
            Spacer(Modifier.height(CtSpacing.xs))
            Text("Stockfish was not running, so some verdicts may be wrong.", style = CtType.Caption)
            CtButton(text = "Analyse again", icon = Icons.Rounded.Refresh, style = CtButtonStyle.Secondary, onClick = actions.onAnalyseAgain, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** A move quality's round icon, in its colour (book, star, thumbs up, "?!", "?", "??"). */
@Composable
internal fun QualityIcon(quality: MoveQuality, size: Int = 24, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CtShapes.Pill)
            .background(qualityColor(quality))
            .semantics { contentDescription = quality.label },
        contentAlignment = Alignment.Center,
    ) {
        val tint = qualityTextColor(quality)
        val icon = qualityIcon(quality)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.6f).dp))
        } else {
            Text(quality.symbol, style = CtType.Label.copy(color = tint))
        }
    }
}

/** A grade's drawn icon, the same on the board, in lists and in the review; null for the symbol grades (!!, !, ?!, ?, ??). */
internal fun qualityIcon(quality: MoveQuality): ImageVector? = when (quality) {
    MoveQuality.BOOK -> Icons.AutoMirrored.Rounded.MenuBook
    MoveQuality.BEST -> Icons.Rounded.Star
    MoveQuality.EXCELLENT -> Icons.Rounded.ThumbUp
    MoveQuality.GOOD -> Icons.Rounded.Check
    MoveQuality.FORCED -> Icons.AutoMirrored.Rounded.ArrowForward
    MoveQuality.MISS -> Icons.Rounded.Close
    else -> null
}

/** The grade's badge on the square a move landed on: its colour with its icon or symbol. */
@Composable
@ReadOnlyComposable
internal fun qualityBadge(square: Square, quality: MoveQuality): SquareBadge = SquareBadge(
    square = square,
    color = qualityColor(quality).toArgb().toLong() and 0xFFFFFFFFL,
    text = quality.symbol,
    textColor = qualityTextColor(quality).toArgb().toLong() and 0xFFFFFFFFL,
    icon = qualityIcon(quality),
)

private fun MoveQuality.grade(): GradeColor = GradeColor.valueOf(name)

/** A grade's fill: badges, the board's last-move tint, the graph's dots. */
@Composable
@ReadOnlyComposable
internal fun qualityColor(quality: MoveQuality): Color = Color(quality.grade().fill(CtColors.IsDark))

/** The symbol or icon on a grade's fill. */
@Composable
@ReadOnlyComposable
internal fun qualityTextColor(quality: MoveQuality): Color = Color(quality.grade().ink(CtColors.IsDark))

/** A grade written on the page (counts, symbols in the move list), readable on every background. */
@Composable
@ReadOnlyComposable
internal fun qualityTextOnPage(quality: MoveQuality): Color = Color(quality.grade().text(CtColors.IsDark))

private fun percent(value: Double?): String = value?.let { "${Math.round(it)}%" } ?: "–"

internal fun accuracyText(accuracy: Double?): String =
    accuracy?.let { String.format(Locale.UK, "%.1f%%", it) } ?: "–"

@Composable
private fun KeyMoment(move: ReviewedMove, added: Boolean, onShow: () -> Unit, onPractise: () -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().ctPressable(onClickLabel = "Show this move", onClick = onShow).padding(vertical = CtSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QualityIcon(move.quality, size = 30)
            Spacer(Modifier.width(CtSpacing.md))
            Column(Modifier.weight(1f)) {
                Text("${move.numberLabel} ${move.san}", style = CtType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(move.bestSan?.let { "Best was $it" } ?: move.quality.label, style = CtType.Caption)
            }
            CtChip(
                text = if (added) "Added" else "Practise",
                selected = added,
                onClick = { if (!added) onPractise() },
            )
        }
    }
}

/** The coach bubble's height on the board page: enough for a headline, three lines and a chip. */
private const val PLAY_STEP_MS = 800L
/** Moves of the engine's line that "Show why" plays: enough for a fork to be taken. */
private const val WHY_PLIES = 4
/** How long a wrong try stays on the board. */
private const val RETRY_BACK_MS = 1_400L

/** "Show best" is offered on every move that was not the best one (book and good moves too). */
internal fun canShowBest(move: ReviewedMove): Boolean =
    !move.quality.isTop && move.bestMove.isNotEmpty() && move.bestMove != move.uci

/** Where Play stops: a capture, a check or mate, castling, or a move that cost something. */
internal fun isKeyMoment(san: String, quality: MoveQuality?): Boolean =
    'x' in san || '+' in san || '#' in san || san.startsWith("O-O") || quality?.isError == true
