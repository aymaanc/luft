package com.chesstutor.app.feature.puzzles

import androidx.compose.ui.graphics.Brush
import com.chesstutor.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import com.chesstutor.app.board.BoardScenes
import com.chesstutor.app.board.BoardPicture
import com.chesstutor.app.design.ctEnter
import com.chesstutor.app.design.CtTickMark
import com.chesstutor.app.design.CtPictureTile
import com.chesstutor.app.board.BoardTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chesstutor.app.design.CtColors
import com.chesstutor.app.design.CtEmptyState
import com.chesstutor.app.design.CtHeroCard
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtScreenTitle
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtType

/**
 * The Puzzles tab: your rating, Practise as the one big card, then the daily puzzle, the mistakes
 * from your games and the puzzle modes as tiles.
 */
@Composable
fun PuzzlesHomeScreen(
    state: PuzzlesHomeState,
    dueReviewCount: Int,
    onPractise: () -> Unit,
    onOpenModes: () -> Unit,
    onReviewMistakes: () -> Unit,
    modifier: Modifier = Modifier,
    onDailyPuzzle: () -> Unit = {},
    /** The board the pictures are drawn with. */
    boardTheme: BoardTheme = BoardTheme(),
) {
    CtScreenBackground(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = CtSpacing.xl)) {
            CtScreenTitle(title = "Puzzles") {
                Text("${state.stats.rating}", style = CtType.Headline, modifier = Modifier.semantics { contentDescription = "Puzzle rating ${state.stats.rating}" })
            }
            Column(
                modifier = Modifier.padding(horizontal = CtSpacing.gutter, vertical = CtSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(CtSpacing.md),
            ) {
                when {
                    state.loading -> Unit
                    !state.packAvailable -> CtEmptyState(
                        icon = Icons.Rounded.Extension,
                        title = "Puzzles are missing",
                        body = "This copy of the app was built without its puzzles.",
                    )
                    else -> {
                        CtHeroCard(
                            kicker = "Mixed puzzles",
                            title = "Practise",
                            detail = "At your level, around ${state.stats.rating}",
                            onClick = onPractise,
                            onClickLabel = "Practise mixed puzzles",
                        ) { BoardPicture(BoardScenes.OPENING, boardTheme) }
                        Row(Modifier.height(150.dp).ctEnter(1), horizontalArrangement = Arrangement.spacedBy(CtSpacing.md)) {
                            CtPictureTile(
                                title = "Daily puzzle",
                                subtitle = if (state.dailySolved) "Solved today" else "Waiting for you",
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = onDailyPuzzle,
                                onClickLabel = "Open the daily puzzle",
                                trailing = if (state.dailySolved) { { CtTickMark() } } else null,
                            ) { BoardPicture(state.daily?.fen, boardTheme, whiteAtBottom = state.daily?.whiteAtBottom ?: true) }
                            CtPictureTile(
                                title = "Mistakes to fix",
                                subtitle = if (dueReviewCount > 0) "$dueReviewCount due today" else "From your games",
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onClick = onReviewMistakes,
                                onClickLabel = "Review the mistakes from your games",
                            ) { BoardPicture(BoardScenes.ATTACK, boardTheme) }
                        }
                        CtPictureTile(
                            title = "Puzzle modes",
                            subtitle = "Rush, themes, your own runs",
                            modifier = Modifier.fillMaxWidth().height(120.dp).ctEnter(2),
                            onClick = onOpenModes,
                            onClickLabel = "Open the puzzle modes",
                        ) { ModesPicture() }
                    }
                }
            }
        }
    }
}

/** Puzzle modes' tile picture: the rush bolt and the survival heart in metal over a warm glow. */
@Composable
private fun ModesPicture() {
    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(CtColors.Accent.copy(alpha = 0.35f), CtColors.Surface))),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(CtSpacing.md), modifier = Modifier.padding(bottom = CtSpacing.lg)) {
            Image(painterResource(R.drawable.icon_bolt), contentDescription = null, modifier = Modifier.size(56.dp))
            Image(painterResource(R.drawable.icon_favorite), contentDescription = null, modifier = Modifier.size(48.dp))
            Image(painterResource(R.drawable.icon_tune), contentDescription = null, modifier = Modifier.size(48.dp))
        }
    }
}
