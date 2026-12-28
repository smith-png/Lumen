package com.example.update

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.components.PillAction
import com.example.ui.screens.SettingsCard

/** The App update row and its sheet. */
@OptIn(ExperimentalMaterial3Api::class)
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

    if (!sheet) return
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Ready -> state.release
        is UpdateState.Failed -> state.release
        else -> null
    } ?: return
    ModalBottomSheet(
        onDismissRequest = { sheet = false; Updater.dismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Lumen ${release.version}", style = MaterialTheme.typography.titleLarge)
            Text(
                Formatter.formatShortFileSize(context, release.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                Text(release.notes.ifEmpty { "No release notes." }, style = MaterialTheme.typography.bodyMedium)
            }
            when (state) {
                is UpdateState.Downloading -> {
                    LinearProgressIndicator({ state.part }, Modifier.fillMaxWidth())
                    Text("${(state.part * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    PillAction("Cancel", { Updater.cancel(context) }, Modifier.fillMaxWidth())
                }
                is UpdateState.Ready -> {
                    Text(
                        "Checked and ready. If Android asks, allow installs from Lumen, come back and press Install again.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    PillAction("Install", { Updater.install(context, state.file) }, Modifier.fillMaxWidth(), primary = true)
                }
                is UpdateState.Failed -> {
                    Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    PillAction("Try again", { Updater.download(context, release) }, Modifier.fillMaxWidth(), primary = true)
                }
                else -> PillAction("Download", { Updater.download(context, release) }, Modifier.fillMaxWidth(), primary = true)
            }
        }
    }
}
