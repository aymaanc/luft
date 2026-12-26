package com.chesstutor.app.feature.account

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.chesstutor.app.core.PieceColor
import com.chesstutor.app.data.model.GameRecord
import com.chesstutor.app.data.pgn.PgnOwner
import com.chesstutor.app.data.pgn.PgnReading
import com.chesstutor.app.design.CtButton
import com.chesstutor.app.design.CtButtonStyle
import com.chesstutor.app.design.CtChip
import com.chesstutor.app.design.CtColors
import com.chesstutor.app.design.CtGroupLabel
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtTextField
import com.chesstutor.app.design.CtTopBar
import com.chesstutor.app.design.CtType

/** Where an import stands. */
sealed interface ImportState {
    data class Asking(val error: String? = null) : ImportState
    data object Reading : ImportState
    data class Choosing(val reading: PgnReading) : ImportState
    data object Saving : ImportState
    data class Done(val added: List<GameRecord>, val alreadyHere: Int) : ImportState
}

/**
 * Add games: paste a PGN or open a file, say which player you were, and the games join the
 * list to be reviewed like any other. What could not be read is listed with the reason.
 */
@Composable
fun ImportScreen(
    state: ImportState,
    onText: (String) -> Unit,
    onFile: (Uri) -> Unit,
    onSave: (PgnOwner) -> Unit,
    onReview: () -> Unit,
    onAgain: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CtScreenBackground(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            CtTopBar(title = "Add games", onBack = onBack)
            Column(Modifier.fillMaxWidth().padding(horizontal = CtSpacing.gutter), verticalArrangement = Arrangement.spacedBy(CtSpacing.md)) {
                when (state) {
                    is ImportState.Asking -> Asking(state.error, onText, onFile)
                    ImportState.Reading -> Quiet("Reading the games…")
                    is ImportState.Choosing -> Choosing(state.reading, onSave, onAgain)
                    ImportState.Saving -> Quiet("Saving…")
                    is ImportState.Done -> Done(state, onReview, onBack)
                }
                Spacer(Modifier.height(CtSpacing.xl))
            }
        }
    }
}

@Composable
private fun Quiet(text: String) = Text(text, style = CtType.Body.copy(color = CtColors.Text2))

@Composable
private fun Asking(error: String?, onText: (String) -> Unit, onFile: (Uri) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onFile(uri) }
    Quiet("PGN is the format chess sites and apps export games in. One text can hold many games.")
    error?.let { Text(it, style = CtType.Body.copy(color = CtColors.Error)) }
    // Few file apps know the PGN type, so every file can be picked.
    CtButton(text = "Open a file", onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth())
    CtTextField(value = text, onValueChange = { text = it }, label = "Or paste games here", placeholder = "1. e4 e5 2. Nf3 …", maxLines = 10)
    if (text.isNotBlank()) CtButton(text = "Read these games", onClick = { onText(text) }, modifier = Modifier.fillMaxWidth())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choosing(reading: PgnReading, onSave: (PgnOwner) -> Unit, onAgain: () -> Unit) {
    val names = reading.players.take(MAX_NAMES)
    // "White" and "Black" serve games without names, or of players who are not in the first few.
    val owners = names.map { it to PgnOwner.Named(it) } + listOf("White" to PgnOwner.Side(PieceColor.WHITE), "Black" to PgnOwner.Side(PieceColor.BLACK))
    var chosen by rememberSaveable(reading) { mutableIntStateOf(0) }
    if (reading.games.isNotEmpty()) {
        Text(games(reading.games.size) + " found", style = CtType.Title)
        CtGroupLabel("Which player are you?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(CtSpacing.sm), verticalArrangement = Arrangement.spacedBy(CtSpacing.sm)) {
            owners.forEachIndexed { i, (label, _) -> CtChip(text = label, selected = i == chosen, onClick = { chosen = i }) }
        }
        val owner = owners[chosen].second
        val mine = if (owner is PgnOwner.Named) reading.games.count { it.white.equals(owner.name, true) || it.black.equals(owner.name, true) } else reading.games.size
        if (mine < reading.games.size) Quiet("${games(reading.games.size - mine)} without ${owners[chosen].first} will be left out.")
        CtButton(text = "Add ${games(mine)}", onClick = { onSave(owner) }, modifier = Modifier.fillMaxWidth())
    }
    if (reading.problems.isNotEmpty()) {
        CtGroupLabel("Not read")
        reading.problems.take(MAX_PROBLEMS).forEach { p -> Quiet("${p.number}. ${p.title}: ${p.reason}") }
        if (reading.problems.size > MAX_PROBLEMS) Quiet("And ${reading.problems.size - MAX_PROBLEMS} more.")
    }
    if (reading.games.isEmpty()) CtButton(text = "Try again", onClick = onAgain, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Done(state: ImportState.Done, onReview: () -> Unit, onBack: () -> Unit) {
    Text(if (state.added.isEmpty()) "Nothing new" else "${games(state.added.size)} added", style = CtType.Title)
    if (state.alreadyHere > 0) Quiet("${games(state.alreadyHere)} ${if (state.alreadyHere == 1) "was" else "were"} already here.")
    if (state.added.isNotEmpty()) {
        val count = minOf(state.added.size, ImportViewModel.REVIEW_GAMES)
        Quiet("A review looks at every move, so it takes a minute or so for each game. You can keep using the app.")
        CtButton(text = if (count == 1) "Review it now" else "Review the newest $count now", onClick = onReview, modifier = Modifier.fillMaxWidth())
    }
    CtButton(text = "Done", onClick = onBack, modifier = Modifier.fillMaxWidth(), style = CtButtonStyle.Secondary)
}

private fun games(n: Int): String = "$n game${if (n == 1) "" else "s"}"

private const val MAX_NAMES = 4
private const val MAX_PROBLEMS = 20
