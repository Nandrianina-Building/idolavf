package com.idola.game.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idola.game.ui.*

@Composable
fun HomeScreen(
    onCreate: () -> Unit, onJoin: () -> Unit, onSettings: () -> Unit, onHistory: () -> Unit,
    onResumed: () -> Unit, onAbout: () -> Unit = {}, vm: HomeViewModel = hiltViewModel(),
) {
    val prefs by vm.prefsState.collectAsStateWithLifecycle()
    val resume by vm.resumable.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var editProfile by remember { mutableStateOf(false) }
    val hasName = prefs.nickname.isNotBlank()

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onAbout) { Icon(Icons.Rounded.Info, "À propos") }
            IconButton(onClick = onHistory) { Icon(Icons.Rounded.History, "Historique") }
            IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Paramètres") }
        }
        Spacer(Modifier.height(8.dp))
        IdolaLogo()
        Text(
            "Le petit bac entre amis, sans Internet.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )

        IdolaCard(onClick = { editProfile = true }, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(prefs.avatar, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (hasName) prefs.nickname else "Choisissez un pseudonyme", style = MaterialTheme.typography.titleMedium)
                    Text("Appuyez pour modifier votre profil", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        resume?.let { opt ->
            Spacer(Modifier.height(16.dp))
            IdolaCard(modifier = Modifier.fillMaxWidth()) {
                Text("Partie en cours", style = MaterialTheme.typography.titleMedium)
                val label = when (opt) {
                    is ResumeOption.Hosted -> "${opt.roomName} · manche ${opt.round}/${opt.totalRounds} (vous êtes l'hôte)"
                    is ResumeOption.Joined -> "Salle ${opt.roomCode}"
                }
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Reprendre", { vm.resume(opt, onResumed) }, Modifier.weight(1f), icon = Icons.Rounded.PlayArrow, loading = busy)
                    SecondaryButton("Oublier", { vm.forgetResume() }, Modifier.weight(1f))
                }
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
        }

        Spacer(Modifier.height(24.dp))
        PrimaryButton("Créer une salle", onCreate, enabled = hasName, icon = Icons.Rounded.Add)
        Spacer(Modifier.height(12.dp))
        SecondaryButton("Rejoindre une salle", onJoin, enabled = hasName, icon = Icons.Rounded.Wifi)
        if (!hasName) {
            Text(
                "Renseignez d'abord un pseudonyme.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    if (editProfile) ProfileDialog(prefs.nickname, prefs.avatar, { n, a -> vm.setNickname(n); vm.setAvatar(a); editProfile = false }, { editProfile = false })
}

@Composable
fun ProfileDialog(nickname: String, avatar: Int, onSave: (String, Int) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(nickname) }
    var av by remember { mutableIntStateOf(avatar) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Votre profil") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(20) }, label = { Text("Pseudonyme") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Text("Avatar", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.height(170.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Avatars.items.indices.toList()) { i ->
                        Box(
                            Modifier.clickable { av = i }.padding(2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Avatar(i, 52.dp)
                            if (i == av) Icon(Icons.Rounded.CheckCircle, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim(), av) }, enabled = name.isNotBlank()) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
