package com.chesstutor.app.viewmodel

import com.chesstutor.app.design.Appearance
import com.chesstutor.app.data.model.LearningProfile
import com.chesstutor.app.data.repository.InMemoryLearningRepository
import com.chesstutor.app.data.repository.InMemoryReviewRepository
import com.chesstutor.app.data.settings.InMemorySettingsStore
import com.chesstutor.app.domain.ReviewItem
import com.chesstutor.app.engine.ChessEngineManager
import com.chesstutor.app.engine.LocalFallbackEngineClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun review(id: String) = ReviewItem(
        id = id, fen = "8/8/8/8/8/8/8/K6k w - - 0 1", dueAt = Instant.EPOCH, stage = 0, attempts = 0,
        mistakeUci = "a1a2", bestMoveUci = "a1b1", explanation = "", intervalDays = 1,
    )

    @Test
    fun readsTheProfileAndMistakesThenSavesTheWelcomeAnswer() = runTest(dispatcher) {
        val learning = InMemoryLearningRepository(LearningProfile(estimatedRating = 700))
        val reviews = InMemoryReviewRepository().apply { upsert(review("a")) }
        val vm = AppViewModel(reviews, ChessEngineManager(LocalFallbackEngineClient(), ioDispatcher = dispatcher), learningRepository = learning)
        assertFalse("nothing read yet", vm.state.value.profileLoaded)
        advanceUntilIdle()

        val loaded = vm.state.value
        assertTrue(loaded.profileLoaded)
        assertEquals(700, loaded.effectiveUserRating)
        assertEquals("NOT_STARTED", loaded.assessmentState)
        assertEquals(listOf("a"), loaded.reviews.map { it.id })

        vm.chooseStartingLevel(1200)
        reviews.upsert(review("b"))
        vm.refreshReviews()
        advanceUntilIdle()
        assertEquals(1200, vm.state.value.effectiveUserRating)
        assertEquals("COMPLETE", learning.getProfile().assessmentState)
        assertEquals(1200, learning.getProfile().estimatedRating)
        assertEquals(2, vm.state.value.reviews.size)
    }

    @Test
    fun settingsChangesShowAtOnceAndAreSaved() = runTest(dispatcher) {
        val store = InMemorySettingsStore()
        val vm = AppViewModel(InMemoryReviewRepository(), ChessEngineManager(LocalFallbackEngineClient(), ioDispatcher = dispatcher), settingsStore = store)
        advanceUntilIdle()
        vm.setAppearance(Appearance.DARK)
        vm.setSoundEnabled(false)
        assertEquals(Appearance.DARK, vm.state.value.appSettings.appearance)
        advanceUntilIdle()
        val saved = store.settings.first()
        assertEquals(Appearance.DARK, saved.appearance)
        assertFalse(saved.soundEnabled)
    }
}
