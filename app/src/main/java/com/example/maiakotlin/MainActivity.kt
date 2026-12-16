package com.example.maiakotlin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.maiakotlin.ui.screens.GameScreen
import com.example.maiakotlin.ui.screens.HomeScreen
import com.example.maiakotlin.ui.screens.RecentGamesScreen
import com.example.maiakotlin.ui.theme.MaiaKotlinTheme

enum class ScreenRoute {
    Home,
    Game,
    RecentGames
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaiaKotlinTheme {
                val vm: AppViewModel = viewModel()
                var route by remember { mutableStateOf(ScreenRoute.Home) }

                Surface(modifier = Modifier.fillMaxSize()) {
                    when (route) {
                        ScreenRoute.Home -> HomeScreen(
                            state = vm.uiState,
                            onSideChanged = vm::setSideChoice,
                            onEloChanged = vm::setTargetElo,
                            onTimePresetChanged = vm::setTimePreset,
                            onLadderToggled = vm::setLadderEnabled,
                            onStartGame = {
                                vm.startNewGame()
                                route = ScreenRoute.Game
                            },
                            onOpenRecentGames = {
                                vm.refreshRecentGames()
                                route = ScreenRoute.RecentGames
                            }
                        )

                        ScreenRoute.Game -> GameScreen(
                            state = vm.uiState,
                            onSquareTap = vm::onSquareTapped,
                            onStepPly = vm::stepViewedPly,
                            onResign = vm::resignGame,
                            onOfferDraw = vm::offerDraw,
                            onFlipBoard = vm::flipBoard,
                            onRematch = vm::startNewGame,
                            onNavigateHome = {
                                vm.saveAndLeaveToHome()
                                route = ScreenRoute.Home
                            }
                        )

                        ScreenRoute.RecentGames -> RecentGamesScreen(
                            games = vm.uiState.recentGames,
                            onBack = { route = ScreenRoute.Home },
                            onDeleteGame = vm::deleteRecentGame
                        )
                    }
                }
            }
        }
    }
}