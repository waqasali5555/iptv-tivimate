package com.plextech.tvplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.model.PlaylistProfile
import com.plextech.tvplayer.ui.screens.HomeTvScreen
import com.plextech.tvplayer.ui.screens.LoginScreen
import com.plextech.tvplayer.ui.screens.MultiViewScreen
import com.plextech.tvplayer.ui.viewmodel.HomeViewModel
import com.plextech.tvplayer.ui.viewmodel.LoginViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colorScheme = darkColorScheme(
                primary = BrandConfig.ThemeColors.Primary,
                secondary = BrandConfig.ThemeColors.Secondary,
                background = BrandConfig.ThemeColors.Background,
                surface = BrandConfig.ThemeColors.Surface,
                onPrimary = BrandConfig.ThemeColors.TextPrimary,
                onBackground = BrandConfig.ThemeColors.TextPrimary,
                onSurface = BrandConfig.ThemeColors.TextPrimary
            )
            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BrandConfig.ThemeColors.Background
                ) {
                    PlexoNavRoot(onExitApp = { finish() })
                }
            }
        }
    }
}

private object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val MULTI_VIEW = "multi_view"
}

@Composable
private fun PlexoNavRoot(onExitApp: () -> Unit) {
    val navController = rememberNavController()
    val loginViewModel: LoginViewModel = viewModel()
    val homeViewModel: HomeViewModel = viewModel()
    val app = LocalContext.current.applicationContext as TvPlayerApp

    var activeSessionProfile by remember { mutableStateOf<PlaylistProfile?>(null) }
    var activeWorkingDns by remember { mutableStateOf("") }

    NavHost(
        navController = navController,
        startDestination = Routes.LOGIN
    ) {
        composable(Routes.LOGIN) {
            LoginScreen(
                viewModel = loginViewModel,
                onLoginSuccess = { profile, workingDns ->
                    activeSessionProfile = profile
                    activeWorkingDns = workingDns
                    navController.navigate(Routes.HOME) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Routes.HOME) {
            val profile = activeSessionProfile
            if (profile != null) {
                HomeTvScreen(
                    viewModel = homeViewModel,
                    playlistProfile = profile,
                    workingDnsUrl = activeWorkingDns,
                    onOpenMultiView = {
                        homeViewModel.exoPlayerManager.stop()
                        navController.navigate(Routes.MULTI_VIEW) {
                            launchSingleTop = true
                        }
                    },
                    onSwitchPlaylist = {
                        homeViewModel.exoPlayerManager.stop()
                        navController.popBackStack()
                    },
                    onExitApp = onExitApp
                )
            } else {
                LoginScreen(
                    viewModel = loginViewModel,
                    onLoginSuccess = { loggedIn, workingDns ->
                        activeSessionProfile = loggedIn
                        activeWorkingDns = workingDns
                    }
                )
            }
        }

        composable(Routes.MULTI_VIEW) {
            val profile = activeSessionProfile
            if (profile != null) {
                val unlockedCategoryIds by homeViewModel.unlockedCategoryIds.collectAsStateWithLifecycle()
                val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()

                MultiViewScreen(
                    playlistProfile = profile,
                    catalogRepository = app.catalogRepository,
                    parentalControlManager = app.parentalControlManager,
                    unlockedCategoryIds = unlockedCategoryIds,
                    initialChannel = homeUiState.selectedChannel,
                    onExpandFullscreen = { channel ->
                        homeViewModel.selectChannelForFullscreen(channel)
                        navController.popBackStack()
                    },
                    onBackToGuide = {
                        navController.popBackStack()
                    }
                )
            }
        }
    }
}
