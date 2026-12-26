package com.chesstutor.app.feature.analysis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chesstutor.app.design.CtColors
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtType

/** How far the engine is with the position on the board; [changedFrom] is its first choice, if a deeper look found a better move. */
internal data class SearchProgress(val depth: Int?, val done: Boolean = false, val changedFrom: String? = null)

/** One quiet line that says whether the engine is still looking for something better, and how many moves deep it is. */
@Composable
internal fun SearchLine(progress: SearchProgress, changedFrom: String? = null, text: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CtSpacing.sm)) {
        if (progress.done) Icon(Icons.Rounded.Check, contentDescription = null, tint = CtColors.Text2, modifier = Modifier.size(14.dp))
        else CircularProgressIndicator(Modifier.size(12.dp), color = CtColors.Text2, strokeWidth = 1.5.dp)
        val depth = progress.depth?.let { if (progress.done) " to depth $it" else ", depth $it" }.orEmpty()
        val change = changedFrom?.let { ". First choice was $it" }.orEmpty()
        Text(text ?: if (progress.done) "Checked$depth$change" else "Still checking for better$depth", style = CtType.Caption.copy(color = CtColors.Text2))
    }
}
