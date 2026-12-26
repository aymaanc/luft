package com.chesstutor.app.feature.analysis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtType
import com.chesstutor.app.domain.account.DetailPart

/** The detailed level of an explanation, each part under its own small title. */
@Composable
internal fun DetailParts(parts: List<DetailPart>) = parts.forEach { part ->
    Column(verticalArrangement = Arrangement.spacedBy(CtSpacing.xxs)) {
        Text(part.title, style = CtType.Label)
        Text(part.text, style = CtType.Chat)
    }
}

/** The menu's switch between the short explanations and the detailed ones. */
internal fun detailLabel(detailed: Boolean): String = if (detailed) "Simple explanations" else "Detailed explanations"
