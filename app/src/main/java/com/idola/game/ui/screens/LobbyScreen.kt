package com.idola.game.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.idola.game.core.GameView
import com.idola.game.data.HostInfo
import com.idola.game.ui.*
import com.idola.game.ui.theme.IdolaColors

private fun qrBitmap(text: String, size: Int = 512): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { i -> if (matrix.get(i % size, i / size)) AColor.BLACK else AColor.WHITE }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

@Composable
fun LobbyScreen(view: GameView, hostInfo: HostInfo?, vm: RoomViewModel, onLeave: () -> Unit) {
    val me = view.players.firstOrNull { it.id == view.me }
    val isHost = me?.isHost == true
    var editSettings by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val connected = view.players.filter { it.connected }
    val canStart = connected.size >= 2 && connected.all { it.isHost || it.ready }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ScreenHeader(view.settings.roomName, onLeave, actions = {
            if (view.settings.passwordProtected) Icon(Icons.Rounded.Lock, "Protégée", Modifier.padding(end = 12.dp))
        })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            IdolaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Code de la salle", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(view.roomCode, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                        if (isHost && hostInfo != null) {
                            hostInfo.ips.firstOrNull()?.let { Text("${it}:${hostInfo.port}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    IconButton(onClick = { clipboard.setText(AnnotatedString(view.roomCode)) }) { Icon(Icons.Rounded.ContentCopy, "Copier le code") }
                }
                if (isHost) {
                    val link = hostInfo?.joinLink
                    Spacer(Modifier.height(12.dp))
                    if (link != null) {
                        val bmp = remember(link) { qrBitmap(link) }
                        Image(
                            bmp.asImageBitmap(), "QR code de la salle",
                            Modifier.size(200.dp).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(16.dp)).background(Color.White),
                        )
                        Text("Les joueurs peuvent scanner ce code ou saisir le code ci-dessus.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("Aucun réseau Wi-Fi détecté : activez le Wi-Fi ou le point d'accès mobile.", color = IdolaColors.extra.warning)
                    }
                }
            }

            SectionTitle("Joueurs · ${view.players.size}/${view.settings.maxPlayers}")
            view.players.forEach { p ->
                IdolaCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.avatar, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name + if (p.id == view.me) " (vous)" else "", style = MaterialTheme.typography.titleMedium)
                            if (p.isHost) Text("Hôte", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        when {
                            !p.connected -> StatusChip("Déconnecté", MaterialTheme.colorScheme.error)
                            p.ready -> StatusChip("Prêt", IdolaColors.extra.success)
                            else -> StatusChip("En attente", IdolaColors.extra.warning)
                        }
                        if (isHost && !p.isHost) {
                            IconButton(onClick = { vm.kick(p.id) }) { Icon(Icons.Rounded.PersonRemove, "Expulser ${p.name}") }
                        }
                    }
                }
            }

            if (isHost && view.players.size < view.settings.maxPlayers) {
                OutlinedButton(onClick = vm::addBot, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Face, null); Spacer(Modifier.width(8.dp)); Text("Ajouter un joueur virtuel (test)")
                }
            }

            SectionTitle("Paramètres")
            IdolaCard(Modifier.fillMaxWidth()) {
                val s = view.settings
                Text("${s.rounds} manches · ${if (s.unlimited) "temps illimité" else "${s.timerSeconds} s"}", style = MaterialTheme.typography.bodyLarge)
                Text("${s.activeCategories.size} catégories : ${s.activeCategories.joinToString(", ") { it.name }}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Barème : ${s.scoring.yes} / ${s.scoring.tie} / ${s.scoring.no} pt", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isHost) {
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Modifier les paramètres", { editSettings = true }, icon = Icons.Rounded.Tune)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.padding(20.dp)) {
            if (isHost) {
                PrimaryButton("Démarrer la partie", vm::startGame, enabled = canStart, icon = Icons.Rounded.PlayArrow)
                if (!canStart) {
                    Text(
                        if (connected.size < 2) "Il faut au moins 2 joueurs connectés." else "Tous les joueurs doivent être prêts.",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val ready = me?.ready == true
                PrimaryButton(if (ready) "Je ne suis plus prêt" else "Je suis prêt", { vm.setReady(!ready) }, icon = if (ready) Icons.Rounded.Close else Icons.Rounded.Check)
            }
        }
    }

    if (editSettings) {
        var cfg by remember { mutableStateOf(ConfigState.from(view.settings)) }
        Dialog(onDismissRequest = { editSettings = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                    ScreenHeader("Paramètres de la salle", { editSettings = false })
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                        ConfigForm(cfg, { cfg = it }, allowPassword = false)
                        Spacer(Modifier.height(16.dp))
                    }
                    Column(Modifier.padding(20.dp)) {
                        PrimaryButton("Appliquer", { vm.updateSettings(cfg.toSettings()); editSettings = false }, enabled = cfg.toSettings().validate().isEmpty())
                    }
                }
            }
        }
    }
}
