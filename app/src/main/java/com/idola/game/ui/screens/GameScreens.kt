package com.idola.game.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.idola.game.core.*
import com.idola.game.ui.*
import com.idola.game.ui.theme.IdolaColors
import kotlinx.coroutines.delay

@Composable
fun LetterBadge(letter: String, size: Dp = 72.dp) {
    Box(
        Modifier.size(size).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.displayMedium.copy(fontSize = (size.value * 0.6f).sp, lineHeight = (size.value * 0.7f).sp))
    }
}

private fun catName(view: GameView, id: String) = view.settings.categories.firstOrNull { it.id == id }

// ------------------------------------------------------------------- tirage

@Composable
fun DrawingScreen(view: GameView, animate: Boolean) {
    val target = view.letter ?: "?"
    var shown by remember(view.round) { mutableStateOf(if (animate) "?" else target) }
    var settled by remember(view.round) { mutableStateOf(!animate) }
    LaunchedEffect(view.round, animate) {
        if (animate) {
            repeat(28) { shown = ALPHABET.random().toString(); delay(70) }
            shown = target
            settled = true
        }
    }
    val scale by animateFloatAsState(if (settled) 1f else 0.85f, spring(Spring.DampingRatioMediumBouncy), label = "letter")
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Manche ${view.round} / ${view.totalRounds}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Box(Modifier.scale(scale)) { LetterBadge(shown, 200.dp) }
        Spacer(Modifier.height(24.dp))
        Text(if (settled) "C'est parti !" else "Tirage de la lettre…", style = MaterialTheme.typography.headlineSmall)
    }
}

// ------------------------------------------------------------------- saisie

@Composable
fun PlayingScreen(view: GameView, vm: RoomViewModel, remaining: Long?, onEnd: (() -> Unit)? = null) {
    val answers by vm.answers.collectAsState()
    val cats = view.settings.activeCategories
    val letter = view.letter.orEmpty()
    val filled = cats.count { answers[it.id].orEmpty().isNotBlank() }
    val total = view.settings.timerSeconds * 1000L
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LetterBadge(letter, 64.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Manche ${view.round} / ${view.totalRounds}", style = MaterialTheme.typography.titleMedium)
                Text("$filled / ${cats.size} remplies", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val urgent = remaining != null && remaining <= 10_000
            Text(
                if (remaining == null) "∞" else formatTime(remaining),
                style = MaterialTheme.typography.headlineMedium,
                color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (remaining != null && !view.settings.unlimited) {
            LinearProgressIndicator(
                progress = { (remaining.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(6.dp),
                color = if (remaining <= 10_000) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            cats.forEachIndexed { i, c ->
                val text = answers[c.id].orEmpty()
                val wrong = text.isNotBlank() && !TextNormalizer.startsWithLetter(text, letter)
                OutlinedTextField(
                    value = text, onValueChange = { vm.setAnswer(c.id, it) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(c.name) },
                    leadingIcon = { Icon(IconCatalog.get(c.icon), null) },
                    supportingText = {
                        when {
                            wrong -> Text("Ne commence pas par $letter", color = IdolaColors.extra.warning)
                            c.description.isNotBlank() -> Text(c.description)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = if (i == cats.lastIndex) ImeAction.Done else ImeAction.Next,
                    ),
                )
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryButton("FINI !", vm::finish, icon = Icons.Rounded.Flag)
            Text("Appuyer sur FINI termine la manche pour tout le monde.", Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (onEnd != null) EndGameLink(onEnd)
        }
    }
}

@Composable
fun EndGameLink(onEnd: () -> Unit) {
    TextButton(onClick = onEnd, Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.StopCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(6.dp))
        Text("Terminer la partie", color = MaterialTheme.colorScheme.error)
    }
}

// --------------------------------------------------------------- correction

@Composable
fun ReviewScreen(view: GameView, vm: RoomViewModel, remaining: Long?, onEnd: (() -> Unit)? = null) {
    val decisions by vm.decisions.collectAsState()
    val tasks = view.reviewTasks
    val current = tasks.firstOrNull { !it.submitted }
    if (current == null) {
        WaitingReview(view, remaining, tasks.size, onEnd)
        return
    }
    val mine = decisions[current.sheetId].orEmpty()
    val index = tasks.indexOf(current) + 1
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LetterBadge(view.letter.orEmpty(), 56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (current.stage == 2) "Départage d'un litige" else "Correction · feuille $index/${tasks.size}", style = MaterialTheme.typography.titleMedium)
                Text("Auteur masqué · ${mine.size}/${current.items.size} évaluées", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (remaining != null) Text(formatTime(remaining), style = MaterialTheme.typography.titleLarge)
        }
        view.finishedBy?.let {
            Text("$it a terminé la manche.", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            current.items.forEach { item ->
                val cat = catName(view, item.categoryId)
                IdolaCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(IconCatalog.get(cat?.icon ?: "tag"), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(cat?.name.orEmpty(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(item.text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.headlineSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (item.duplicateCount > 0) StatusChip("Identique à ${item.duplicateCount} autre(s)", IdolaColors.extra.warning)
                        if (item.wrongLetter) StatusChip("Ne commence pas par ${view.letter}", MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Decision.YES, Decision.TIE, Decision.NO).forEach { d ->
                            DecisionButton(decisionLabel(d).uppercase(), mine[item.categoryId] == d, decisionColor(d), Modifier.weight(1f)) {
                                vm.decide(current.sheetId, item.categoryId, d)
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryButton("Valider cette feuille", { vm.submit(current.sheetId) }, enabled = mine.size == current.items.size, icon = Icons.Rounded.Check)
            if (onEnd != null) EndGameLink(onEnd)
        }
    }
}

@Composable
private fun DecisionButton(label: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
        color = if (selected) color else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.Black.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun WaitingReview(view: GameView, remaining: Long?, myTasks: Int, onEnd: (() -> Unit)?) {
    val p = view.reviewProgress
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Spacer(Modifier.height(20.dp))
        Text(if (myTasks == 0) "Vous n'avez aucune feuille à corriger" else "Vos corrections sont envoyées", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("En attente des autres correcteurs…", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        if (p != null && p.total > 0) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(progress = { p.submitted.toFloat() / p.total }, Modifier.fillMaxWidth(0.7f).height(6.dp))
            Text("${p.submitted} / ${p.total} feuilles corrigées", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
        }
        if (remaining != null) Text("Temps restant : ${formatTime(remaining)}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onEnd != null) { Spacer(Modifier.height(24.dp)); EndGameLink(onEnd) }
    }
}

// ----------------------------------------------------------------- résultats

@Composable
fun ResultsScreen(view: GameView, vm: RoomViewModel, onEnd: (() -> Unit)? = null) {
    val result = view.result ?: return
    val isHost = view.players.firstOrNull { it.id == view.me }?.isHost == true
    val last = view.round >= view.totalRounds
    var expanded by remember(view.round) { mutableStateOf<String?>(view.me) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LetterBadge(result.letter, 56.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Résultats · manche ${result.round}/${view.totalRounds}", style = MaterialTheme.typography.titleLarge)
                Text("Classement général", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            view.standings.forEach { row ->
                val detail = result.players.firstOrNull { it.playerId == row.playerId }
                IdolaCard(Modifier.fillMaxWidth(), onClick = { expanded = if (expanded == row.playerId) null else row.playerId }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${row.position}", Modifier.width(30.dp), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                        Avatar(row.avatar, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(row.name + if (row.playerId == view.me) " (vous)" else "", style = MaterialTheme.typography.titleMedium)
                            Text("+${row.roundPoints} pt cette manche", style = MaterialTheme.typography.bodySmall, color = IdolaColors.extra.success)
                        }
                        when {
                            row.delta > 0 -> Icon(Icons.Rounded.TrendingUp, "Progression", tint = IdolaColors.extra.success)
                            row.delta < 0 -> Icon(Icons.Rounded.TrendingDown, "Recul", tint = MaterialTheme.colorScheme.error)
                            else -> Icon(Icons.Rounded.Remove, "Stable", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("${row.total}", style = MaterialTheme.typography.headlineSmall)
                    }
                    if (expanded == row.playerId) {
                        Spacer(Modifier.height(10.dp))
                        val lines = detail?.lines
                        if (lines == null) {
                            Text("Le détail des autres feuilles est masqué par l'hôte.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else lines.forEach { l -> ResultLine(view, l) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (isHost) {
                PrimaryButton(if (last) "Voir le classement final" else "Manche suivante", vm::nextRound, icon = Icons.Rounded.PlayArrow)
                if (!last && onEnd != null) EndGameLink(onEnd)
            } else Text("En attente de l'hôte…", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ResultLine(view: GameView, l: AnswerLine) {
    val cat = catName(view, l.categoryId)
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(cat?.name.orEmpty(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(l.text.ifBlank { "—" }, style = MaterialTheme.typography.bodyLarge)
            }
            StatusChip(decisionLabel(l.decision), decisionColor(l.decision))
            Text("${if (l.points > 0) "+" else ""}${l.points}", Modifier.width(36.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
        }
        if (l.duplicate || l.disputed) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                if (l.duplicate) StatusChip("Doublon", IdolaColors.extra.warning)
                if (l.disputed) StatusChip("Litige", MaterialTheme.colorScheme.primary)
            }
        }
    }
}

// ------------------------------------------------------------ classement final

@Composable
fun FinalScreen(view: GameView, onLeave: () -> Unit) {
    val top = view.standings.take(3)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.EmojiEvents, null, Modifier.size(56.dp), tint = IdolaColors.extra.warning)
            Text("Classement final", style = MaterialTheme.typography.headlineMedium)
            Text("${view.result?.round ?: 0} manche(s) comptabilisée(s)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                val order = listOfNotNull(top.getOrNull(1), top.getOrNull(0), top.getOrNull(2))
                order.forEach { p ->
                    val h = when (p.position) { 1 -> 150.dp; 2 -> 115.dp; else -> 90.dp }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(p.avatar, 52.dp)
                        Text(p.name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text("${p.total} pt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            Modifier.padding(top = 6.dp).fillMaxWidth().height(h).background(
                                if (p.position == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                            ),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Text("${p.position}", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.displayMedium,
                                color = if (p.position == 1) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            view.standings.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.position}.", Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium)
                    Avatar(r.avatar, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(r.name + if (r.playerId == view.me) " (vous)" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("${r.total} pt", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Column(Modifier.padding(20.dp)) { PrimaryButton("Quitter la salle", onLeave, icon = Icons.Rounded.Home) }
    }
}
