package com.idola.game.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.idola.game.BuildConfig
import com.idola.game.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class Release(val version: String, val date: String, val changes: List<String>)

/** Journal des changements : ajoutez une entrée en tête à chaque nouvelle version. */
private val changelog = listOf(
    Release(
        "1.1.0", "18 décembre 2026",
        listOf(
            "Écran de démarrage animé",
            "Page À propos avec le concept et le journal des changements",
            "L'hôte peut mettre fin à la partie à tout moment (le classement final est alors affiché)",
        ),
    ),
    Release(
        "1.0.0", "Version initiale",
        listOf(
            "Parties de petit bac en réseau local, sans Internet",
            "Salle protégeable par mot de passe, QR code, découverte automatique",
            "Correction anonyme par les autres joueurs, gestion des litiges et des doublons",
            "Catégories, barème, durée et lettres exclues personnalisables",
            "Reconnexion automatique et reprise d'une partie sauvegardée",
        ),
    ),
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val buildDate = remember {
        runCatching {
            LocalDate.parse(BuildConfig.BUILD_DATE).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRANCE))
        }.getOrDefault(BuildConfig.BUILD_DATE)
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        ScreenHeader("À propos", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            IdolaCard(Modifier.fillMaxWidth()) {
                IdolaLogo(40.dp)
                Spacer(Modifier.height(12.dp))
                InfoRow(Icons.Rounded.Tag, "Version", BuildConfig.VERSION_NAME)
                InfoRow(Icons.Rounded.CalendarMonth, "Compilée le", buildDate)
                InfoRow(Icons.Rounded.Code, "Développée par", "Nandrianina")
            }

            SectionTitle("Le concept")
            IdolaCard(Modifier.fillMaxWidth()) {
                Text(
                    "Idôla est un petit bac multijoueur qui se joue entre amis, sur le même Wi-Fi ou via le point d'accès " +
                        "d'un téléphone, sans aucune connexion Internet, sans compte et sans publicité.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Une lettre est tirée au sort, chacun remplit ses catégories le plus vite possible, puis les autres " +
                        "joueurs corrigent les feuilles de façon anonyme. L'égalité sauve les doublons, un litige est départagé " +
                        "par un troisième joueur.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionTitle("Comment jouer")
            IdolaCard(Modifier.fillMaxWidth()) {
                listOf(
                    "L'hôte crée la salle et règle les catégories, le temps et le barème.",
                    "Les joueurs la rejoignent par QR code, détection automatique ou code de salle.",
                    "Chacun remplit ses réponses ; le premier qui appuie sur FINI arrête la manche pour tous.",
                    "Les feuilles sont corrigées par les autres joueurs : Oui, Non ou Égalité.",
                    "Les points s'ajoutent manche après manche jusqu'au classement final.",
                ).forEachIndexed { i, step ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text("${i + 1}.", Modifier.width(24.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(step, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            SectionTitle("Journal des changements")
            changelog.forEach { r ->
                IdolaCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Version ${r.version}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusChip(r.date, MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(6.dp))
                    r.changes.forEach { c ->
                        Row(Modifier.padding(vertical = 2.dp)) {
                            Text("•", Modifier.width(16.dp), color = MaterialTheme.colorScheme.primary)
                            Text(c, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            SectionTitle("Confidentialité")
            Text(
                "Tout reste sur votre réseau local : aucune donnée n'est envoyée sur Internet.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
