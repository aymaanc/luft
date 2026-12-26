package com.chesstutor.app.feature.account

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chesstutor.app.viewmodel.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RatingCellsTest {

    @Test
    fun theAccountPageShowsTheRatingAndThePuzzles() {
        val cells = ratingCells(AppUiState(estimatedRating = 1526), puzzleRating = 1233)
        assertEquals(listOf("Rating", "Puzzles"), cells.map { it.label })
        assertEquals(listOf("1526", "1233"), cells.map { it.value })
    }
}
