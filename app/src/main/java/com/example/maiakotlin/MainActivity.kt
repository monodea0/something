package com.example.maiakotlin

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.maiakotlin.ui.components.FloatingNavBar
import com.example.maiakotlin.ui.components.NavTab
import com.example.maiakotlin.ui.screens.GameScreen
import com.example.maiakotlin.ui.screens.HomeScreen
import com.example.maiakotlin.ui.screens.PlayMode
import com.example.maiakotlin.ui.screens.ProfileScreen
import com.example.maiakotlin.ui.screens.SettingsScreen
import com.example.maiakotlin.ui.theme.MaiaKotlinTheme
import com.example.maiakotlin.ui.theme.ObsidianBg
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaiaKotlinTheme {
                val vm: AppViewModel = viewModel()
                var currentTab by remember { mutableStateOf(NavTab.Play) }
                var tabHistory by remember { mutableStateOf(emptyList<NavTab>()) }
                var inGame by remember { mutableStateOf(false) }
                var tournamentMode by remember { mutableStateOf(false) }
                var showExitConfirmation by remember { mutableStateOf(false) }
                var showBackDialog by remember { mutableStateOf(false) }

                LaunchedEffect(inGame) {
                    if (inGame) {
                        delay(520)
                        vm.onGameTransitionSettled()
                    }
                }

                BackHandler(enabled = !showExitConfirmation && !showBackDialog) {
                    when {
                        inGame -> {
                            if (vm.uiState.gameActive) {
                                showBackDialog = true
                            } else {
                                vm.saveAndLeaveToHome()
                                inGame = false
                                currentTab = NavTab.Play
                                tabHistory = emptyList()
                            }
                        }
                        tabHistory.isNotEmpty() -> {
                            currentTab = tabHistory.last()
                            tabHistory = tabHistory.dropLast(1)
                        }
                        currentTab != NavTab.Play -> currentTab = NavTab.Play
                        else -> showExitConfirmation = true
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBg
                ) {
                    SharedTransitionLayout {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AnimatedContent(
                                targetState = if (inGame) null else currentTab,
                                modifier = Modifier.fillMaxSize(),
                                transitionSpec = {
                                    (fadeIn(tween(320)) + slideInHorizontally(
                                        animationSpec = tween(360, easing = FastOutSlowInEasing)
                                    ) { it / 12 }) togetherWith
                                        (fadeOut(tween(220)) + slideOutHorizontally(
                                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                                        ) { -it / 12 })
                                },
                                label = "screen-navigation"
                            ) { tab ->
                                when (tab) {
                                    null -> GameScreen(
                                        state = vm.uiState,
                                        onSquareTap = vm::onSquareTapped,
                                        onStepPly = vm::stepViewedPly,
                                        onResign = vm::resignGame,
                                        onOfferDraw = vm::offerDraw,
                                        onFlipBoard = vm::flipBoard,
                                        onRematch = {
                                            if (vm.hasActiveUnfinishedGame()) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Finish or resign the current game first",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                vm.startNewGame()
                                            }
                                        },
                                        onTakeback = vm::takebackMove,
                                        onSelectPromotion = vm::selectPromotion,
                                        onDismissPromotion = vm::dismissPromotion,
                                        onNavigateHome = {
                                            if (inGame && vm.uiState.gameActive) {
                                                showBackDialog = true
                                            } else {
                                                vm.saveAndLeaveToHome()
                                                inGame = false
                                                currentTab = NavTab.Play
                                                tabHistory = emptyList()
                                            }
                                        },
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this
                                    )

                                    NavTab.Play -> HomeScreen(
                                        state = vm.uiState,
                                        onSideChanged = vm::setSideChoice,
                                        onEloChanged = vm::setTargetElo,
                                        onTimePresetChanged = vm::setTimePreset,
                                        onLadderToggled = vm::setLadderEnabled,
                                        tournamentMode = tournamentMode,
                                        onPlayModeChanged = { mode ->
                                            tournamentMode = mode == PlayMode.Tournament
                                            vm.setLadderEnabled(mode == PlayMode.Rated)
                                        },
                                        onStartGame = {
                                            if (vm.hasActiveUnfinishedGame()) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    "Finish or resign the current game first",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                vm.startNewGame()
                                                inGame = true
                                            }
                                        },
                                        onImportFen = vm::importFen,
                                        onOpenAnalysis = {
                                            val pgn = vm.exportLatestPgn()
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Maia Kotlin PGN")
                                                putExtra(Intent.EXTRA_TEXT, pgn)
                                            }
                                            startActivity(Intent.createChooser(share, "Share PGN"))
                                        },
                                        onGameSelectedForExport = vm::selectGameForExport,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this
                                    )

                                    NavTab.Profile -> ProfileScreen(
                                        state = vm.uiState,
                                        onDeleteGame = vm::deleteRecentGame
                                    )

                                    NavTab.Settings -> SettingsScreen(
                                        state = vm.uiState,
                                        onLadderToggled = vm::setLadderEnabled,
                                        onImportModel = vm::importModel,
                                        onEloChanged = vm::setTargetElo,
                                        onUnloadModel = vm::unloadModel,
                                        onExportPgnZip = {
                                            val zipFile = vm.exportPgnHistoryZip(this@MainActivity)
                                            if (zipFile == null || !zipFile.exists()) {
                                                Toast.makeText(this@MainActivity, "No PGNs to export", Toast.LENGTH_SHORT).show()
                                            } else {
                                                val uri = FileProvider.getUriForFile(
                                                    this@MainActivity,
                                                    "${packageName}.fileprovider",
                                                    zipFile
                                                )
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/zip"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                startActivity(Intent.createChooser(share, "Share PGN History ZIP"))
                                            }
                                        }
                                    )
                                }
                            }

                            if (!inGame) {
                                FloatingNavBar(
                                    selectedTab = currentTab,
                                    onTabSelected = { tab ->
                                        if (tab != currentTab) {
                                            if (tab == NavTab.Profile) vm.refreshRecentGames()
                                            tabHistory = if (tab == NavTab.Play) {
                                                emptyList()
                                            } else {
                                                tabHistory + currentTab
                                            }
                                            currentTab = tab
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }

                            if (showExitConfirmation) {
                                AlertDialog(
                                    onDismissRequest = { showExitConfirmation = false },
                                    title = { Text("Exit Maia?") },
                                    text = { Text("Are you sure you want to close the app?") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            showExitConfirmation = false
                                            finish()
                                        }) {
                                            Text("Exit")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showExitConfirmation = false }) {
                                            Text("Stay")
                                        }
                                    }
                                )
                            }

                            if (showBackDialog && inGame) {
                                AlertDialog(
                                    onDismissRequest = { showBackDialog = false },
                                    title = { Text("Exit game?") },
                                    text = { Text("You're in the middle of a game. What would you like to do?") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            showBackDialog = false
                                            vm.resignGame()
                                            inGame = false
                                            currentTab = NavTab.Play
                                            tabHistory = emptyList()
                                        }) {
                                            Text("Resign")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = {
                                            showBackDialog = false
                                            vm.saveAndLeaveToHome()
                                            inGame = false
                                            currentTab = NavTab.Play
                                            tabHistory = emptyList()
                                        }) {
                                            Text("Save & Continue Later")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
