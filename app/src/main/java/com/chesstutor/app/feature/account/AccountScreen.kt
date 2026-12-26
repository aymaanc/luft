package com.chesstutor.app.feature.account

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtScreenTitle
import com.chesstutor.app.design.CtSectionHeader
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtStreak
import com.chesstutor.app.domain.account.GameFilter
import com.chesstutor.app.domain.account.TimeClass
import com.chesstutor.app.domain.puzzle.PuzzleStats
import com.chesstutor.app.viewmodel.AppUiState

/** What the Account pages can do; the nav host wires each one. */
data class AccountActions(
    val onOpenGame: (gameId: String) -> Unit = {},
    /** Opens the games page, with [GameFilter] already set (from "See all" or from Stats). */
    val onOpenGames: (GameFilter) -> Unit = {},
    val onAddGames: () -> Unit = {},
    /** A game rating opens Stats for its clock (D60). */
    val onOpenStats: (TimeClass) -> Unit = {},
    /** The puzzle rating opens Training (D60). */
    val onOpenTraining: () -> Unit = {},
    /** Opens the spaced review of positions from the player's games (Puzzles > Mistakes review). */
    val onReviewMistakes: () -> Unit = {},
    /** Stats: an opening row opens the Learn course that teaches it (D44). */
    val onOpenCourse: (courseId: String) -> Unit = {},
    /** Training: a theme row plays puzzles of that theme. */
    val onPracticeTheme: (theme: String) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

/**
 * The Account tab (plan section 6.4, D60): the player, each rating with its icon and the latest
 * games. There are no tabs: a game rating opens Stats for
 * its clock, the puzzle rating opens Training, and "See all" opens every game.
 */
@Composable
fun AccountScreen(
    state: AppUiState,
    games: GamesState,
    stats: PuzzleStats,
    /** Days in a row the player trained in the app (D110). */
    dayStreak: Int,
    actions: AccountActions,
    modifier: Modifier = Modifier,
) {
    CtScreenBackground(modifier) {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = CtSpacing.xl),
            ) {
                item(key = "top") {
                    CtScreenTitle(title = "Account") {
                        CtStreak(dayStreak)
                        Spacer(Modifier.width(CtSpacing.md))
                        SettingsButton(onClick = actions.onOpenSettings)
                    }
                }
                item(key = "player") { PlayerRow(state, Modifier.padding(horizontal = CtSpacing.gutter, vertical = CtSpacing.md)) }
                item(key = "numbers") {
                    Numbers(
                        state = state,
                        stats = stats,
                        onOpenClock = actions.onOpenStats,
                        onOpenPuzzles = actions.onOpenTraining,
                        modifier = Modifier.padding(horizontal = CtSpacing.gutter),
                    )
                }
                item(key = "games-header") {
                    CtSectionHeader(
                        title = "Recent games",
                        actionLabel = if (games.games.isNotEmpty()) "See all" else null,
                        onAction = { actions.onOpenGames(GameFilter()) },
                        modifier = Modifier.padding(start = CtSpacing.gutter, end = CtSpacing.gutter, top = CtSpacing.md),
                    )
                }
                if (games.games.isEmpty()) {
                    item(key = "games-empty") { NoGames(loading = games.loading, onAddGames = actions.onAddGames) }
                } else {
                    items(games.games.take(RECENT_GAMES), key = { "recent-${it.id}" }) { game ->
                        GameListRow(
                            game = game,
                            onClick = { actions.onOpenGame(game.id) },
                            accuracy = games.analysed[game.id]?.accuracyFor(game.userColor),
                            modifier = Modifier.padding(horizontal = CtSpacing.gutter),
                        )
                    }
                }
            }
        }
    }
}

private const val RECENT_GAMES = 3
