package com.chesstutor.app.feature.play

import com.chesstutor.app.domain.account.MoveComment
import com.chesstutor.app.design.CtTextPanel
import androidx.compose.foundation.layout.ColumnScope
import com.chesstutor.app.design.CtBoardScreenSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import com.chesstutor.app.feature.home.openingSummary
import com.chesstutor.app.feature.home.OpeningSelection
import com.chesstutor.app.feature.home.OpeningPickerScreen
import com.chesstutor.app.feature.account.qualityBadge
import com.chesstutor.app.domain.opening.OpeningTree
import com.chesstutor.app.domain.opening.GuideStep
import com.chesstutor.app.design.CtToggleRow
import com.chesstutor.app.design.CtListRow
import com.chesstutor.app.design.CtChip
import com.chesstutor.app.core.Move
import com.chesstutor.app.board.SquareBadge
import com.chesstutor.app.board.MarkKind
import com.chesstutor.app.board.BoardSessionState
import com.chesstutor.app.board.BoardArrow
import androidx.compose.runtime.ReadOnlyComposable
import androidx.activity.compose.BackHandler
import com.chesstutor.app.domain.bot.BotProfile
import androidx.compose.runtime.getValue
import com.chesstutor.app.design.CtDialogBand
import com.chesstutor.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Image
import android.content.Intent
import android.content.Context
import androidx.compose.runtime.setValue
import com.chesstutor.app.design.CtControl
import com.chesstutor.app.board.LookBackBoard
import com.chesstutor.app.board.rememberLookBack
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chesstutor.app.board.BoardEvalBar
import com.chesstutor.app.board.BoardFeedback
import com.chesstutor.app.board.BoardHost
import com.chesstutor.app.board.BoardWithEvalBar
import com.chesstutor.app.board.CapturedPieces
import com.chesstutor.app.board.MaterialBalance
import com.chesstutor.app.board.moveListOf
import com.chesstutor.app.board.whiteAtBottom
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.design.CtBoardScreen
import com.chesstutor.app.design.CtButton
import com.chesstutor.app.design.CtButtonStyle
import com.chesstutor.app.design.CtColors
import com.chesstutor.app.design.CtConfirmDialog
import com.chesstutor.app.design.CtIconButton
import com.chesstutor.app.design.CtDialog
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtType
import com.chesstutor.app.domain.opening.BattleMode
import com.chesstutor.app.feature.home.BotAvatar
import com.chesstutor.app.feature.home.battleCoachLine

/**
 * A game against a bot (plan 6.1, Phase 7D, canvas `Play.dc.html`), built on the board screen
 * layout so the board never moves (D39): the opening and the bot above the board, the clocks
 * and the moves below it, and Options, Resign, Hint and Undo at the bottom. The result opens in a centred card.
 */
@Composable
fun PlayScreen(
    game: BotGame,
    settings: AppSettings,
    onFeedback: (BoardFeedback) -> Unit,
    onRematch: () -> Unit,
    onAnalyse: (startFen: String, moves: List<String>, ply: Int) -> Unit,
    onBack: () -> Unit,
    /** Opens the saved game's Stockfish review (Account). */
    onReview: (gameId: String) -> Unit = {},
    onLiveGrades: (Boolean) -> Unit = {},
    onLiveReasons: (Boolean) -> Unit = {},
    onBlunderGuard: (Boolean) -> Unit = {},
    /** Quick match's level for the next game, for the result card; null for any other opponent. */
    nextLevel: Int? = null,
    /** The overlay switched on or off, and its chosen openings (none means any). */
    onOpeningGuide: (on: Boolean, openings: Set<String>) -> Unit = { _, _ -> },
    /** The opening database for the overlay's picker; null until it is read. */
    openingTree: OpeningTree? = null,
    onLoadOpenings: () -> Unit = {},
) {
    val state by game.state.collectAsState()
    val board by game.session.state.collectAsState()
    val tick by game.clockTicks.collectAsState()
    val setup = game.setup
    val bot = setup.bot
    val watch = setup.watch
    var flipped by rememberSaveable(game) { mutableStateOf(false) }
    val whiteBottom = whiteAtBottom(settings.boardOrientation, setup.playerColor) != flipped
    val drill = game.battle?.mode == BattleMode.DRILL
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    var pickingOpening by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(game, settings.liveGrades, settings.liveReasons) { game.setLiveGrades(settings.liveGrades, settings.liveReasons) }
    LaunchedEffect(game, settings.confirmMoves, settings.blunderGuard) { game.setMoveChecks(settings.confirmMoves, settings.blunderGuard) }
    val guideOpenings = settings.guideOpenings.takeIf { settings.openingGuide }
    LaunchedEffect(game, guideOpenings) { game.setOpeningGuide(guideOpenings) }

    // Each sound plays once, even when the screen recomposes.
    var lastSound by remember(game) { mutableIntStateOf(state.sound?.id ?: 0) }
    LaunchedEffect(state.sound?.id) {
        val event = state.sound ?: return@LaunchedEffect
        if (event.id != lastSound) {
            lastSound = event.id
            onFeedback(event.feedback)
        }
    }

    val (whiteLeft, blackLeft) = remember(tick, state.whiteMs, state.blackMs, state.phase) { game.liveClocks }
    // A held move is on the board but not played, so it is still the player's turn.
    val toMove = if (state.pending != null) setup.playerColor else board.position.sideToMove
    // Captured pieces and the material lead, worked out from the board (chess.com style).
    val material = remember(board.version) { MaterialBalance.of(board.start, board.position) }
    val pieceSet = settings.boardTheme.pieceSet
    @Composable
    fun takenBy(color: PieceColor) = CapturedPieces(material.takenBy(color), color.opposite(), material.leadOf(color), pieceSet)
    val clocks: @Composable (Boolean) -> Unit = { live ->
        ClockRow(
            whiteMs = whiteLeft,
            blackMs = blackLeft,
            running = toMove.takeIf { live && whiteLeft != null },
            whiteTook = { takenBy(PieceColor.WHITE) },
            blackTook = { takenBy(PieceColor.BLACK) },
        )
    }
    // In an opening battle, one line says how the opening is going.
    val talk = rememberTalk(
        listOfNotNull(state.battleTitle?.let { battle -> battleCoachLine(battle, state.opening, state.inBook, state.drillMessage).let { TalkLine(it.hashCode(), it) } }),
        key = game,
    )

    val over = state.phase == GamePhase.OVER || state.phase == GamePhase.DRILL_DONE
    // The result opens by itself when the game ends; closing it shows the final position.
    var resultClosed by rememberSaveable(game) { mutableStateOf(false) }
    if (!over && resultClosed) resultClosed = false
    var confirmResign by rememberSaveable { mutableStateOf(false) }
    val look = rememberLookBack(board, key = game)
    val explore = { onAnalyse(setup.startFen, board.moves.map { it.uci }, look.ply) }

    val title = when {
        watch != null -> "Bot vs bot"
        state.battleTitle != null -> "Opening battle"
        else -> "vs ${bot.name} · ${bot.rating}"
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    // A five-inch screen has room for one row under the board: the moves keep it, and the clocks and captures go up to the bot.
    val short = CtBoardScreenSpec.underHeight(maxWidth, maxHeight) < CLOCKS_AND_MOVES
    // The explanation needs the room more than the opening's name and the bot, whose name is in the title.
    val crowded = state.reasons != null && CtBoardScreenSpec.zoneHeight(maxHeight, CtBoardScreenSpec.boardSize(maxWidth, maxHeight)) < ROOM_FOR_ALL
    CtBoardScreen(
        title = title,
        onBack = onBack,
        zone = {
            // The opening, one quiet line at the top: whether you are still in book.
            if (state.awaitsAnswer) HeldMoveLine(state)
            else if (state.guide != null) GuideLine(state, brief = short && whiteLeft != null, onFollow = { onOpeningGuide(true, it) }) else openingLine(state)?.takeUnless { crowded }?.let { Text(it, style = CtType.Caption.copy(color = CtColors.Text2), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val choosing = !state.awaitsAnswer && (state.guide as? GuideStep.Left)?.bookGoesOn == true
            if (state.battleTitle != null) {
                Talk(lines = talk)
            } else if (((short && choosing) || crowded) && (whiteLeft == null || !short) && watch == null) {
                // The openings to follow, or the explanation, take the bot's place; its name is in the title. Running clocks always stay.
            } else {
                val live = state.phase == GamePhase.PLAYER_TURN || state.phase == GamePhase.BOT_TURN
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CtSpacing.md)) {
                    if (!crowded || watch != null) BotStrip(bot, thinking = live && !state.paused && toMove == state.botColor, modifier = Modifier.weight(1f))
                    watch?.let { other -> BotStrip(other, thinking = live && !state.paused && toMove == setup.playerColor, modifier = Modifier.weight(1f)) }
                    if (short && watch == null) Box(Modifier.weight(1.4f).align(Alignment.CenterVertically)) { clocks(live) }
                }
            }
            // A move being asked about, or an opening to choose, comes first where there is little room.
            state.reasons?.takeUnless { crowded && (state.awaitsAnswer || choosing) }?.let { LiveReasons(it, look.ply, both = look.shownPly == null && watch == null && toMove == setup.playerColor) }
        },
        under = {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                val live = state.phase == GamePhase.PLAYER_TURN || state.phase == GamePhase.BOT_TURN
                if (!short) clocks(live)
                MoveStrip(
                    entries = remember(board.version) { moveListOf(board.start, board.moves) },
                    currentPly = look.ply,
                    onSelect = look::show,
                    onBack = look::back,
                    onForward = look::forward,
                    canGoBack = look.canGoBack,
                    canGoForward = look.ply < look.latestPly,
                    grades = state.grades,
                )
            }
        },
        board = {
            BoardWithEvalBar(
                evalBar = if (setup.rules.evalBar) { modifier ->
                    BoardEvalBar(centipawns = state.evalCp, mateIn = state.evalMate, whiteAtBottom = whiteBottom, modifier = modifier)
                } else null,
            ) { modifier ->
                // A tap on a past position comes back to the game, as does its latest move in the strip.
                LookBackBoard(look, settings.boardTheme, whiteBottom, settings.showCoordinates, backLabel = "Back to the game", modifier = modifier) {
                    BoardHost(
                        session = game.session,
                        theme = settings.boardTheme,
                        modifier = modifier,
                        whiteAtBottom = whiteBottom,
                        showCoordinates = settings.showCoordinates,
                        showLegalDots = settings.showLegalDots,
                        autoQueen = settings.autoQueen,
                        arrows = listOfNotNull(state.hint ?: guideArrow(state)),
                        badges = liveBadges(state, board),
                        onFeedback = onFeedback,
                        // Queue a move while the bot thinks (D93).
                        premoveColor = setup.playerColor.takeIf { watch == null && !over && state.pending == null && !settings.confirmMoves },
                    )
                }
            }
        },
        controls = {
            val options = { optionsOpen = true }
            when {
                over -> {
                    // Rematch and review live in the result card; this brings it back.
                    CtIconButton(icon = Icons.Rounded.Menu, contentDescription = "Options", onClick = options)
                    CtButton(text = "See the result", onClick = { resultClosed = false }, modifier = Modifier.weight(1f))
                }
                state.awaitsAnswer -> {
                    CtButton(text = "Put it back", style = CtButtonStyle.Secondary, onClick = game::withdrawMove, modifier = Modifier.weight(1f))
                    CtButton(text = "Play it", onClick = game::confirmMove, modifier = Modifier.weight(1f))
                }
                watch != null -> {
                    CtControl(Icons.Rounded.Menu, "Options", onClick = options)
                    CtControl(if (state.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (state.paused) "Resume" else "Pause", onClick = game::togglePause)
                    CtControl(Icons.Rounded.Stop, "Stop", onClick = onBack)
                }
                else -> {
                    CtControl(Icons.Rounded.Menu, "Options", onClick = options)
                    CtControl(
                        icon = Icons.Rounded.Flag,
                        label = if (drill) "Stop" else "Resign",
                        enabled = state.phase != GamePhase.STARTING,
                        onClick = { if (drill) onBack() else confirmResign = true },
                    )
                    if (setup.rules.hints) CtControl(Icons.Rounded.Lightbulb, "Hint", enabled = state.phase == GamePhase.PLAYER_TURN, onClick = game::hint)
                    if (setup.rules.takebacks) CtControl(Icons.AutoMirrored.Rounded.Undo, "Undo", enabled = state.canTakeBack, onClick = game::takeBack)
                }
            }
        },
        overlay = {
            CtDialog(visible = optionsOpen, onDismiss = { optionsOpen = false }) {
                GameOptions(
                    onFlip = {
                        flipped = !flipped
                        optionsOpen = false
                    },
                    onExplore = {
                        optionsOpen = false
                        explore()
                    },
                    onShare = if (over) { { game.pgn()?.let { sharePgn(context, it) } } } else null,
                    switches = {
                        if (!drill) CtToggleRow(title = "Grade moves as you play", checked = settings.liveGrades, onCheckedChange = onLiveGrades)
                        if (!drill) CtToggleRow(title = "Explain moves as you play", checked = settings.liveReasons, onCheckedChange = onLiveReasons)
                        if (!drill && watch == null) CtToggleRow(title = "Warn before a blunder", checked = settings.blunderGuard, onCheckedChange = onBlunderGuard)
                        if (game.canGuide && !over) {
                            CtToggleRow(title = "Show opening moves", checked = settings.openingGuide, onCheckedChange = { onOpeningGuide(it, settings.guideOpenings) })
                            if (settings.openingGuide) {
                                CtListRow(
                                    title = "Opening to follow",
                                    subtitle = if (settings.guideOpenings.isEmpty()) "Any opening" else openingSummary(settings.guideOpenings),
                                    icon = null,
                                    onClick = {
                                        optionsOpen = false
                                        onLoadOpenings()
                                        pickingOpening = true
                                    },
                                )
                            }
                        }
                    },
                )
            }
            CtDialog(
                visible = over && !resultClosed,
                onDismiss = { resultClosed = true },
                header = { ResultBand(state) },
            ) {
                if (state.phase == GamePhase.DRILL_DONE) {
                    DrillResult(state, onDrillAgain = onRematch, onExplore = explore, onBack = onBack)
                } else {
                    GameResult(
                        state = state,
                        onRematch = onRematch,
                        onExplore = explore,
                        onReview = state.savedGameId?.let { id -> { onReview(id) } },
                        nextLevel = nextLevel.takeIf { state.saved },
                        onBack = onBack,
                    )
                }
            }
        },
    )
    }
    if (pickingOpening) {
        BackHandler { pickingOpening = false }
        OpeningPickerScreen(
            tree = openingTree,
            onPick = {},
            onBack = { pickingOpening = false },
            title = "Openings to follow",
            selection = OpeningSelection(settings.guideOpenings, onChange = { onOpeningGuide(true, it) }),
        )
    }
    if (confirmResign) {
        CtConfirmDialog(
            title = "Resign this game?",
            text = "${bot.name} wins, and the game is saved for review.",
            confirmLabel = "Resign",
            onConfirm = {
                confirmResign = false
                game.resign()
            },
            onDismiss = { confirmResign = false },
        )
    }
}

/** The height of the clocks and the move list, one above the other. */
private val CLOCKS_AND_MOVES = 84.dp

/** Above the board, room for the opening, the bot and a few lines of explanation. */
private val ROOM_FOR_ALL = 240.dp

/** The opening overlay's arrow: the next move, on the player's turn only. */
private fun guideArrow(state: BotGameState): BoardArrow? {
    val next = state.guide as? GuideStep.Next ?: return null
    if (state.phase != GamePhase.PLAYER_TURN) return null
    val move = runCatching { Move.fromUci(next.uci) }.getOrNull() ?: return null
    return BoardArrow(move.from, move.to, MarkKind.ALTERNATIVE)
}

/** Live icons on the last two moves, so the player's own stays up while the bot answers and after. */
@Composable
@ReadOnlyComposable
private fun liveBadges(state: BotGameState, board: BoardSessionState): List<SquareBadge> {
    val ply = board.moves.size
    return listOf(ply - 1, ply).mapNotNull { p ->
        val quality = state.grades[p] ?: return@mapNotNull null
        val square = board.moves.getOrNull(p - 1)?.to ?: return@mapNotNull null
        // Captured on its square: the newer move's grade takes the place.
        if (p < ply && board.moves.last().to == square) null else qualityBadge(square, quality)
    }
}

/**
 * The move at [ply] in words. On the player's turn it is [both] last moves, the player's own first:
 * the bot answers at once, and its move must not push the word on the player's away.
 */
@Composable
private fun ColumnScope.LiveReasons(reasons: Map<Int, MoveComment>, ply: Int, both: Boolean) {
    val shown = (if (both) listOf(ply - 1, ply) else listOf(ply)).mapNotNull { reasons[it] }
    CtTextPanel(about = ply) {
        if (shown.isEmpty()) Text(if (ply == 0) "Each move is explained here." else "Looking at the move\u2026", style = CtType.Chat)
        shown.forEach {
            Column(verticalArrangement = Arrangement.spacedBy(CtSpacing.xxs)) {
                Text(it.headline, style = CtType.TitleSmall)
                Text(it.detail, style = CtType.Chat)
            }
        }
    }
}

/** What a held move waits for. It does not say why a move is bad or what is better: finding that is the point. */
@Composable
private fun HeldMoveLine(state: BotGameState) {
    Text(
        if (state.pending == MoveCheck.BLUNDER) "Looks like a blunder. Sure?" else "Play this move?",
        style = CtType.TitleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    )
}

/** The opening overlay's line above the board: still on the opening, or who left it and what else to follow. */
@Composable
private fun GuideLine(state: BotGameState, brief: Boolean, onFollow: (Set<String>) -> Unit) {
    val step = state.guide ?: return
    val text = when (step) {
        is GuideStep.Next -> state.opening ?: "Follow the arrow"
        GuideStep.Finished -> "End of the opening. From here you're on your own."
        GuideStep.OutOfBook -> "No more book moves from here."
        is GuideStep.Left -> if (step.by == state.setup.playerColor) "You left the opening." else "${state.setup.bot.name} left the opening."
    }
    val choice = step is GuideStep.Left && step.bookGoesOn
    // With clocks on a short screen there is no room for both, and the buttons say enough.
    if (!brief || !choice) Text(text, style = CtType.Caption.copy(color = CtColors.Text2), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (step is GuideStep.Left && step.bookGoesOn) {
        Row(horizontalArrangement = Arrangement.spacedBy(CtSpacing.sm)) {
            step.related?.let { name -> CtChip(text = "Follow ${name.substringBefore(':').removeSuffix(" Defense")}", modifier = Modifier.weight(1f, fill = false), onClick = { onFollow(setOf(name)) }) }
            CtChip(text = "Any opening", onClick = { onFollow(emptySet()) })
        }
    }
}

/** Who you are playing: the bot's face, its name, and its rating or "Thinking…". */
@Composable
private fun BotStrip(bot: BotProfile, thinking: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CtSpacing.md),
    ) {
        BotAvatar(bot.face, bot.rating, size = 48.dp)
        Column {
            Text(bot.name, style = CtType.TitleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (thinking) "Thinking…" else "${bot.rating}", style = CtType.Caption, maxLines = 1)
        }
    }
}

@Composable
private fun DrillResult(state: BotGameState, onDrillAgain: () -> Unit, onExplore: () -> Unit, onBack: () -> Unit) {
    val clean = state.drillMistakes == 0
    Column(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CtSpacing.xs),
    ) {
        Text(if (clean) "Perfect drill!" else "Drill complete", style = CtType.Headline)
        Text(state.drillMessage.orEmpty(), style = CtType.Body)
    }
    CtButton(text = "Drill again", icon = Icons.Rounded.Refresh, onClick = onDrillAgain, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CtButton(text = "Explore", icon = Icons.Rounded.Search, style = CtButtonStyle.Secondary, onClick = onExplore, modifier = Modifier.weight(1f))
        CtButton(text = "Done", style = CtButtonStyle.Secondary, onClick = onBack, modifier = Modifier.weight(1f))
    }
}

private fun openingLine(state: BotGameState): String? {
    val name = state.opening ?: return if (state.inBook) null else "Out of the opening book"
    return if (state.inBook) "$name, in book" else "$name, out of book"
}

/** The game's result (canvas `Play.dc.html` game-over card): who won, then what next. */
@Composable
private fun GameResult(
    state: BotGameState,
    onRematch: () -> Unit,
    onExplore: () -> Unit,
    onBack: () -> Unit,
    /** Null until the game is saved (and for watched games, which are not saved). */
    onReview: (() -> Unit)? = null,
    nextLevel: Int? = null,
) {
    val result = state.result ?: return
    val bot = state.setup.bot
    val watch = state.setup.watch
    val title = when {
        result.winner == null -> "Draw"
        watch != null -> "${if (result.winner == state.botColor) bot.name else watch.name} won"
        state.playerWon -> "You won!"
        else -> "${bot.name} won"
    }
    Column(
        modifier = Modifier.fillMaxWidth().semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = "$title ${result.end.label}"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CtSpacing.xs),
    ) {
        Text(title, style = CtType.Headline)
        Text(result.end.label.replaceFirstChar { it.uppercase() }, style = CtType.Body)
        if (nextLevel != null) Text(if (nextLevel == bot.rating) "Your next rival stays at $nextLevel" else "Your next rival is rated $nextLevel", style = CtType.Caption)
    }
    if (onReview != null) {
        CtButton(text = "Review this game", icon = Icons.Rounded.Insights, onClick = onReview, modifier = Modifier.fillMaxWidth())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CtButton(
            text = if (nextLevel != null) "Next game" else "Rematch",
            style = if (onReview != null) CtButtonStyle.Secondary else CtButtonStyle.Primary,
            onClick = onRematch,
            modifier = Modifier.weight(1f),
        )
        CtButton(text = "Other bots", style = CtButtonStyle.Secondary, onClick = onBack, modifier = Modifier.weight(1f))
    }
    // "Explore" opens the analysis board; "Review this game" the Stockfish review.
    CtButton(text = "Explore the position", icon = Icons.Rounded.Search, style = CtButtonStyle.Ghost, onClick = onExplore, modifier = Modifier.fillMaxWidth())
}

/** Hands the game's PGN to Android's share sheet (another app, a file, a message). */
private fun sharePgn(context: Context, pgn: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pgn)
    runCatching { context.startActivity(Intent.createChooser(send, "Share the game").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** The lit top of the result card (D92): the winner's crown, the toppled king, or a half for a draw. */
@Composable
private fun ResultBand(state: BotGameState) {
    val result = state.result
    CtDialogBand {
        when {
            result == null -> Unit
            result.winner == null -> Text("½", style = CtType.Display.copy(color = CtColors.Text))
            else -> {
                val crown = state.playerWon || (state.setup.watch != null && result.winner == state.botColor)
                Image(
                    painterResource(if (crown) R.drawable.ic_result_win else R.drawable.ic_result_loss),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                )
            }
        }
    }
}
