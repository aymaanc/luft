package com.chesstutor.app.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Asks Stockfish 11 for its named scores (`eval`). They need no search, so the engine is started
 * for one question and ends with it: nothing stays in memory between moves.
 */
class TermsReader(
    private val binaryPath: String,
    private val launcher: NativeProcessLauncher = SystemProcessLauncher,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val timeoutMs: Long = 3_000,
) {
    /** The scores for each of [fens], null where there are none. All null when the engine cannot run. */
    suspend fun read(fens: List<String>): List<PositionTerms?> {
        val none = fens.map { null }
        if (fens.isEmpty() || launcher.preflight(binaryPath) != null) return none
        return withContext(dispatcher) {
            try {
                ask(fens)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                none
            }
        }
    }

    private suspend fun ask(fens: List<String>): List<PositionTerms?> = coroutineScope {
        val process = launcher.start(binaryPath)
        // A silent engine would hold the read below for ever; ending it ends the read.
        val guard = launch(Dispatchers.Default) {
            delay(timeoutMs)
            process.destroy()
        }
        try {
            val writer = process.outputStream.bufferedWriter()
            val reader = process.inputStream.bufferedReader()
            fens.map { fen ->
                if (!EngineFenGate.isAcceptable(fen)) return@map null
                writer.write("position fen $fen\neval\nisready\n")
                writer.flush()
                val output = mutableListOf<String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.trim() == "readyok") break
                    output += line
                }
                PositionTerms.parse(output)
            }
        } finally {
            guard.cancel()
            process.destroy()
        }
    }
}
