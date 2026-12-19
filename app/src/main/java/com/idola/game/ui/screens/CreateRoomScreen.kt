package com.idola.game.ui.screens

import androidx.compose.foundation.layout.*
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
fun CreateRoomScreen(onBack: () -> Unit, onCreated: () -> Unit, vm: CreateRoomViewModel = hiltViewModel()) {
    val config by vm.config.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val valid = config.toSettings().validate().isEmpty() && (!config.usePassword || config.password.isNotBlank())
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        ScreenHeader("Créer une salle", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            ConfigForm(config, vm::update)
            if (config.usePassword && config.password.isBlank()) {
                Text("Saisissez un mot de passe ou désactivez la protection.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.padding(20.dp)) {
            PrimaryButton("Ouvrir la salle", { vm.create(onCreated) }, enabled = valid, icon = Icons.Rounded.Wifi, loading = busy)
        }
    }
}
