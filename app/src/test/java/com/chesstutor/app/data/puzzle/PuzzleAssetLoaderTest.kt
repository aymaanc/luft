package com.chesstutor.app.data.puzzle

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.chesstutor.app.domain.puzzle.PuzzlePack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
class PuzzleAssetLoaderTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun loadBundledAsset_returnsNonEmptyPack() = runBlocking {
        val loader = PuzzleAssetLoader(context)
        val pack = loader.load()
        assertFalse("Bundled puzzle pack should not be empty", pack.isEmpty)
        assertTrue("Expected hundreds of puzzles in pack, found ${pack.size}", pack.size > 100)

        // Verify themes and ratings are loaded
        assertTrue(pack.themes.isNotEmpty())
        val first = pack.puzzles.first()
        assertNotNull(first.id)
        assertNotNull(first.fen)
        assertTrue(first.moves.size >= 2)
    }

    /** Pack v2: every line parses, it covers every rating Practise serves, and the alternatives come through. */
    @Test
    fun bundledPackV2_parsesFullyAndCarriesAlternatives() = runBlocking {
        val pack = PuzzleAssetLoader(context).load()
        assertEquals("no line may be dropped by the parser", 0, pack.skippedLines)
        assertTrue("expected the v2 pack (13,485 puzzles), found ${pack.size}", pack.size >= 13_000)
        assertTrue(pack.puzzles.any { it.alternatives.isNotEmpty() })
        // Practise finds a varied run near any rating from 400 to 2400.
        (400..2400 step 100).forEach { rating ->
            val mix = com.chesstutor.app.domain.puzzle.PractiseSelector(pack, avoid = emptySet(), seed = rating.toLong())
            val run = List(20) { mix.next(rating)!! }
            assertTrue("near $rating: ${run.map { it.rating }}", run.all { kotlin.math.abs(it.rating - rating) <= 200 })
            assertEquals("no repeats at $rating", 20, run.map { it.id }.toSet().size)
            assertTrue("mixed goals at $rating", run.map { com.chesstutor.app.domain.puzzle.PuzzleGoal.of(it) }.toSet().size >= 3)
        }
        // Every puzzle can be set up (its opening and first solution move are legal).
        val unplayable = pack.puzzles.count { com.chesstutor.app.domain.puzzle.PuzzleSession.start(it) == null }
        assertEquals("unplayable puzzles", 0, unplayable)
    }

    @Test
    fun fromStream_handlesBothGzipAndPlainText() {
        val line = "p1\trnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1\te2e4 e7e5\t1000\tfork\tfork\t90\n"

        // 1. Plain text stream
        val plainStream = ByteArrayInputStream(line.toByteArray(Charsets.UTF_8))
        val plainPack = PuzzlePack.fromStream(plainStream)
        assertEquals(1, plainPack.size)
        assertEquals("p1", plainPack.puzzles[0].id)

        // 2. Gzipped stream
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(line.toByteArray(Charsets.UTF_8)) }
        val gzipStream = ByteArrayInputStream(bos.toByteArray())
        val gzipPack = PuzzlePack.fromStream(gzipStream)
        assertEquals(1, gzipPack.size)
        assertEquals("p1", gzipPack.puzzles[0].id)
    }

    @Test
    fun loadMissingAsset_returnsEmptyPackGracefully() = runBlocking {
        val loader = PuzzleAssetLoader(context, "non_existent_file.tsv.gz")
        val pack = loader.load()
        assertTrue(pack.isEmpty)
    }
}
