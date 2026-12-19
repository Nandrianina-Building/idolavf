package com.idola.game.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idola.game.ui.*

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var profile by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ScreenHeader("Paramètres", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionTitle("Profil")
            IdolaCard(onClick = { profile = true }, modifier = Modifier.fillMaxWidth()) {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Avatar(s.avatar, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(s.nickname.ifBlank { "Aucun pseudonyme" }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.Rounded.Edit, null)
                }
            }
            SectionTitle("Affichage")
            IdolaCard(Modifier.fillMaxWidth()) {
                LabeledSwitch("Thème sombre", s.darkTheme, vm::dark)
                LabeledSwitch("Animations", s.animations, vm::animations, description = "Tirage animé de la lettre")
                Text("Taille du texte : ${(s.textScale * 100).toInt()} %", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                Slider(value = s.textScale, onValueChange = vm::textScale, valueRange = 0.85f..1.4f)
                Text("Langue : Français (seule langue disponible pour le moment)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionTitle("Sons et vibrations")
            IdolaCard(Modifier.fillMaxWidth()) {
                LabeledSwitch("Effets sonores", s.sound, vm::sound)
                Text("Volume", style = MaterialTheme.typography.bodyLarge)
                Slider(value = s.volume, onValueChange = vm::volume, enabled = s.sound)
                LabeledSwitch("Vibrations", s.vibration, vm::vibration)
            }
            SectionTitle("Confidentialité")
            Text(
                "Idôla fonctionne uniquement sur votre réseau local. Aucun compte, aucune publicité, aucune donnée envoyée sur Internet.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(32.dp))
        }
    }
    if (profile) ProfileDialog(s.nickname, s.avatar, { n, a -> vm.nickname(n); vm.avatar(a); profile = false }, { profile = false })
}

@Composable
fun HistoryScreen(onBack: () -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val fmt = remember { java.text.SimpleDateFormat("d MMM yyyy · HH:mm", java.util.Locale.FRANCE) }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ScreenHeader("Historique", onBack, actions = {
            if (items.isNotEmpty()) IconButton(onClick = vm::clear) { Icon(Icons.Rounded.Delete, "Effacer") }
        })
        if (items.isEmpty()) {
            EmptyState(Icons.Rounded.History, "Aucune partie terminée", "Les résultats des parties que vous hébergez apparaîtront ici.")
        } else {
            LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.id }) { h ->
                    IdolaCard(Modifier.fillMaxWidth()) {
                        Text(h.roomName, style = MaterialTheme.typography.titleMedium)
                        Text("${fmt.format(java.util.Date(h.finishedAt))} · ${h.rounds} manches", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        h.rows.forEach { r ->
                            androidx.compose.foundation.layout.Row(Modifier.padding(vertical = 3.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text("${r.position}.", Modifier.width(28.dp), style = MaterialTheme.typography.labelLarge)
                                Avatar(r.avatar, 28.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(r.name, Modifier.weight(1f))
                                Text("${r.total} pts", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}
