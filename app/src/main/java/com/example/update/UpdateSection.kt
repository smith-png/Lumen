package com.example.update

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.components.PillAction
import com.example.ui.screens.SettingsCard

/** The App update row and its panel. */
@Composable
internal fun UpdateRow() {
    val context = LocalContext.current
    val state = Updater.state
    var sheet by remember { mutableStateOf(false) }

    // A newer version opens the sheet by itself, right after you ask.
    LaunchedEffect(state is UpdateState.Available) { if (state is UpdateState.Available) sheet = true }

    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("App update", style = MaterialTheme.typography.titleMedium)
                Text(
                    when (state) {
                        UpdateState.Checking -> "Checking\u2026"
                        UpdateState.UpToDate -> "Version ${BuildConfig.VERSION_NAME} is the latest"
                        is UpdateState.Available -> "Version ${state.release.version} is ready to download"
                        is UpdateState.Downloading -> "Downloading ${(state.part * 100).toInt()}%"
                        is UpdateState.Ready -> "Version ${state.release.version} is ready to install"
                        is UpdateState.Failed -> state.message
                        UpdateState.Idle -> "Installed: ${BuildConfig.VERSION_NAME}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            val waiting = state is UpdateState.Available || state is UpdateState.Downloading || state is UpdateState.Ready
            PillAction(
                if (waiting) "View" else "Check for updates",
                { if (waiting) sheet = true else Updater.check(context) },
                enabled = state != UpdateState.Checking,
            )
        }
    }

    if (sheet) UpdateOverlay { sheet = false }
}
