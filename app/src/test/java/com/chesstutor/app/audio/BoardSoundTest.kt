package com.chesstutor.app.audio

import com.chesstutor.app.R
import com.chesstutor.app.board.BoardSound
import org.junit.Assert.assertEquals
import org.junit.Test

class BoardSoundTest {

    @Test
    fun everyBoardEventHasASound() {
        BoardSound.entries.forEach { ChessSoundManager.rawFor(it) }
        assertEquals(R.raw.sfx_castle, ChessSoundManager.rawFor(BoardSound.CASTLE))
        assertEquals(R.raw.sfx_correct, ChessSoundManager.rawFor(BoardSound.CORRECT))
    }
}
