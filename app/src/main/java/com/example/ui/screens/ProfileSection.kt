package com.example.ui.screens

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.example.together.Together
import kotlinx.coroutines.launch
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.share.ShareHistory
import com.example.share.ShareName
import com.example.ui.components.LumenEmblem
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.theme.AccentColor
import com.example.ui.theme.AccentStore

@Composable
internal fun ProfileSection() {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    val scheme = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(ShareName.saved(context)) }
    val history = remember { ShareHistory.list(context).filter { it.complete } }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.height(200.dp), contentAlignment = Alignment.Center) {
            LumenEmblem(height = 200.dp, color = scheme.primary.copy(alpha = 0.3f))
            Box(
                // Ring, gap, then fill: the accent never touches the outer edge, so nothing bleeds.
                Modifier.size(120.dp)
                    .background(scheme.background, CircleShape)
                    .border(1.5.dp, scheme.onBackground.copy(alpha = 0.8f), CircleShape)
                    .padding(5.dp)
                    .background(scheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    ShareName.get(context).trim().take(1).uppercase(),
                    style = MaterialTheme.typography.displayMedium,
                    color = scheme.onPrimary,
                )
            }
        }

        BasicTextField(
            value = name,
            onValueChange = {
                name = it.take(40)
                ShareName.set(context, name)
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium.copy(
                color = scheme.onBackground, textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Your name" },
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (name.isEmpty()) {
                        Text(
                            ShareName.get(context),
                            style = MaterialTheme.typography.headlineMedium,
                            color = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                    field()
                }
            },
        )
        Text("Tap your name to change it", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)

        Panel { TogetherLock() }

        Panel {
            Row(Modifier.fillMaxWidth()) {
                Stat("${history.filter { it.sending }.sumOf { it.count }}", "files sent", Modifier.weight(1f))
                Stat("${history.filterNot { it.sending }.sumOf { it.count }}", "received", Modifier.weight(1f))
                Stat(
                    Formatter.formatShortFileSize(context, history.sumOf { it.total }),
                    "shared", Modifier.weight(1f),
                )
            }
        }

        Panel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Your colour", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                AccentColor.entries.forEach { accent ->
                    val selected = accent == AccentStore.current
                    Box(
                        Modifier.size(48.dp)
                            .clip(CircleShape)
                            .selectable(selected = selected, role = Role.RadioButton) {
                                haptics.tick()
                                AccentStore.select(context, accent)
                            }
                            .semantics { contentDescription = accent.label }
                            .padding(4.dp)
                            .border(2.dp, if (selected) scheme.onSurface else scheme.surfaceContainerLow, CircleShape)
                            .padding(5.dp)
                            .clip(CircleShape).background(accent.color),
                    )
                }
            }
        }

        Surface(shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainerLow) {
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(value = AccentStore.amoled, role = Role.Switch) {
                        haptics.tick()
                        AccentStore.setAmoled(context, it)
                    }
                    .testTag("settings_amoled_row")
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("AMOLED black", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Pure black dark theme",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(checked = AccentStore.amoled, onCheckedChange = null)
            }
        }

        Panel {
            Text("On this device only", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your name is visible to people you share with. Totals cover your last 30 transfers.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The master password that turns watch together on. */
@Composable
private fun TogetherLock() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Watch together", style = MaterialTheme.typography.titleMedium)
        if (Together.unlocked) {
            Text("Unlocked on this device", style = MaterialTheme.typography.bodySmall)
            TextButton({ Together.lock(context); message = "" }) { Text("Lock") }
        } else {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; message = "" },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    busy = true
                    message = ""
                    scope.launch {
                        when (Together.unlock(context, input)) {
                            true -> input = ""
                            false -> message = "Wrong password."
                            null -> message = "Could not check. Check your connection."
                        }
                        busy = false
                    }
                },
                enabled = input.isNotEmpty() && !busy,
            ) { Text(if (busy) "Checking…" else "Unlock") }
        }
    }
}
