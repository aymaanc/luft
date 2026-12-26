package com.chesstutor.app.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch

/** Stockfish 11's `eval`, read from what it really prints, by an engine that is gone afterwards. */
class PositionTermsTest {

    /** As printed after 1.e4 e5 2.Nf3 by the engine this app ships. */
    private val table = """
     Term    |    White    |    Black    |    Total   
             |   MG    EG  |   MG    EG  |   MG    EG 
 ------------+-------------+-------------+------------
    Material |  ----  ---- |  ----  ---- |  0.46  0.27
   Imbalance |  ----  ---- |  ----  ---- |  0.00  0.00
       Pawns |  0.46 -0.10 |  0.46 -0.10 |  0.00  0.00
     Knights | -0.08 -0.17 |  0.00 -0.16 | -0.08 -0.01
     Bishops | -0.27 -0.87 | -0.15 -0.61 | -0.11 -0.26
       Rooks | -0.24 -0.05 | -0.24 -0.05 |  0.00  0.00
      Queens |  0.00  0.00 |  0.00  0.00 |  0.00  0.00
    Mobility | -0.27 -0.14 | -0.27 -0.29 |  0.00  0.15
 King safety |  0.67 -0.05 |  0.59 -0.05 |  0.08  0.00
     Threats |  0.45  0.42 |  0.13  0.13 |  0.32  0.29
      Passed |  0.00  0.00 |  0.00  0.00 |  0.00  0.00
       Space |  0.53  0.00 |  0.53  0.00 |  0.00  0.00
  Initiative |  ----  ---- |  ----  ---- |  0.00  0.16
 ------------+-------------+-------------+------------
       Total |  ----  ---- |  ----  ---- |  0.66  0.59

Total evaluation: 0.53 (white side)
"""

    @Test
    fun theTableIsReadBySideAndPhase() {
        val terms = PositionTerms.parse(table.lines())!!
        assertEquals(TermScore(0.67, -0.05), terms.white[Term.KING])
        assertEquals(TermScore(0.59, -0.05), terms.black[Term.KING])
        assertEquals("knights, bishops, rooks, queens and mobility together", -0.86, terms.white[Term.ACTIVITY]!!.middle, 0.001)
        assertEquals(0.53, terms.total, 0.0)
    }

    @Test
    fun aKingInCheckOrAStrangeAnswerGivesNothing() {
        assertNull(PositionTerms.parse(listOf("Total evaluation: none (in check)")))
        assertNull(PositionTerms.parse(table.lines().filter { "King safety" !in it }))
        assertNull(PositionTerms.parse(emptyList()))
    }

    private class Scripted(private val output: InputStream) : Process() {
        val asked = ByteArrayOutputStream()
        val ended = CountDownLatch(1)
        override fun getOutputStream() = asked
        override fun getInputStream() = output
        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun waitFor() = 0
        override fun exitValue() = 0
        override fun destroy() = ended.countDown()
    }

    private fun launcher(process: Process, missing: String? = null) = object : NativeProcessLauncher {
        override fun preflight(path: String) = missing
        override fun sizeBytes(path: String): Long? = null
        override fun start(path: String) = process
    }

    private val fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2"

    @Test
    fun oneProcessAnswersEveryPositionAndEnds() = runBlocking {
        val process = Scripted(ByteArrayInputStream("Stockfish 11\n$table\nreadyok\nTotal evaluation: none (in check)\nreadyok\n".toByteArray()))
        val answers = TermsReader("/fake", launcher(process)).read(listOf(fen, "not a position", fen))
        assertNotNull(answers[0])
        assertNull("never sent: it could end the engine", answers[1])
        assertNull(answers[2])
        assertEquals(2, Regex("position fen").findAll(process.asked.toString()).count())
        assertEquals("the engine was ended", 0L, process.ended.count)
    }

    @Test
    fun aMissingOrSilentEngineIsNoHarm() = runBlocking {
        assertEquals(listOf(null), TermsReader("/fake", launcher(Scripted(ByteArrayInputStream(ByteArray(0))), missing = "not there")).read(listOf(fen)))
        lateinit var silent: Scripted
        silent = Scripted(object : InputStream() {
            override fun read(): Int { silent.ended.await(); return -1 }
        })
        val began = System.nanoTime()
        assertEquals(listOf(null), TermsReader("/fake", launcher(silent), timeoutMs = 100).read(listOf(fen)))
        assertTrue((System.nanoTime() - began) / 1_000_000 < 3_000)
    }
}
