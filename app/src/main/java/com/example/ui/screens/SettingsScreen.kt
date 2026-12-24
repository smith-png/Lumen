package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.ui.components.LumenEmblem
import com.example.ui.icons.Ph
import com.example.ui.theme.AccentColor
import com.example.ui.theme.AccentStore

enum class SettingsPage { ROOT, ACCENT }

@Composable
fun SettingsScreen(page: SettingsPage, onNavigate: (SettingsPage?) -> Unit) {
    val back = { onNavigate(if (page == SettingsPage.ACCENT) SettingsPage.ROOT else null) }
    BackHandler(onBack = back)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Ph.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (page == SettingsPage.ROOT) "Settings" else "Accent colour",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                Spacer(Modifier.height(20.dp))
                if (page == SettingsPage.ROOT) {
                    AppearanceSection(onOpenAccent = { onNavigate(SettingsPage.ACCENT) })
                } else {
                    AccentPage()
                }
            }
        }
    }
}

@Composable
private fun AppearanceSection(onOpenAccent: () -> Unit) {
    Text(
        text = "Appearance",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onOpenAccent)
            .testTag("settings_accent_row")
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ph.Palette, contentDescription = null)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("Accent colour", style = MaterialTheme.typography.titleMedium)
            Text(
                AccentStore.current.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Ph.CaretRight, contentDescription = null)
    }

    Spacer(Modifier.height(8.dp))

    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .toggleable(
                value = AccentStore.amoled,
                role = Role.Switch,
                onValueChange = { AccentStore.setAmoled(context, it) },
            )
            .testTag("settings_amoled_row")
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("AMOLED black", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pure black dark theme",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = AccentStore.amoled, onCheckedChange = null)
    }
}

@Composable
private fun AccentPage() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentColor.entries.forEach { accent ->
            val selected = accent == AccentStore.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { AccentStore.select(context, accent) },
                    )
                    .testTag("accent_${accent.name.lowercase()}")
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(accent.color))
                Spacer(Modifier.width(16.dp))
                Text(
                    accent.label,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (selected) Icon(Ph.Check, contentDescription = "Selected")
            }
        }
        Spacer(Modifier.height(12.dp))
        LumenEmblem(height = 96.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(
            "The app icon changes after you leave Lumen.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}
