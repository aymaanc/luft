package com.chesstutor.app.feature.puzzles

import androidx.compose.material.icons.rounded.CheckCircle
import com.chesstutor.app.feature.play.rememberTalk
import com.chesstutor.app.feature.play.TalkLine
import com.chesstutor.app.feature.play.Talk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import com.chesstutor.app.board.moveListOf
import com.chesstutor.app.board.BoardMoveList
import com.chesstutor.app.board.LookBackBoard
import com.chesstutor.app.board.rememberLookBack
import com.chesstutor.app.design.CtControl
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chesstutor.app.board.BoardFeedback
import com.chesstutor.app.board.BoardHost
import com.chesstutor.app.board.MarkKind
import com.chesstutor.app.board.SquareRing
import com.chesstutor.app.board.formatClock
import com.chesstutor.app.board.whiteAtBottom
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.design.CtBoardScreen
import com.chesstutor.app.design.CtButton
import com.chesstutor.app.design.CtButtonStyle
import com.chesstutor.app.design.CtCard
import com.chesstutor.app.design.CtStatTile
import com.chesstutor.app.design.CtColors
import com.chesstutor.app.design.CtEmptyState
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtShapes
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtTopBar
import com.chesstutor.app.design.CtType
import com.chesstutor.app.design.ctPressable
import com.chesstutor.app.domain.puzzle.PuzzleMode

/**
 * The puzzle player (plan section 6.3.3, Phase 7D, canvas `Puzzle.dc.html`). While a puzzle is
 * on, it is a board screen: who is to move (or "Solved") in the fixed row above the board, the
 * coach below it, Hint and Solution, then Analyse and Next puzzle, at the bottom. A run's
 * result and "no puzzles here" are ordinary pages.
 */
@Composable
fun PuzzlePlayerScreen(
    player: PuzzlePlayer?,
    settings: AppSettings,
    onFeedback: (BoardFeedback) -> Unit,
    /** Opens analysis on [fen] with [line] (the solution) as the main line. */
    onAnalyse: (fen: String, line: List<String>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // System back leaves the run the same way as the back button (and stops its clock).
    BackHandler(onBack = onBack)
    if (player == null) {
        CtScreenBackground(modifier) { CtTopBar(title = "Puzzles", onBack = onBack) }
        return
    }
    val state by player.state.collectAsState()
    when (state.phase) {
        PlayerPhase.UNAVAILABLE, PlayerPhase.FINISHED -> CtScreenBackground(modifier) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                CtTopBar(title = state.title, onBack = onBack)
                Column(
                    modifier = Modifier.padding(horizontal = CtSpacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(CtSpacing.sm),
                ) {
                    if (state.phase == PlayerPhase.UNAVAILABLE) {
                        CtEmptyState(
                            icon = Icons.Rounded.Extension,
                            title = "No puzzles here",
                            body = "There are no puzzles for this choice. Try another mode.",
                        )
                    } else {
                        RunResult(state, onBack)
                    }
                    Spacer(Modifier.height(CtSpacing.lg))
                }
            }
        }
        else -> Playing(player, state, settings, onFeedback, onAnalyse, onBack, modifier)
    }
}

@Composable
private fun Playing(
    player: PuzzlePlayer,
    state: PuzzlePlayerState,
    settings: AppSettings,
    onFeedback: (BoardFeedback) -> Unit,
    onAnalyse: (String, List<String>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    val board = state.board ?: return
    val after = state.phase == PlayerPhase.SOLVED || state.phase == PlayerPhase.REVEALED
    val side = if (state.solverColor == PieceColor.WHITE) "White" else "Black"
    // Who moves and what to find, in one line above the board.
    val coachText = when (state.phase) {
        PlayerPhase.SOLVED -> if (state.solvedWithAlternative) "Solved: a great alternative! That move wins too." else "Correct! Well found."
        PlayerPhase.REVEALED -> if (state.showingLine) "Here is the solution." else "Not this time. Have a look at the solution."
        PlayerPhase.SETUP -> "Watch your opponent's move…"
        else -> "$side to move. ${state.prompt}"
    }
    val shown by board.state.collectAsState()
    val look = rememberLookBack(shown, key = board)
    val talk = rememberTalk(listOf(TalkLine("${state.phase}:$coachText".hashCode(), coachText)), key = board)
    CtBoardScreen(
        title = state.title,
        onBack = onBack,
        modifier = modifier,
        actions = {
            ReportMenu(
                enabled = after && !state.reported,
                reported = state.reported,
                onAnalyse = if (after) ({ onAnalyse(board.solvingFen, board.puzzle.moves.drop(1)) }) else null,
                onReport = { player.reportAnotherMove(note = "Reported from the puzzle player") },
            )
        },
        zone = {
            if (after) AfterPuzzle(player, state)
            Talk(lines = talk)
        },
        under = {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                RunProgress(state)
                BoardMoveList(
                    entries = remember(board, shown.version) { moveListOf(shown.start, shown.moves) },
                    currentPly = look.ply,
                    onSelect = look::show,
                )
            }
        },
        board = {
            val towardSolver = whiteAtBottom(settings.boardOrientation, state.solverColor)
            // A tap on a past position comes back to the puzzle, as does its latest move in the strip.
            LookBackBoard(look, settings.boardTheme, towardSolver, settings.showCoordinates, backLabel = "Back to the puzzle") {
                BoardHost(
                    session = board,
                    theme = settings.boardTheme,
                    whiteAtBottom = towardSolver,
                    showCoordinates = settings.showCoordinates,
                    showLegalDots = settings.showLegalDots,
                    autoQueen = settings.autoQueen,
                    arrows = listOfNotNull(state.hintArrow),
                    rings = listOfNotNull(
                        state.hintSquare?.let { SquareRing(it, MarkKind.HINT) },
                        state.mistakeSquare?.let { SquareRing(it, MarkKind.MISTAKE) },
                    ),
                    onFeedback = onFeedback,
                    soundsOtherMoves = true,
                )
            }
        },
        controls = {
            // Back and Next only look: Next wakes up once you have gone back, and nothing is undone.
            if (after) {
                // Plain step arrows, as on every board (D95).
                PlainStep(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back one move", look.canGoBack, look::back)
                PlainStep(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next move", look.shownPly != null, look::forward)
                CtButton(
                    text = if (state.isLastOfRun) "See your result" else "Next puzzle",
                    onClick = player::next,
                    modifier = Modifier.weight(1f),
                )
            } else {
                val solving = state.phase == PlayerPhase.SOLVING
                CtControl(Icons.Rounded.Lightbulb, "Hint", enabled = solving && look.shownPly == null, onClick = player::hint)
                CtControl(Icons.Rounded.Visibility, "Solution", enabled = solving && look.shownPly == null, onClick = player::reveal)
                CtControl(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", enabled = look.canGoBack, description = "Back one move", onClick = look::back)
                CtControl(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next", enabled = look.shownPly != null, description = "Next move", onClick = look::forward)
            }
        },
    )
}

/**
 * Under the board (D95): a dot per puzzle of the run (green solved cleanly, accent solved with
 * help, red missed, the current one dark), then strikes in Survival and the clock only when the
 * run is timed. Nothing for a single puzzle without a clock.
 */
@Composable
private fun RunProgress(state: PuzzlePlayerState) {
    val planned = state.plannedCount
    val remaining = state.remainingMs
    if (state.mode == PuzzleMode.PRACTISE) return PractiseProgress(state)
    if (planned == null && remaining == null && state.maxStrikes == null) return
    val solved = state.results.count { it.solved }
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f))
        if (planned != null) {
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Puzzle ${state.index + 1} of $planned, $solved solved" },
                horizontalArrangement = Arrangement.spacedBy(if (planned > 12) 4.dp else 8.dp),
            ) {
                repeat(planned) { i ->
                    val mark = state.results.getOrNull(i)
                    val color = when {
                        mark == null && i == state.index -> CtColors.Text
                        mark == null -> CtColors.Track
                        mark.clean -> CtColors.Success
                        mark.solved -> CtColors.Accent
                        else -> CtColors.Error
                    }
                    Box(Modifier.size(if (planned > 12) 6.dp else 10.dp).clip(CtShapes.Pill).background(color))
                }
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(CtSpacing.md, Alignment.End)) {
            state.maxStrikes?.let { max -> Text("Strikes ${state.strikes}/$max", style = CtType.Label.copy(color = CtColors.Error)) }
            // A countdown shows tenths when time is short.
            remaining?.let { Text(formatClock(it), style = CtType.Label.copy(color = CtColors.Text)) }
        }
    }
}

/** Practise has no end to count towards: how many you solved, and your rating as it moves. */
@Composable
private fun PractiseProgress(state: PuzzlePlayerState) {
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${state.results.count { it.solved }} of ${state.results.size} solved", style = CtType.Label.copy(color = CtColors.Text2), modifier = Modifier.weight(1f))
        state.rating?.let { rating ->
            val delta = state.runRatingDelta
            Text("Rating $rating, ${if (delta >= 0) "+$delta" else "$delta"}", style = CtType.Label.copy(color = CtColors.Text))
        }
    }
}

@Composable
private fun PlainStep(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(CtSpacing.touchTarget).clip(CtShapes.Pill).ctPressable(enabled = enabled, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) CtColors.Text else CtColors.Text2.copy(alpha = 0.4f))
    }
}

/** Analyse, once the puzzle is over, and "Another move works here", kept in the top bar's menu. */
@Composable
private fun ReportMenu(enabled: Boolean, reported: Boolean, onAnalyse: (() -> Unit)?, onReport: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(CtSpacing.touchTarget)
                .clip(CtShapes.Pill)
                .ctPressable(onClickLabel = "More options") { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = CtColors.Text2)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = CtColors.Raised) {
            if (onAnalyse != null) {
                DropdownMenuItem(
                    text = { Text("Analyse", style = CtType.Body.copy(color = CtColors.Text)) },
                    onClick = {
                        open = false
                        onAnalyse()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(if (reported) "Reported, thank you" else "Another move works here", style = CtType.Body.copy(color = CtColors.Text)) },
                enabled = enabled,
                onClick = {
                    open = false
                    onReport()
                },
            )
        }
    }
}

/** After a puzzle: the main line when you found another way, and thanks for a report. What you earned waits for the run's end. */
@Composable
private fun AfterPuzzle(player: PuzzlePlayer, state: PuzzlePlayerState) {
    if (state.fromOwnGame) Text("This position came from one of your own games.", style = CtType.Caption)
    if (state.solvedWithAlternative) {
        CtButton(
            text = "See the main line",
            icon = Icons.Rounded.Visibility,
            style = CtButtonStyle.Ghost,
            enabled = !state.showingLine,
            onClick = player::showMainLine,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (state.reported) {
        Text("Thanks! Saved on your phone to improve the puzzles.", style = CtType.Caption)
    }
}

@Composable
private fun RunResult(state: PuzzlePlayerState, onBack: () -> Unit) {
    CtCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CtSpacing.md)) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = CtColors.Accent, modifier = Modifier.size(40.dp))
            Column {
                Text("Run complete", style = CtType.Headline)
                val solved = state.results.count { it.solved }
                Text("You solved $solved of ${state.results.size}.", style = CtType.Body.copy(color = CtColors.Text))
            }
        }
    }
    state.rating?.let { rating ->
        val delta = state.runRatingDelta
        CtStatTile(
            value = "$rating",
            label = "Rating, " + if (delta >= 0) "+$delta" else "$delta",
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            accent = CtColors.Accent,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    CtButton(text = "Back to puzzles", style = CtButtonStyle.Ghost, onClick = onBack, modifier = Modifier.fillMaxWidth())
}

/** Time taken on a puzzle: "0:07", "1:23". */
internal fun formatElapsed(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
