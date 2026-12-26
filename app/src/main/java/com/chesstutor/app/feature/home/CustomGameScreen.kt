package com.chesstutor.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.chesstutor.app.design.CtActionPage
import com.chesstutor.app.design.CtButton
import com.chesstutor.app.design.CtGroupLabel
import com.chesstutor.app.design.CtSegmented
import com.chesstutor.app.design.CtSliderRow
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtToggleRow
import com.chesstutor.app.domain.bot.BotProfile
import com.chesstutor.app.domain.game.GameRules
import com.chesstutor.app.domain.game.SideChoice
import com.chesstutor.app.domain.game.TimeControl
import com.chesstutor.app.feature.play.TimeControlPicker
import com.chesstutor.app.feature.play.TimeControlSaver
import kotlin.math.roundToInt

/**
 * A custom game (D92): the computer at any strength, either side and any clock.
 */
@Composable
fun CustomGameScreen(
    onStart: (rating: Int, side: SideChoice, rules: GameRules) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var rating by rememberSaveable { mutableIntStateOf(1200) }
    var side by rememberSaveable { mutableStateOf(SideChoice.RANDOM) }
    var time by rememberSaveable(stateSaver = TimeControlSaver) { mutableStateOf(TimeControl.RAPID_10) }
    var takebacks by rememberSaveable { mutableStateOf(true) }
    var hints by rememberSaveable { mutableStateOf(true) }
    var evalBar by rememberSaveable { mutableStateOf(false) }
    CtActionPage(
        title = "Custom game",
        onBack = onBack,
        bottom = {
            CtButton(text = "Play", onClick = { onStart(rating, side, GameRules(time, takebacks, hints, evalBar)) }, modifier = Modifier.weight(1f))
        },
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CtSpacing.lg)) {
            CtSliderRow(
                title = "Strength",
                value = rating.toFloat(),
                onValueChange = { rating = (it / 50f).roundToInt() * 50 },
                valueRange = BotProfile.MIN_RATING.toFloat()..BotProfile.MAX_RATING.toFloat(),
                valueLabel = if (rating >= BotProfile.MAX_RATING) "Full strength" else "About $rating",
                startLabel = "Beginner",
                endLabel = "Full strength",
            )
            Column(verticalArrangement = Arrangement.spacedBy(CtSpacing.sm)) {
                CtGroupLabel("You play")
                CtSegmented(options = SideChoice.entries, selected = side, label = { it.label }, onSelect = { side = it })
            }
            TimeControlPicker(selected = time, onSelect = { time = it })
            Column {
                CtToggleRow(title = "Takebacks", checked = takebacks, onCheckedChange = { takebacks = it })
                CtToggleRow(title = "Hints", checked = hints, onCheckedChange = { hints = it })
                CtToggleRow(title = "Evaluation bar", checked = evalBar, onCheckedChange = { evalBar = it })
            }
        }
    }
}
