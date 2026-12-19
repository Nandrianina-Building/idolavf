package com.idola.game.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.idola.game.ui.theme.IdolaColors

/** Icônes vectorielles Material Symbols associées aux catégories (aucun emoji). */
object IconCatalog {
    val all: Map<String, ImageVector> = linkedMapOf(
        "user" to Icons.Rounded.Person, "badge" to Icons.Rounded.Badge, "globe" to Icons.Rounded.Public,
        "city" to Icons.Rounded.LocationCity, "paw" to Icons.Rounded.Pets, "fruit" to Icons.Rounded.Spa,
        "veg" to Icons.Rounded.Eco, "work" to Icons.Rounded.Work, "box" to Icons.Rounded.Inventory2,
        "tag" to Icons.Rounded.Sell, "food" to Icons.Rounded.Restaurant, "sport" to Icons.Rounded.SportsSoccer,
        "star" to Icons.Rounded.Star, "film" to Icons.Rounded.Movie, "tv" to Icons.Rounded.Tv,
        "shirt" to Icons.Rounded.Checkroom, "car" to Icons.Rounded.DirectionsCar, "body" to Icons.Rounded.Accessibility,
        "music" to Icons.Rounded.MusicNote, "sparkles" to Icons.Rounded.AutoAwesome, "book" to Icons.Rounded.MenuBook,
        "idea" to Icons.Rounded.Lightbulb, "flower" to Icons.Rounded.LocalFlorist, "face" to Icons.Rounded.Face,
    )

    fun get(key: String): ImageVector = all[key] ?: Icons.Rounded.Sell
}

object Avatars {
    val items: List<Pair<Color, ImageVector>> = listOf(
        Color(0xFF9875E9) to Icons.Rounded.Face, Color(0xFFEC4899) to Icons.Rounded.Pets,
        Color(0xFF3B82F6) to Icons.Rounded.Bolt, Color(0xFF14B8A6) to Icons.Rounded.LocalFlorist,
        Color(0xFFF59E0B) to Icons.Rounded.Star, Color(0xFFEF4444) to Icons.Rounded.MusicNote,
        Color(0xFF22C55E) to Icons.Rounded.SportsEsports, Color(0xFF6366F1) to Icons.Rounded.Lightbulb,
        Color(0xFFF97316) to Icons.Rounded.WbSunny, Color(0xFF06B6D4) to Icons.Rounded.Public,
        Color(0xFFA855F7) to Icons.Rounded.Cake, Color(0xFF84CC16) to Icons.Rounded.EmojiEvents,
    )
}

@Composable
fun Avatar(index: Int, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val (color, icon) = Avatars.items[index.mod(Avatars.items.size)]
    Box(
        modifier.size(size).clip(CircleShape)
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.6f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
fun IdolaMark(size: Dp = 44.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFB79CF5), Color(0xFF7C5AD8))),
            cornerRadius = CornerRadius(s * 0.3f),
        )
        drawRoundRect(
            color = Color(0xFF11111B), topLeft = Offset(s * 0.42f, s * 0.38f),
            size = Size(s * 0.16f, s * 0.40f), cornerRadius = CornerRadius(s * 0.04f),
        )
        drawCircle(Color.White, radius = s * 0.07f, center = Offset(s * 0.5f, s * 0.24f))
    }
}

@Composable
fun IdolaLogo(markSize: Dp = 48.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IdolaMark(markSize)
        Text(
            buildAnnotatedString {
                append("Id")
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("ô") }
                append("la")
            },
            style = MaterialTheme.typography.displayMedium,
        )
    }
}

@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, icon: ImageVector? = null, loading: Boolean = false,
) {
    Button(
        onClick = onClick, enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        else {
            if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun IdolaCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val color = MaterialTheme.colorScheme.surfaceContainer
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(16.dp), content = content)
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
        } else Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(top = 20.dp, bottom = 8.dp, start = 4.dp),
    )
}

@Composable
fun StatusChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = color, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun CenteredLoader(message: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, step: Int = 1, suffix: String = "", modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onChange((value - step).coerceAtLeast(min)) }, enabled = value > min) {
            Icon(Icons.Rounded.Remove, "Diminuer")
        }
        Text("$value$suffix", Modifier.widthIn(min = 64.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        FilledTonalIconButton(onClick = { onChange((value + step).coerceAtMost(max)) }, enabled = value < max) {
            Icon(Icons.Rounded.Add, "Augmenter")
        }
    }
}

@Composable
fun decisionColor(d: com.idola.game.core.Decision?): Color = when (d) {
    com.idola.game.core.Decision.YES -> IdolaColors.extra.success
    com.idola.game.core.Decision.NO -> MaterialTheme.colorScheme.error
    com.idola.game.core.Decision.TIE -> IdolaColors.extra.warning
    null -> MaterialTheme.colorScheme.onSurfaceVariant
}

fun decisionLabel(d: com.idola.game.core.Decision?): String = when (d) {
    com.idola.game.core.Decision.YES -> "Oui"
    com.idola.game.core.Decision.NO -> "Non"
    com.idola.game.core.Decision.TIE -> "Égalité"
    null -> "Vide"
}

fun formatTime(ms: Long): String {
    val s = ((ms + 999) / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
