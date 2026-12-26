package com.chesstutor.app.feature.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.chesstutor.app.board.BoardInput
import com.chesstutor.app.board.BoardMarks
import com.chesstutor.app.board.BoardView
import com.chesstutor.app.core.LegalMoveGenerator
import com.chesstutor.app.core.Position
import com.chesstutor.app.core.Square
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.data.settings.BoardOrientation
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtToggleRow
import com.chesstutor.app.design.CtTopBar

/** Changes from the board settings page. Each one is saved straight away. */
class BoardSettingsActions(
    val onShowCoordinates: (Boolean) -> Unit,
    val onSquareNames: (Boolean) -> Unit,
    val onShowLegalDots: (Boolean) -> Unit,
    val onAutoQueen: (Boolean) -> Unit,
    val onOrientation: (BoardOrientation) -> Unit,
)

private val PREVIEW_POSITION = Position.fromFen("r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4")
private val PREVIEW_SELECTED = Square.fromAlgebraic("f3")
private val PREVIEW_MARKS = BoardMarks(
    lastMove = Square.fromAlgebraic("f8") to Square.fromAlgebraic("c5"),
    selected = PREVIEW_SELECTED,
    legalTargets = BoardInput.targetsFrom(PREVIEW_SELECTED, LegalMoveGenerator.generateLegalMoves(PREVIEW_POSITION)),
)

/**
 * Board (mock-up round 12): a preview board that stays put at the top while the
 * choices scroll below it, so every change shows at once. Changes apply to every board.
 * Sound, vibration and reduce motion live in Settings only.
 */
@Composable
fun BoardSettingsScreen(
    settings: AppSettings,
    actions: BoardSettingsActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = settings.boardTheme
    CtScreenBackground(modifier) {
        Column(Modifier.fillMaxSize()) {
            CtTopBar(title = "Board", onBack = onBack)
            BoardView(
                position = PREVIEW_POSITION,
                theme = theme,
                showCoordinates = settings.showCoordinates,
                squareNames = settings.squareNames,
                showLegalDots = settings.showLegalDots,
                marks = PREVIEW_MARKS,
                modifier = Modifier.padding(horizontal = CtSpacing.gutter, vertical = CtSpacing.xs),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = CtSpacing.gutter, end = CtSpacing.gutter, bottom = CtSpacing.xl),
            ) {
                Column(Modifier.padding(top = CtSpacing.lg)) {
                    CtToggleRow("Coordinates", settings.showCoordinates, actions.onShowCoordinates)
                    CtToggleRow("Name every square", settings.squareNames, actions.onSquareNames)
                    CtToggleRow("Move dots", settings.showLegalDots, actions.onShowLegalDots)
                    CtToggleRow("Always promote to a queen", settings.autoQueen, actions.onAutoQueen)
                    CtToggleRow(
                        title = "White always at the bottom",
                        checked = settings.boardOrientation == BoardOrientation.WHITE_ALWAYS_BOTTOM,
                        onCheckedChange = { on -> actions.onOrientation(if (on) BoardOrientation.WHITE_ALWAYS_BOTTOM else BoardOrientation.FOLLOW_SIDE) },
                    )
                }
            }
        }
    }
}
