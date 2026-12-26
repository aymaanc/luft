package com.chesstutor.app.engine

import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.data.settings.AppSettingsCodec
import com.chesstutor.app.data.settings.ReviewDepth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lighter engine settings for modest phones, and searches waiting while the app is hidden. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneTuningTest {

    @Test
    fun lowMemoryAnd32BitPhonesAreModest() {
        assertTrue("marked low-RAM by Android", PhoneClass.isModest(lowRamDevice = true, totalRamBytes = 4_000_000_000, is64Bit = true))
        assertTrue("a 2 GB phone", PhoneClass.isModest(lowRamDevice = false, totalRamBytes = 1_950_000_000, is64Bit = true))
        assertTrue("a 32-bit phone", PhoneClass.isModest(lowRamDevice = false, totalRamBytes = 4_000_000_000, is64Bit = false))
        assertFalse("a 3 GB 64-bit phone", PhoneClass.isModest(lowRamDevice = false, totalRamBytes = 2_900_000_000, is64Bit = true))
    }

    @Test
    fun aModestPhoneGetsOneThreadAndASmallTable() {
        val modest = NativeEngineConfig.forPhone(modest = true, minUciElo = 1350, maxUciElo = 2850, hasNetwork = false)
        assertEquals(1, modest.threads)
        assertEquals(16, modest.hashMb)
        assertEquals(1350..2850, modest.minUciElo..modest.maxUciElo)
        assertEquals(32, NativeEngineConfig.forPhone(modest = false, minUciElo = 1320, maxUciElo = 3190, hasNetwork = true).hashMb)
    }

    @Test
    fun aSlowPhonesDefaultDepthHoldsUntilThePlayerChooses() {
        val slow = AppSettings(reviewDepth = ReviewDepth.FAST)
        assertEquals(ReviewDepth.FAST, AppSettingsCodec.decode(emptyMap(), slow).reviewDepth)
        assertEquals(ReviewDepth.DEEP, AppSettingsCodec.decode(mapOf(AppSettingsCodec.REVIEW_DEPTH to "DEEP"), slow).reviewDepth)
    }

    @Test
    fun aSearchWaitsWhileTheAppIsHiddenAndRunsWhenItReturns() = runTest {
        var searches = 0
        val client = object : EngineClient by LocalFallbackEngineClient() {
            override suspend fun analyze(request: AnalysisRequest): PositionAnalysis {
                searches++
                error("no answer needed")
            }
        }
        val dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val manager = ChessEngineManager(client, calculationDispatcher = dispatcher, ioDispatcher = dispatcher)
        manager.foreground.setVisible(false)
        val answer = async { manager.analyseLines("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 1, 100) }
        runCurrent()
        assertEquals("nothing is searched in the background", 0, searches)
        manager.foreground.setVisible(true)
        answer.await()
        assertEquals(1, searches)
    }

    /** Seen on a phone: a second copy of the screen opened over the first, and the engine never answered again. */
    @Test
    fun oneScreenReplacingAnotherDoesNotStopTheEngine() = runTest {
        val gate = ForegroundGate()
        gate.setVisible(true)
        gate.setVisible(true)
        gate.setVisible(false)
        val open = async { gate.await() }
        runCurrent()
        assertTrue("one screen still shows", open.isCompleted)
        gate.setVisible(false)
        val hidden = async { gate.await() }
        runCurrent()
        assertFalse("none shows", hidden.isCompleted)
        gate.setVisible(true)
        hidden.await()
    }
}
