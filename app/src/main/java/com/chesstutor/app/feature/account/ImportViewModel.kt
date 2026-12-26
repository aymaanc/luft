package com.chesstutor.app.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chesstutor.app.data.pgn.PgnImport
import com.chesstutor.app.data.pgn.PgnOwner
import com.chesstutor.app.data.repository.GameRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Reads a PGN off the main thread and saves the player's games from it. */
class ImportViewModel(
    private val repository: GameRepository,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val mutableState = MutableStateFlow<ImportState>(ImportState.Asking())
    val state: StateFlow<ImportState> = mutableState.asStateFlow()

    /** Reads the games [load] returns; null when the file could not be opened or is too big. */
    fun read(load: suspend () -> String?) {
        if (mutableState.value !is ImportState.Asking) return
        mutableState.value = ImportState.Reading
        viewModelScope.launch {
            val text = load()
            if (text == null) {
                mutableState.value = ImportState.Asking("That file could not be read. It should be a PGN text file of up to $MAX_MB MB.")
                return@launch
            }
            val reading = withContext(worker) { PgnImport.read(text) { !isActive } }
            mutableState.value = if (reading.games.isEmpty() && reading.problems.isEmpty()) ImportState.Asking("No games were found in it.") else ImportState.Choosing(reading)
        }
    }

    fun save(owner: PgnOwner) {
        val reading = (mutableState.value as? ImportState.Choosing)?.reading ?: return
        mutableState.value = ImportState.Saving
        viewModelScope.launch {
            val records = withContext(worker) { PgnImport.records(reading.games, owner, clock()) }
            val known = repository.existingIds(records.map { it.id })
            val added = records.filter { it.id !in known }.sortedByDescending { it.dateMillis }
            repository.saveGames(added)
            mutableState.value = ImportState.Done(added, alreadyHere = records.size - added.size)
        }
    }

    fun again() {
        mutableState.value = ImportState.Asking()
    }

    class Factory(private val repository: GameRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ImportViewModel(repository) as T
    }

    companion object {
        /** Big enough for hundreds of games with clock notes, small enough for a phone with little memory. */
        const val MAX_MB = 4
        const val MAX_BYTES = MAX_MB * 1024 * 1024

        /** The stream's text, or null when it is bigger than [MAX_BYTES]; at most that much is ever held. */
        fun textOf(input: InputStream): String? {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) return out.toString("UTF-8")
                if (out.size() + n > MAX_BYTES) return null
                out.write(buffer, 0, n)
            }
        }

        /** How many of the added games "Review" starts on. */
        const val REVIEW_GAMES = 10
    }
}
