package com.chesstutor.app.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chesstutor.app.design.CtMetalIcon
import com.chesstutor.app.design.CtColors
import com.chesstutor.app.design.CtShapes
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtType
import com.chesstutor.app.design.ctPressable
import com.chesstutor.app.domain.account.TimeClass
import com.chesstutor.app.domain.puzzle.PuzzleStats
import com.chesstutor.app.feature.home.PlayerAvatar
import com.chesstutor.app.viewmodel.AppUiState

/** The player's picture and name. */
@Composable
internal fun PlayerRow(state: AppUiState, modifier: Modifier = Modifier) {
    val name = state.appSettings.playerName.trim()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CtSpacing.md)) {
        PlayerAvatar(state.appSettings.picture, name, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CtSpacing.xxs)) {
            Text(name.ifEmpty { "You" }, style = CtType.TitleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The way to Settings: a gear beside the page's title, as players expect. */
@Composable
internal fun SettingsButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(CtSpacing.touchTarget)
            .clip(CtShapes.Pill)
            .background(CtColors.Surface)
            .ctPressable(onClickLabel = "Open settings", onClick = onClick)
            .semantics { contentDescription = "Settings" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Settings, contentDescription = null, tint = CtColors.Text, modifier = Modifier.size(20.dp))
    }
}

/** One rating in the row under the player: a game clock, or the puzzles when [clock] is null. */
internal data class RatingCell(val value: String, val label: String, val clock: TimeClass?)

/** The app's own rating and the puzzle rating. */
internal fun ratingCells(state: AppUiState, puzzleRating: Int): List<RatingCell> = listOf(
    RatingCell("${state.effectiveUserRating}", "Rating", TimeClass.RAPID),
    RatingCell("$puzzleRating", "Puzzles", clock = null),
)

/** Each rating under its clock's icon, kept apart by a thin rule. A rating opens its stats. */
@Composable
internal fun Numbers(
    state: AppUiState,
    stats: PuzzleStats,
    onOpenClock: (TimeClass) -> Unit,
    onOpenPuzzles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ratingCells(state, stats.rating).forEachIndexed { i, cell ->
                if (i > 0) Box(Modifier.width(1.dp).height(40.dp).background(CtColors.Line))
                Figure(cell, onClick = { cell.clock?.let(onOpenClock) ?: onOpenPuzzles() }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Figure(cell: RatingCell, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .ctPressable(onClickLabel = if (cell.clock == null) "Open training" else "Open ${cell.label} stats", onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = CtSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (cell.clock != null) ClockIcon(cell.clock, size = 22.dp) else CtMetalIcon(Icons.Rounded.Extension, size = 22.dp)
        Text(cell.value, style = CtType.Number.copy(color = CtColors.Text), maxLines = 1)
        Text(cell.label, style = CtType.Caption, maxLines = 1)
    }
}
