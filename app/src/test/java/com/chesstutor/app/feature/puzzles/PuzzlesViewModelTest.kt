package com.chesstutor.app.feature.puzzles

import com.chesstutor.app.domain.puzzle.PuzzleRating
import com.chesstutor.app.domain.puzzle.AttemptRecord
import com.chesstutor.app.domain.puzzle.InMemoryPuzzleRepository
import com.chesstutor.app.domain.puzzle.Puzzle
import com.chesstutor.app.domain.puzzle.PuzzleMode
import com.chesstutor.app.domain.puzzle.PuzzleOutcome
import com.chesstutor.app.domain.puzzle.PuzzlePack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PuzzlesViewModelTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun ownPositionsStayUnannouncedAndUnrated() = runTest {
        val repository = InMemoryPuzzleRepository()
        val own = Puzzle("own_g_3", "4k3/8/8/8/8/8/8/R3K3 b - - 0 1", listOf("e8e7", "a1a7"), 900, "", emptySet())
        val player = PuzzlePlayer(PuzzleRunSpec(PuzzleMode.THEME, "Practise", 1, prompt = "Find the best move", isOwn = { it.id.startsWith("own_") }, nextPuzzle = { _, _ -> own }), repository, backgroundScope)
        player.start()
        testScheduler.advanceTimeBy(1_000)
        assertEquals("Find the best move", player.state.value.prompt)
        assertFalse(player.state.value.fromOwnGame)
        player.reveal()
        testScheduler.runCurrent()
        assertTrue(player.state.value.fromOwnGame)
        assertEquals(emptyList<Any>(), repository.history().first())
    }

    @Test
    fun theViewModelLoadsThePackAndFollowsTheRepository() = runTest {
        val repository = InMemoryPuzzleRepository()
        val puzzle = Puzzle("p", "8/8/8/8/8/8/8/K6k w - - 0 1", listOf("a1a2", "h1h2"), 500, "fork", emptySet())
        val vm = PuzzlesViewModel(repository, loadPack = { PuzzlePack(listOf(puzzle)) })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.home.collect {} }

        val loaded = vm.home.first { !it.loading }
        assertTrue(loaded.packAvailable)

        val clean = PuzzleOutcome(solved = true, clean = true, mistakes = 0, hintsUsed = 0, revealed = false)
        repository.recordAttempt(AttemptRecord(puzzle, clean, PuzzleMode.PRACTISE, 10_000, System.currentTimeMillis()))
        val after = vm.home.first { it.stats.solved == 1 }
        assertTrue(after.stats.solvedToday)
    }

    @Test
    fun theWelcomeAnswerSetsTheRatingUntilAPuzzleIsPlayed() = runTest {
        val repository = InMemoryPuzzleRepository()
        val puzzle = Puzzle("p", "8/8/8/8/8/8/8/K6k w - - 0 1", listOf("a1a2", "h1h2"), 1200, "fork", emptySet())
        val vm = PuzzlesViewModel(repository, loadPack = { PuzzlePack(listOf(puzzle)) })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.home.collect {} }
        assertEquals(PuzzleRating.MIN, vm.home.first { !it.loading }.stats.rating)

        vm.startAt(1200)
        assertEquals(1200, vm.home.first { it.stats.rating != PuzzleRating.MIN }.stats.rating)

        val missed = PuzzleOutcome(solved = false, clean = false, mistakes = 1, hintsUsed = 0, revealed = true)
        val played = repository.recordAttempt(AttemptRecord(puzzle, missed, PuzzleMode.PRACTISE, 10_000, System.currentTimeMillis())).progress.rating
        vm.startAt(800)
        assertEquals("the rating is the player's own now", played, repository.loadProgress(0).rating)
    }

    @Test
    fun anEmptyPackIsReportedAsUnavailable() = runTest {
        val vm = PuzzlesViewModel(InMemoryPuzzleRepository(), loadPack = { PuzzlePack.EMPTY })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.home.collect {} }
        assertFalse(vm.home.first { !it.loading }.packAvailable)
    }
}
