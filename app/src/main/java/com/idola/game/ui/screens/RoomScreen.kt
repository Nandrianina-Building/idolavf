package com.idola.game.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idola.game.core.Phase
import com.idola.game.net.ConnStatus
import com.idola.game.ui.*

@Composable
fun RoomScreen(onExit: () -> Unit, vm: RoomViewModel = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val hostInfo by vm.hostInfo.collectAsStateWithLifecycle()
    val remaining by vm.remainingMs.collectAsStateWithLifecycle()
    val prefs by vm.prefsState.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmEnd by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    val screen = LocalView.current
    DisposableEffect(Unit) {
        screen.keepScreenOn = true
        onDispose { screen.keepScreenOn = false }
    }
    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }
    BackHandler { confirmLeave = true }

    val leave = { vm.leave(); onExit() }
    val view = st.view

    Box(Modifier.fillMaxSize()) {
        when {
            st.status == ConnStatus.KICKED -> TerminalMessage("Vous avez été expulsé de la salle.") { vm.acknowledgeTerminal(); onExit() }
            st.status == ConnStatus.FAILED -> TerminalMessage(st.error ?: "Connexion impossible.") { vm.acknowledgeTerminal(); onExit() }
            view == null -> CenteredLoader("Connexion à la salle…")
            else -> {
                val amHost = view.players.firstOrNull { it.id == view.me }?.isHost == true
                val onEnd: (() -> Unit)? = if (amHost) ({ confirmEnd = true }) else null
                AnimatedContent(view.phase, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "phase") { phase ->
                    when (phase) {
                        Phase.LOBBY -> LobbyScreen(view, hostInfo, vm) { confirmLeave = true }
                        Phase.DRAWING -> DrawingScreen(view, prefs.animations)
                        Phase.PLAYING -> PlayingScreen(view, vm, remaining, onEnd)
                        Phase.REVIEWING -> ReviewScreen(view, vm, remaining, onEnd)
                        Phase.ROUND_RESULTS -> ResultsScreen(view, vm, onEnd)
                        Phase.FINISHED -> FinalScreen(view, leave)
                    }
                }
                val isHost = view.players.firstOrNull { it.id == view.me }?.isHost == true
                Column(Modifier.align(Alignment.TopCenter).statusBarsPadding()) {
                    if (st.status == ConnStatus.RECONNECTING) {
                        Banner("Connexion perdue — reconnexion en cours…", MaterialTheme.colorScheme.error, loading = true)
                    }
                    if (view.suspended) {
                        Banner(
                            if (isHost) "Partie restaurée : les joueurs se reconnectent. Reprenez quand tout le monde est là."
                            else "Partie suspendue : en attente de l'hôte.",
                            MaterialTheme.colorScheme.primary,
                            action = if (isHost) "Reprendre" to { vm.resumeGame() } else null,
                        )
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("Terminer la partie ?") },
            text = { Text("La partie s'arrête pour tout le monde et le classement final est affiché. Une manche en cours ne sera pas comptée.") },
            confirmButton = { TextButton(onClick = { confirmEnd = false; vm.endGame() }) { Text("Terminer", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("Continuer à jouer") } },
        )
    }

    if (confirmLeave) {
        val isHost = view?.players?.firstOrNull { it.id == view.me }?.isHost == true
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(if (isHost) "Fermer la salle ?" else "Quitter la salle ?") },
            text = {
                Text(
                    if (isHost) "Les autres joueurs seront déconnectés. Vous pourrez reprendre la partie depuis l'accueil."
                    else "Vous pourrez la rejoindre à nouveau tant que la partie n'est pas terminée.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmLeave = false; leave() }) { Text(if (isHost) "Fermer" else "Quitter") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Rester") } },
        )
    }
}

@Composable
private fun Banner(text: String, color: androidx.compose.ui.graphics.Color, loading: Boolean = false, action: Pair<String, () -> Unit>? = null) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = MaterialTheme.shapes.medium, color = color, tonalElevation = 4.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (loading) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = androidx.compose.ui.graphics.Color.White); Spacer(Modifier.width(10.dp)) }
            Text(text, Modifier.weight(1f), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.bodyMedium)
            if (action != null) TextButton(onClick = action.second) { Text(action.first, color = androidx.compose.ui.graphics.Color.White) }
        }
    }
}

@Composable
private fun TerminalMessage(message: String, onOk: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.WifiOff, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Retour à l'accueil", onOk)
    }
}
