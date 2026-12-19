package com.idola.game.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.idola.game.ui.screens.*
import com.idola.game.ui.theme.IdolaTheme
import androidx.compose.foundation.background

@Composable
fun IdolaApp() {
    val settingsVm: SettingsViewModel = hiltViewModel()
    val prefs by settingsVm.state.collectAsStateWithLifecycle()
    IdolaTheme(dark = prefs.darkTheme, textScale = prefs.textScale) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            var splash by rememberSaveable { mutableStateOf(true) }
            val nav = rememberNavController()
            val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> androidx.compose.animation.EnterTransition =
                { slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260)) }
            val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> androidx.compose.animation.ExitTransition =
                { slideOutHorizontally(tween(200)) { -it / 8 } + fadeOut(tween(200)) }
            NavHost(
                nav, startDestination = "home",
                enterTransition = enter, exitTransition = exit, popEnterTransition = enter, popExitTransition = exit,
            ) {
                composable("home") {
                    HomeScreen(
                        onCreate = { nav.navigate("create") }, onJoin = { nav.navigate("join") },
                        onSettings = { nav.navigate("settings") }, onHistory = { nav.navigate("history") },
                        onResumed = { nav.navigate("room") }, onAbout = { nav.navigate("about") },
                    )
                }
                composable("create") {
                    CreateRoomScreen(onBack = { nav.popBackStack() }, onCreated = { nav.navigate("room") { popUpTo("home") } })
                }
                composable("join") {
                    JoinScreen(onBack = { nav.popBackStack() }, onJoined = { nav.navigate("room") { popUpTo("home") } })
                }
                composable("room") {
                    RoomScreen(onExit = { nav.navigate("home") { popUpTo("home") { inclusive = true } } })
                }
                composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
                composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
                composable("history") { HistoryScreen(onBack = { nav.popBackStack() }) }
            }
            AnimatedVisibility(visible = splash, exit = fadeOut(tween(450))) {
                SplashScreen(onDone = { splash = false })
            }
        }
    }
}
