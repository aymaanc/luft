package com.chesstutor.app.feature.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.chesstutor.app.design.ctEnter
import com.chesstutor.app.design.CtTopBar
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.key
import androidx.compose.foundation.ScrollState
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import com.chesstutor.app.feature.home.PlayerAvatar
import com.chesstutor.app.data.settings.PlayerPicture
import com.chesstutor.app.data.settings.AppSettingsCodec
import com.chesstutor.app.design.CtButton
import com.chesstutor.app.design.CtTextField
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.ui.graphics.vector.ImageVector
import com.chesstutor.app.design.CtBackBar
import com.chesstutor.app.design.CtScreenTitle
import com.chesstutor.app.design.CtDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import com.chesstutor.app.BuildConfig
import com.chesstutor.app.data.settings.ReviewDepth
import com.chesstutor.app.design.Appearance
import com.chesstutor.app.design.CtBadge
import com.chesstutor.app.design.CtChip
import com.chesstutor.app.design.CtConfirmDialog
import com.chesstutor.app.design.CtListRow
import com.chesstutor.app.design.CtScreenBackground
import com.chesstutor.app.design.CtSpacing
import com.chesstutor.app.design.CtToggleRow
import com.chesstutor.app.design.CtSegmented
import com.chesstutor.app.design.CtType
import com.chesstutor.app.viewmodel.AppUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the Settings page can do. */
data class SettingsActions(
    val onOpenBoardSettings: () -> Unit = {},
    val onOpenEngineHealth: () -> Unit = {},
    val onOpenLicences: () -> Unit = {},
    val onReviewDepth: (ReviewDepth) -> Unit = {},
    val onSound: (Boolean) -> Unit = {},
    val onHaptics: (Boolean) -> Unit = {},
    val onReduceMotion: (Boolean) -> Unit = {},
    val onLiveGrades: (Boolean) -> Unit = {},
    val onLiveReasons: (Boolean) -> Unit = {},
    val onDetailedReasons: (Boolean) -> Unit = {},
    val onBlunderGuard: (Boolean) -> Unit = {},
    val onConfirmMoves: (Boolean) -> Unit = {},
    val onLockMatchLevel: (Boolean) -> Unit = {},
    val onOpeningGuide: (Boolean) -> Unit = {},
    /** Reviewing the newest games in the background (D107). */
    val onAutoReview: (Boolean) -> Unit = {},
    val onAppearance: (Appearance) -> Unit = {},
    /** The name the app calls the player (D46). */
    val onName: (String) -> Unit = {},
    /** The player's picture (D52), and saving a photo from its bytes. */
    val onPicture: (PlayerPicture) -> Unit = {},
    val savePhoto: suspend (ByteArray) -> Boolean = { false },
    /** Every saved game as one PGN text, for "Export my games". */
    val exportPgn: suspend () -> String = { "" },
    /** The crash log on this phone ("" when there were no crashes), and clearing it. */
    val crashLog: suspend () -> String = { "" },
    val clearCrashLog: suspend () -> Unit = {},
    /** The "another move works" puzzle reports as text ("" when none), and clearing them. */
    val puzzleReports: suspend () -> String = { "" },
    val clearPuzzleReports: suspend () -> Unit = {},
    /** Erases every game, progress, setting, then restarts the app. */
    val eraseEverything: suspend () -> Unit = {},
    /** "Support the developer" link; blank hides the row. */
    val supportUrl: String = BuildConfig.SUPPORT_URL,
    val onBack: () -> Unit = {},
)

/** Luft's own source, which the GPL asks to be offered with the app, and the app it is built on. */
const val SOURCE_URL = "https://github.com/aymaanc/luft"
const val ORIGINAL_URL = "https://github.com/Bennykent21/Chess-tutor-app"

/**
 * Settings: appearance and the board first, then your profile, sound, the engine, your data
 * (export, crash log, puzzle reports, erase everything) and About.
 */
@Composable
fun SettingsScreen(
    state: AppUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var exportMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmErase by rememberSaveable { mutableStateOf(false) }
    var nameOpen by rememberSaveable { mutableStateOf(false) }
    var pictureOpen by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    BackHandler(enabled = page != null) { page = null }
    var pictureBusy by remember { mutableStateOf(false) }
    var pictureMessage by remember { mutableStateOf<String?>(null) }
    fun usePhoto(image: ByteArray?, failure: String) {
        scope.launch {
            if (image != null && actions.savePhoto(image)) {
                actions.onPicture(PlayerPicture.Photo(System.currentTimeMillis()))
                pictureOpen = false
            } else {
                pictureMessage = failure
            }
            pictureBusy = false
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pictureBusy = true
            pictureMessage = null
            scope.launch {
                val image = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() }
                usePhoto(image, "That picture could not be read. Try another one.")
            }
        }
    }
    // Re-read after a share or clear, so the counts stay true.
    var dataVersion by remember { mutableIntStateOf(0) }
    var crashText by remember { mutableStateOf("") }
    var reportText by remember { mutableStateOf("") }
    LaunchedEffect(dataVersion) {
        crashText = runCatching { actions.crashLog() }.getOrDefault("")
        reportText = runCatching { actions.puzzleReports() }.getOrDefault("")
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-chess-pgn")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            exportMessage = runCatching {
                val text = actions.exportPgn()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: error("no stream")
                }
                "Your games were saved."
            }.getOrElse { "The file could not be saved." }
        }
    }
    fun share(subject: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(send, subject)) }
    }

    CtScreenBackground(modifier) {
        val scroll = remember(page) { ScrollState(0) }
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            val open = page
            if (open == null) {
                CtBackBar(onBack = actions.onBack)
                CtScreenTitle(title = "Settings")
            } else {
                CtTopBar(title = open.title, onBack = { page = null })
            }
            key(open) {
                Column(Modifier.padding(horizontal = CtSpacing.gutter).ctEnter()) {
                    when (open) {
                        null -> SettingsPage.entries.forEach { entry ->
                            CtListRow(title = entry.title, icon = entry.icon, subtitle = summaryOf(entry, state), onClick = { page = entry })
                        }
                        SettingsPage.APPEARANCE -> {
                                CtSegmented(
                                    options = Appearance.entries,
                                    selected = state.appSettings.appearance,
                                    label = { it.label },
                                    onSelect = actions.onAppearance,
                                )
                                Spacer(Modifier.height(CtSpacing.md))
                                CtListRow(
                                    title = "Board",
                                    icon = Icons.Rounded.GridOn,
                                    subtitle = "Coordinates, square names, move dots",
                                    onClick = actions.onOpenBoardSettings,
                                )
                        }
                        SettingsPage.PROFILE -> {
                                CtListRow(
                                    title = "Name",
                                    icon = Icons.Rounded.Person,
                                    subtitle = state.appSettings.playerName.ifBlank { "Not set" },
                                    onClick = { nameOpen = true },
                                )
                                CtListRow(
                                    title = "Picture",
                                    icon = Icons.Rounded.Image,
                                    onClick = {
                                        pictureMessage = null
                                        pictureOpen = true
                                    },
                                    leading = { PlayerAvatar(state.appSettings.picture, state.appSettings.playerName) },
                                )
                        }
                        SettingsPage.PLAY -> {
                                CtToggleRow(title = "Sound", checked = state.appSettings.soundEnabled, onCheckedChange = actions.onSound)
                                CtToggleRow(title = "Vibration", checked = state.appSettings.hapticsEnabled, onCheckedChange = actions.onHaptics)
                                CtToggleRow(title = "Grade moves as you play", checked = state.appSettings.liveGrades, onCheckedChange = actions.onLiveGrades)
                                CtToggleRow(title = "Explain moves as you play", checked = state.appSettings.liveReasons, onCheckedChange = actions.onLiveReasons)
                                CtToggleRow(title = "Detailed explanations", checked = state.appSettings.detailedReasons, onCheckedChange = actions.onDetailedReasons)
                                CtToggleRow(title = "Warn before a blunder", checked = state.appSettings.blunderGuard, onCheckedChange = actions.onBlunderGuard)
                                CtToggleRow(title = "Confirm each move", checked = state.appSettings.confirmMoves, onCheckedChange = actions.onConfirmMoves)
                                CtToggleRow(title = "Keep Quick match at one level", checked = state.appSettings.lockMatchLevel, onCheckedChange = actions.onLockMatchLevel)
                                CtToggleRow(title = "Show opening moves", checked = state.appSettings.openingGuide, onCheckedChange = actions.onOpeningGuide)
                                CtToggleRow(title = "Reduce motion", checked = state.appSettings.reduceMotion, onCheckedChange = actions.onReduceMotion)
                        }
                        SettingsPage.ENGINE -> {
                                Text("Game review depth", style = CtType.Label)
                                Spacer(Modifier.height(CtSpacing.sm))
                                CtSegmented(
                                    options = ReviewDepth.entries,
                                    selected = state.appSettings.reviewDepth,
                                    label = { it.label },
                                    onSelect = actions.onReviewDepth,
                                )
                                Spacer(Modifier.height(CtSpacing.xs))
                                Text(state.appSettings.reviewDepth.detail, style = CtType.Caption)
                                CtToggleRow(title = "Review new games by itself", checked = state.appSettings.autoReview, onCheckedChange = actions.onAutoReview)
                                CtListRow(
                                    title = "Engine health",
                                    subtitle = if (state.engineStatus.isDegraded) "Stockfish is not running: using a weaker engine" else "Check that Stockfish runs on this phone",
                                    icon = if (state.engineStatus.isDegraded) Icons.Rounded.Warning else Icons.Rounded.Memory,
                                    onClick = actions.onOpenEngineHealth,
                                    trailing = if (state.engineStatus.isDegraded) { { CtBadge(text = "Lite engine", icon = Icons.Rounded.Warning) } } else null,
                                )
                        }
                        SettingsPage.DATA -> {
                                CtListRow(
                                    title = "Export my games",
                                    subtitle = exportMessage ?: "One PGN file for other chess apps",
                                    icon = Icons.Rounded.Download,
                                    onClick = { exporter.launch("luft-games.pgn") },
                                )
                                ShareRow(
                                    title = "Crash log",
                                    icon = Icons.Rounded.BugReport,
                                    empty = "No crashes recorded on this phone.",
                                    filled = "The app crashed ${countLabel(crashCount(crashText), "time")} recently. Tap to share the log.",
                                    text = crashText,
                                    onShare = { share("Luft crash log", crashText) },
                                    onClear = { scope.launch { actions.clearCrashLog(); dataVersion++ } },
                                )
                                ShareRow(
                                    title = "Puzzle reports",
                                    icon = Icons.Rounded.Flag,
                                    empty = "Reports of another move that works appear here.",
                                    filled = "${countLabel(reportText.lines().count { it.isNotBlank() }, "report")} to share, so the puzzles can be checked.",
                                    text = reportText,
                                    onShare = { share("Luft puzzle reports", reportText) },
                                    onClear = { scope.launch { actions.clearPuzzleReports(); dataVersion++ } },
                                )
                                CtListRow(
                                    title = "Erase everything",
                                    subtitle = "Games, progress and settings",
                                    icon = Icons.Rounded.DeleteForever,
                                    onClick = { confirmErase = true },
                                )
                        }
                        SettingsPage.ABOUT -> {
                                Column(Modifier.padding(vertical = CtSpacing.sm)) {
                                    Text("Luft ${BuildConfig.VERSION_NAME}", style = CtType.TitleSmall)
                                    Text("Free software under the GNU GPL v3. Everything runs on your phone, with no internet access.", style = CtType.Caption)
                                }
                                CtListRow(
                                    title = "Source code",
                                    subtitle = "github.com/aymaanc/luft",
                                    icon = Icons.Rounded.Code,
                                    onClick = { runCatching { uriHandler.openUri(SOURCE_URL) } },
                                )
                                CtListRow(
                                    title = "Based on Chess Tutor",
                                    subtitle = "github.com/Bennykent21/Chess-tutor-app",
                                    icon = Icons.Rounded.Code,
                                    onClick = { runCatching { uriHandler.openUri(ORIGINAL_URL) } },
                                )
                                CtListRow(
                                    title = "Open-source licences",
                                    subtitle = "Stockfish, Maia, puzzles, pieces, sounds, fonts and libraries",
                                    icon = Icons.Rounded.Description,
                                    onClick = actions.onOpenLicences,
                                )
                                // Only in builds that carry a support link (plan section 9).
                                if (actions.supportUrl.isNotBlank()) {
                                    CtListRow(
                                        title = "Support the developer",
                                        subtitle = "Luft is free. If it helps you, you can chip in.",
                                        icon = Icons.Rounded.Favorite,
                                        onClick = { runCatching { uriHandler.openUri(actions.supportUrl) } },
                                    )
                                }
                        }
                    }
                    Spacer(Modifier.height(CtSpacing.xl))
                }
            }
        }
        CtDialog(visible = pictureOpen, onDismiss = { pictureOpen = false }) {
            PlayerPictureChoices(
                current = state.appSettings.picture,
                name = state.appSettings.playerName,
                busy = pictureBusy,
                message = pictureMessage,
                onPhone = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onChoose = { choice ->
                    actions.onPicture(choice)
                    pictureOpen = false
                },
            )
        }
        CtDialog(visible = nameOpen, onDismiss = { nameOpen = false }) {
            var draft by rememberSaveable(nameOpen) { mutableStateOf(state.appSettings.playerName) }
            CtTextField(value = draft, onValueChange = { draft = it.take(AppSettingsCodec.MAX_PLAYER_NAME) }, label = "Name", placeholder = "What should the app call you?")
            CtButton(text = "Save", onClick = { actions.onName(draft); nameOpen = false }, modifier = Modifier.fillMaxWidth())
        }
    }
    if (confirmErase) {
        CtConfirmDialog(
            title = "Erase everything?",
            text = "Your games, progress and settings will be deleted from this phone. This cannot be undone.",
            confirmLabel = "Erase",
            onConfirm = {
                confirmErase = false
                scope.launch { actions.eraseEverything() }
            },
            onDismiss = { confirmErase = false },
        )
    }
}

/** The sub-pages of Settings, in the order of the menu. */
private enum class SettingsPage(val title: String, val icon: ImageVector) {
    APPEARANCE("Appearance", Icons.Rounded.Palette),
    PROFILE("Profile", Icons.Rounded.Person),
    PLAY("Sound and play", Icons.AutoMirrored.Rounded.VolumeUp),
    ENGINE("Engine", Icons.Rounded.Memory),
    DATA("Your data", Icons.Rounded.Storage),
    ABOUT("About", Icons.Rounded.Info),
}

/** One short line under each menu row: what is set, where that is worth seeing. */
private fun summaryOf(page: SettingsPage, state: AppUiState): String? = when (page) {
    SettingsPage.APPEARANCE -> state.appSettings.appearance.label
    SettingsPage.PROFILE -> state.appSettings.playerName.ifBlank { null }
    SettingsPage.PLAY -> null
    SettingsPage.ENGINE -> if (state.engineStatus.isDegraded) "Using a weaker engine" else null
    SettingsPage.DATA -> null
    SettingsPage.ABOUT -> "Version ${BuildConfig.VERSION_NAME}"
}

/** A text the player may share (crash log, puzzle reports): tap the row to share it; Clear empties it. */
@Composable
private fun ShareRow(
    title: String,
    icon: ImageVector,
    empty: String,
    filled: String,
    text: String,
    onShare: () -> Unit,
    onClear: () -> Unit,
) {
    val has = text.isNotBlank()
    CtListRow(
        title = title,
        subtitle = if (has) filled else empty,
        icon = icon,
        onClick = { if (has) onShare() },
        trailing = if (has) { { CtChip(text = "Clear", onClick = onClear) } } else null,
    )
}

/** How many crashes a crash log holds (each starts with its own header line). */
internal fun crashCount(log: String): Int = log.lines().count { it.startsWith("=== Crash") }

/** "1 time", "3 times". */
internal fun countLabel(count: Int, noun: String): String = "$count $noun" + if (count == 1) "" else "s"
