package com.example.maiakotlin

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.maiakotlin.ui.components.FloatingNavBar
import com.example.maiakotlin.ui.components.NavTab
import com.example.maiakotlin.ui.screens.GameScreen
import com.example.maiakotlin.ui.screens.HomeScreen
import com.example.maiakotlin.ui.screens.ProfileScreen
import com.example.maiakotlin.ui.screens.SettingsScreen
import com.example.maiakotlin.ui.screens.TournamentScreen
import com.example.maiakotlin.ui.theme.MaiaKotlinTheme
import com.example.maiakotlin.ui.theme.ObsidianBg

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaiaKotlinTheme {
                val vm: AppViewModel = viewModel()
                var currentTab by remember { mutableStateOf(NavTab.Play) }
                var inGame by remember { mutableStateOf(false) }
                var showTournament by remember { mutableStateOf(false) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBg
                ) {
                    when {
                        inGame -> {
                            GameScreen(
                                state = vm.uiState,
                                onSquareTap = vm::onSquareTapped,
                                onStepPly = vm::stepViewedPly,
                                onResign = vm::resignGame,
                                onOfferDraw = vm::offerDraw,
                                onFlipBoard = vm::flipBoard,
                                onRematch = vm::startNewGame,
                                onTakeback = vm::takebackMove,
                                onSelectPromotion = vm::selectPromotion,
                                onDismissPromotion = vm::dismissPromotion,
                                onNavigateHome = {
                                    vm.saveAndLeaveToHome()
                                    inGame = false
                                }
                            )
                        }

                        showTournament -> {
                            TournamentScreen(
                                humanElo = vm.uiState.playerRating.toInt(),
                                onBack = { showTournament = false }
                            )
                        }

                        else -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                when (currentTab) {
                                    NavTab.Play -> HomeScreen(
                                        state = vm.uiState,
                                        onSideChanged = vm::setSideChoice,
                                        onEloChanged = vm::setTargetElo,
                                        onTimePresetChanged = vm::setTimePreset,
                                        onLadderToggled = vm::setLadderEnabled,
                                        onStartGame = {
                                            vm.startNewGame()
                                            inGame = true
                                        },
                                        onOpenAnalysis = {
                                            val pgn = vm.exportLatestPgn()
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Maia Kotlin PGN")
                                                putExtra(Intent.EXTRA_TEXT, pgn)
                                            }
                                            startActivity(Intent.createChooser(share, "Share PGN"))
                                        }
                                    )

                                    NavTab.Profile -> ProfileScreen(
                                        state = vm.uiState,
                                        onDeleteGame = vm::deleteRecentGame,
                                        onOpenTournament = { showTournament = true }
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

                                FloatingNavBar(
                                    selectedTab = currentTab,
                                    onTabSelected = { tab ->
                                        if (tab == NavTab.Profile) vm.refreshRecentGames()
                                        currentTab = tab
                                    },
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}