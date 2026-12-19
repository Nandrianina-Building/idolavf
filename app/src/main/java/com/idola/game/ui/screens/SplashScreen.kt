package com.idola.game.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.idola.game.ui.IdolaMark
import com.idola.game.ui.theme.IdolaPrimary
import com.idola.game.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/** Écran de démarrage (toujours sombre, quel que soit le thème). Un appui permet de passer. */
@Composable
fun SplashScreen(onDone: () -> Unit) {
    var started by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (started) 1f else 0f, tween(800), label = "alpha")
    val scale by animateFloatAsState(if (started) 1f else 0.82f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "scale")
    val credit by animateFloatAsState(if (started) 1f else 0f, tween(900, delayMillis = 500), label = "credit")

    LaunchedEffect(Unit) {
        started = true
        delay(2200)
        onDone()
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF11111B), Color(0xFF1C1633))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
    ) {
        Column(
            Modifier.align(Alignment.Center).graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IdolaMark(110.dp)
            Spacer(Modifier.height(24.dp))
            Text(
                buildAnnotatedString {
                    append("Id")
                    withStyle(SpanStyle(color = IdolaPrimary)) { append("ô") }
                    append("la")
                },
                style = MaterialTheme.typography.displayMedium, color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text("Le petit bac entre amis", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        }
        Text(
            "Développée par Nandrianina",
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 36.dp).graphicsLayer { this.alpha = credit },
            style = MaterialTheme.typography.labelMedium, color = TextSecondary,
        )
    }
}
