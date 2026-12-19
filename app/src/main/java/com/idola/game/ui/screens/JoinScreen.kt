package com.idola.game.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idola.game.net.ConnStatus
import com.idola.game.ui.*
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

@Composable
fun JoinScreen(onBack: () -> Unit, onJoined: () -> Unit, vm: JoinViewModel = hiltViewModel()) {
    val form by vm.form.collectAsStateWithLifecycle()
    val rooms by vm.rooms.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val cs by vm.clientState.collectAsStateWithLifecycle()
    var advanced by remember { mutableStateOf(false) }

    LaunchedEffect(cs.status) { if (cs.status == ConnStatus.CONNECTED) onJoined() }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val text = result.contents
        if (text != null && vm.scanned(text)) vm.join()
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        ScreenHeader("Rejoindre une salle", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SecondaryButton("Scanner le QR code de l'hôte", {
                scanner.launch(
                    ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Visez le QR code de la salle")
                        .setBeepEnabled(false).setOrientationLocked(false),
                )
            }, icon = Icons.Rounded.QrCodeScanner)

            SectionTitle("Salles détectées")
            if (searching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Recherche sur le réseau local…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (rooms.isEmpty()) {
                Text(
                    "Aucune salle détectée. Vérifiez que vous êtes sur le même Wi-Fi que l'hôte, puis relancez la recherche ou saisissez le code.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            rooms.forEach { r ->
                Spacer(Modifier.height(8.dp))
                IdolaCard(onClick = { vm.pick(r) }, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text("Code ${r.code} · ${r.players}/${r.maxPlayers} joueurs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (r.passwordProtected) Icon(Icons.Rounded.Lock, "Protégée", Modifier.size(18.dp))
                        if (!r.open) StatusChip("Fermée", MaterialTheme.colorScheme.error, Modifier.padding(start = 8.dp))
                    }
                }
            }
            TextButton(onClick = vm::search, enabled = !searching) {
                Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Relancer la recherche")
            }

            SectionTitle("Connexion manuelle")
            OutlinedTextField(
                value = form.code, onValueChange = { vm.update(form.copy(code = it)) },
                label = { Text("Code de la salle") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = form.password, onValueChange = { vm.update(form.copy(password = it)) },
                label = { Text("Mot de passe (si la salle est protégée)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Masquer l'adresse de l'hôte" else "Saisir l'adresse de l'hôte") }
            if (advanced) {
                OutlinedTextField(
                    value = form.ip, onValueChange = { vm.update(form.copy(ip = it.trim())) },
                    label = { Text("Adresse IP de l'hôte (ex. 192.168.1.20)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(8.dp))
                Text("Port : ${form.port}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.padding(20.dp)) {
            PrimaryButton("Rejoindre", vm::join, enabled = form.code.length >= 4, loading = busy, icon = Icons.AutoMirrored.Rounded.Login)
        }
    }
}
