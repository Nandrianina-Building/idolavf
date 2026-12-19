package com.idola.game.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.text.KeyboardOptions
import com.idola.game.core.ALPHABET
import com.idola.game.core.Category
import com.idola.game.core.DefaultCategories
import com.idola.game.core.ScoringRules
import com.idola.game.ui.*

/** Formulaire complet de configuration d'une salle (création et modification dans le salon). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfigForm(c: ConfigState, onChange: (ConfigState) -> Unit, allowPassword: Boolean = true) {
    Column(Modifier.fillMaxWidth()) {
        SectionTitle("Salle")
        IdolaCard(Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = c.roomName, onValueChange = { onChange(c.copy(roomName = it.take(30))) },
                label = { Text("Nom de la salle") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Text("Joueurs maximum", style = MaterialTheme.typography.bodyMedium)
            Stepper(c.maxPlayers, { onChange(c.copy(maxPlayers = it)) }, 2, 12)
            if (allowPassword) {
                LabeledSwitch("Protéger par mot de passe", c.usePassword, { onChange(c.copy(usePassword = it)) })
                if (c.usePassword) {
                    var visible by remember { mutableStateOf(false) }
                    OutlinedTextField(
                        value = c.password, onValueChange = { onChange(c.copy(password = it.take(30))) },
                        label = { Text("Mot de passe") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }) {
                                Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Afficher")
                            }
                        },
                    )
                }
            }
        }

        SectionTitle("Catégories")
        CategoryEditor(c.categories) { onChange(c.copy(categories = it)) }

        SectionTitle("Manches")
        IdolaCard(Modifier.fillMaxWidth()) {
            Text("Nombre de manches", style = MaterialTheme.typography.bodyMedium)
            PresetPicker(c.rounds, listOf(5, 10, 15, 20), 1, 26, 1, "") { onChange(c.copy(rounds = it)) }
            LabeledSwitch("Temps illimité", c.unlimited, { onChange(c.copy(unlimited = it)) }, description = "Chaque manche se termine uniquement avec FINI")
            if (!c.unlimited) {
                Text("Durée d'une manche", style = MaterialTheme.typography.bodyMedium)
                PresetPicker(c.timerSeconds, listOf(30, 45, 60, 90, 120), 10, 600, 5, " s") { onChange(c.copy(timerSeconds = it)) }
            }
            LabeledSwitch("Tirage animé de la lettre", c.drawAnimation, { onChange(c.copy(drawAnimation = it)) })
        }

        SectionTitle("Lettres exclues")
        IdolaCard(Modifier.fillMaxWidth()) {
            Text("Touchez une lettre pour l'exclure du tirage.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ALPHABET.forEach { ch ->
                    FilterChip(
                        selected = ch in c.excluded, onClick = { onChange(c.copy(excluded = if (ch in c.excluded) c.excluded - ch else c.excluded + ch)) },
                        label = { Text(ch.toString()) },
                    )
                }
            }
            Text("${26 - c.excluded.size} lettres disponibles", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }

        SectionTitle("Correction et score")
        IdolaCard(Modifier.fillMaxWidth()) {
            Text("Délai de correction", style = MaterialTheme.typography.bodyMedium)
            Stepper(c.reviewTimeoutSeconds, { onChange(c.copy(reviewTimeoutSeconds = it)) }, 20, 600, 10, " s")
            LabeledSwitch("Révéler les auteurs aux résultats", c.revealAuthors, { onChange(c.copy(revealAuthors = it)) },
                description = "Sinon, chacun ne voit que sa propre feuille détaillée")
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            ScoreRow("Réponse validée (OUI)", c.scoring.yes) { onChange(c.copy(scoring = c.scoring.copy(yes = it))) }
            ScoreRow("Réponse refusée (NON)", c.scoring.no) { onChange(c.copy(scoring = c.scoring.copy(no = it))) }
            ScoreRow("Égalité (doublon valide)", c.scoring.tie) { onChange(c.copy(scoring = c.scoring.copy(tie = it))) }
            ScoreRow("Réponse vide", c.scoring.empty) { onChange(c.copy(scoring = c.scoring.copy(empty = it))) }
        }

        val problems = c.toSettings().validate()
        if (problems.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            problems.forEach { Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun ScoreRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Stepper(value, onChange, ScoringRules.MIN_POINTS, ScoringRules.MAX_POINTS, suffix = " pt")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetPicker(value: Int, presets: List<Int>, min: Int, max: Int, step: Int, suffix: String, onChange: (Int) -> Unit) {
    var custom by remember { mutableStateOf(value !in presets) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.forEach { p ->
            FilterChip(selected = !custom && value == p, onClick = { custom = false; onChange(p) }, label = { Text("$p$suffix") })
        }
        FilterChip(selected = custom, onClick = { custom = true }, label = { Text("Perso.") })
    }
    if (custom) Stepper(value, onChange, min, max, step, suffix)
}

// ----------------------------------------------------------------- catégories

@Composable
private fun CategoryEditor(categories: List<Category>, onChange: (List<Category>) -> Unit) {
    var editing by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf(false) }
    IdolaCard(Modifier.fillMaxWidth()) {
        Text(
            "Maintenez la poignée et glissez pour réordonner. ${categories.count { it.enabled }} active(s).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        ReorderableColumn(
            items = categories, keyOf = { it.id },
            onMove = { from, to -> onChange(categories.toMutableList().apply { add(to, removeAt(from)) }) },
        ) { cat, handle, dragging ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            ) {
                Row(Modifier.padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DragHandle, "Déplacer", modifier = handle.padding(10.dp).size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(IconCatalog.get(cat.icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(cat.name, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    IconButton(onClick = { editing = cat }) { Icon(Icons.Rounded.Edit, "Modifier", Modifier.size(20.dp)) }
                    IconButton(onClick = { onChange(categories.filter { it.id != cat.id }) }) { Icon(Icons.Rounded.Delete, "Supprimer", Modifier.size(20.dp)) }
                    Switch(checked = cat.enabled, onCheckedChange = { on -> onChange(categories.map { if (it.id == cat.id) it.copy(enabled = on) else it }) })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { adding = true }, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Ajouter")
            }
            val missing = DefaultCategories.all.filter { d -> categories.none { it.id == d.id } }
            if (missing.isNotEmpty()) {
                TextButton(onClick = { onChange(categories + missing.map { it.copy(enabled = false) }) }) { Text("Restaurer les prédéfinies") }
            }
        }
    }
    if (adding) CategoryDialog(null, { onChange(categories + it); adding = false }, { adding = false }, categories)
    editing?.let { cur ->
        CategoryDialog(cur, { upd -> onChange(categories.map { if (it.id == cur.id) upd else it }); editing = null }, { editing = null }, categories)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryDialog(initial: Category?, onSave: (Category) -> Unit, onDismiss: () -> Unit, existing: List<Category>) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
    var icon by remember { mutableStateOf(initial?.icon ?: "tag") }
    val normalized = com.idola.game.core.TextNormalizer.normalize(name)
    val duplicate = existing.any { it.id != initial?.id && com.idola.game.core.TextNormalizer.normalize(it.name) == normalized }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nouvelle catégorie" else "Modifier la catégorie") },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text("Nom") }, singleLine = true, isError = duplicate,
                    supportingText = { if (duplicate) Text("Cette catégorie existe déjà") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(desc, { desc = it.take(60) }, label = { Text("Description (facultatif)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("Icône", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconCatalog.all.forEach { (key, vec) ->
                        FilledIconToggleButton(checked = key == icon, onCheckedChange = { icon = key }) { Icon(vec, key) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !duplicate, onClick = {
                onSave(Category(initial?.id ?: ConfigState.newCategoryId(), name.trim(), desc.trim(), icon, initial?.enabled ?: true))
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Colonne réordonnable par glisser-déposer (appui long sur la poignée). */
@Composable
fun <T> ReorderableColumn(
    items: List<T>, keyOf: (T) -> Any, onMove: (from: Int, to: Int) -> Unit,
    itemContent: @Composable (item: T, handle: Modifier, dragging: Boolean) -> Unit,
) {
    var draggingKey by remember { mutableStateOf<Any?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)

    Column {
        items.forEach { item ->
            val k = keyOf(item)
            androidx.compose.runtime.key(k) {
                val isDragging = draggingKey == k
                val handle = Modifier.pointerInput(k) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { draggingKey = k; offset = 0f },
                        onDrag = { change, amount ->
                            change.consume()
                            offset += amount.y
                            val index = currentItems.indexOfFirst { keyOf(it) == k }
                            val h = (heights[k] ?: 1).toFloat()
                            if (offset > h / 2 && index < currentItems.lastIndex) {
                                currentOnMove(index, index + 1); offset -= h
                            } else if (offset < -h / 2 && index > 0) {
                                currentOnMove(index, index - 1); offset += h
                            }
                        },
                        onDragEnd = { draggingKey = null; offset = 0f },
                        onDragCancel = { draggingKey = null; offset = 0f },
                    )
                }
                Box(
                    Modifier.onSizeChanged { heights[k] = it.height }
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragging) offset else 0f },
                ) { itemContent(item, handle, isDragging) }
            }
        }
    }
}
