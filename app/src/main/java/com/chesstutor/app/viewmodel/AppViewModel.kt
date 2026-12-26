package com.chesstutor.app.viewmodel

import com.chesstutor.app.data.settings.PlayerPicture
import com.chesstutor.app.data.settings.AppSettingsCodec
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chesstutor.app.audio.ChessSoundManager
import com.chesstutor.app.board.BoardFeedback
import com.chesstutor.app.data.model.LearningProfile
import com.chesstutor.app.data.repository.InMemoryLearningRepository
import com.chesstutor.app.data.repository.LearningRepository
import com.chesstutor.app.data.repository.ReviewRepository
import com.chesstutor.app.data.settings.AppSettings
import com.chesstutor.app.data.settings.BoardOrientation
import com.chesstutor.app.data.settings.InMemorySettingsStore
import com.chesstutor.app.data.settings.ReviewDepth
import com.chesstutor.app.data.settings.SettingsStore
import com.chesstutor.app.design.Appearance
import com.chesstutor.app.engine.ChessEngineManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The app-wide view model (plan 7.1): what every tab shares. That is the player's profile
 * (Home's welcome card), settings,
 * the mistakes due for review, and the engine's health. Each tab's screens have their own
 * feature view models (Home, Learn, Puzzles, Account, Mistakes review).
 *
 * The engine manager is the app's single shared engine (AppContainer), so it is not
 * disposed here: the engine process lives as long as the app process.
 */
class AppViewModel(
    private val reviewRepository: ReviewRepository,
    private val engineManager: ChessEngineManager,
    private val learningRepository: LearningRepository = InMemoryLearningRepository(),
    private val soundManager: ChessSoundManager? = null,
    private val settingsStore: SettingsStore = InMemorySettingsStore(),
) : ViewModel() {

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private val profileMutex = Mutex()

    init {
        // Starting Stockfish takes a moment; the app must not wait for it before showing Home.
        viewModelScope.launch { runCatching { engineManager.initialize() } }
        viewModelScope.launch {
            loadReviews()
            loadProfile()
        }
        viewModelScope.launch {
            // DataStore is the single source of truth for player settings.
            settingsStore.settings.collect { settings ->
                soundManager?.hapticsEnabled = settings.hapticsEnabled
                _state.update { it.copy(appSettings = settings) }
            }
        }
        viewModelScope.launch {
            engineManager.engineStatus.collect { status -> _state.update { it.copy(engineStatus = status) } }
        }
    }

    private suspend fun loadReviews() {
        val all = runCatching { reviewRepository.loadAll() }.getOrDefault(_state.value.reviews)
        _state.update { it.copy(reviews = all) }
    }

    /** Reloads the mistakes due for review after another screen added one ("Practise this mistake"). */
    fun refreshReviews() {
        viewModelScope.launch { loadReviews() }
    }

    private suspend fun loadProfile() {
        runCatching {
            val profile = learningRepository.getProfile()
            // Sound used to live in the learning profile; copy it over once.
            settingsStore.importLegacyOnce(profile.soundEnabled)
            _state.update {
                it.copy(profileLoaded = true, estimatedRating = profile.estimatedRating, assessmentState = profile.assessmentState)
            }
        }.onFailure { ex ->
            // Never leave the app stuck on the loading background if the profile cannot be read.
            _state.update { it.copy(profileLoaded = true, storageWarning = "Could not read your profile: ${ex.message}") }
        }
    }

    private fun persistProfile(transform: (LearningProfile) -> LearningProfile) {
        viewModelScope.launch {
            profileMutex.withLock {
                val current = learningRepository.getProfile()
                learningRepository.saveProfile(transform(current).copy(updatedAt = System.currentTimeMillis()))
            }
        }
    }

    /**
     * The welcome card on Home (it replaced onboarding, D30): the player says roughly how
     * strong they are, which sets the starting rating.
     */
    fun chooseStartingLevel(rating: Int) {
        val completedAt = System.currentTimeMillis()
        persistProfile { it.copy(estimatedRating = rating, assessmentState = "COMPLETE", assessmentCompletedAt = completedAt) }
        _state.update { it.copy(estimatedRating = rating, assessmentState = "COMPLETE") }
    }

    fun runEngineSelfTest() {
        if (_state.value.isRunningEngineSelfTest) return
        _state.update { it.copy(isRunningEngineSelfTest = true, engineSelfTestReport = "Running UCI self-test...") }
        viewModelScope.launch {
            val report = engineManager.runSelfTest()
            _state.update { it.copy(isRunningEngineSelfTest = false, engineSelfTestReport = report) }
        }
    }

    fun setSoundEnabled(enabled: Boolean) = updateSettings { it.copy(soundEnabled = enabled) }

    fun setSquareNames(enabled: Boolean) = updateSettings { it.copy(squareNames = enabled) }
    fun setShowCoordinates(enabled: Boolean) = updateSettings { it.copy(showCoordinates = enabled) }

    fun setShowLegalDots(enabled: Boolean) = updateSettings { it.copy(showLegalDots = enabled) }

    fun setHapticsEnabled(enabled: Boolean) = updateSettings { it.copy(hapticsEnabled = enabled) }

    fun setReduceMotion(enabled: Boolean) = updateSettings { it.copy(reduceMotion = enabled) }


    fun setAutoReview(enabled: Boolean) = updateSettings { it.copy(autoReview = enabled) }

    fun setAutoQueen(enabled: Boolean) = updateSettings { it.copy(autoQueen = enabled) }

    fun setDetailedReasons(enabled: Boolean) = updateSettings { it.copy(detailedReasons = enabled) }
    fun setLiveReasons(enabled: Boolean) = updateSettings { it.copy(liveReasons = enabled) }
    fun setLiveGrades(enabled: Boolean) = updateSettings { it.copy(liveGrades = enabled) }

    fun setBlunderGuard(enabled: Boolean) = updateSettings { it.copy(blunderGuard = enabled) }

    fun setConfirmMoves(enabled: Boolean) = updateSettings { it.copy(confirmMoves = enabled) }

    fun setLockMatchLevel(enabled: Boolean) = updateSettings { it.copy(lockMatchLevel = enabled) }

    fun setOpeningGuide(enabled: Boolean, openings: Set<String>) = updateSettings { it.copy(openingGuide = enabled, guideOpenings = openings) }

    fun setReviewDepth(depth: ReviewDepth) = updateSettings { it.copy(reviewDepth = depth) }

    fun setAppearance(appearance: Appearance) = updateSettings { it.copy(appearance = appearance) }

    fun setPlayerName(name: String) = updateSettings { it.copy(playerName = name.trim().take(AppSettingsCodec.MAX_PLAYER_NAME)) }

    fun setPlayerPicture(picture: PlayerPicture) = updateSettings { it.copy(playerPicture = picture.encoded) }

    fun setBoardOrientation(orientation: BoardOrientation) = updateSettings { it.copy(boardOrientation = orientation) }

    /** Plays a board event's sound and vibration, following the sound and haptics settings. */
    fun playBoardFeedback(feedback: BoardFeedback) {
        soundManager?.play(feedback, _state.value.appSettings.soundEnabled)
    }

    /** Saves a settings change. The state follows through the settings flow collected in init. */
    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        // Update the screen at once; the store confirms the same value a moment later.
        _state.update { it.copy(appSettings = transform(it.appSettings)) }
        viewModelScope.launch {
            runCatching { settingsStore.update(transform) }.onFailure { ex ->
                _state.update { it.copy(storageWarning = "Could not save settings: ${ex.message}") }
            }
        }
    }
}

class AppViewModelFactory(
    private val reviewRepository: ReviewRepository,
    private val engineManager: ChessEngineManager,
    private val learningRepository: LearningRepository,
    private val soundManager: ChessSoundManager?,
    private val settingsStore: SettingsStore,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(AppViewModel::class.java)) { "Unknown ViewModel class: ${modelClass.name}" }
        return AppViewModel(reviewRepository, engineManager, learningRepository, soundManager, settingsStore) as T
    }
}
