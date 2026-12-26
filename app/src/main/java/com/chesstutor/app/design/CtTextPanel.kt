package com.chesstutor.app.design

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The explanation above a board, in [CtBoardScreen]'s zone. It takes the zone's free height,
 * standing on the board, and long text scrolls inside it, so it can never reach the board: its
 * last line fades while there is more below. It goes back to the top when [about] changes.
 */
@Composable
fun ColumnScope.CtTextPanel(modifier: Modifier = Modifier, about: Any? = null, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(about) { scroll.scrollTo(0) }
    CtSpeechBubble(modifier = modifier.weight(1f, fill = false).fillMaxWidth(), tail = CtTail.None) {
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (scroll.canScrollForward) {
                        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - 28.dp.toPx(), endY = size.height), blendMode = BlendMode.DstIn)
                    }
                }
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(CtSpacing.sm),
            content = content,
        )
    }
}
