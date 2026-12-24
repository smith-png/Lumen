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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.PlayerPrefs
import com.example.playback.SyncDelays
import com.example.ui.components.LumenEmblem
import com.example.ui.icons.Ph
import com.example.ui.player.SubtitleStyleControls
import com.example.ui.theme.AccentColor
import com.example.ui.theme.AccentStore

enum class SettingsPage(val title: String, val summary: String = "") {
    ROOT("Settings"),
    APPEARANCE("Appearance", "Accent colour, AMOLED black"),
    PLAYER("Player", "Playback and gestures"),
    SUBTITLES("Subtitles", "Subtitle style"),
    AUDIO("Audio", "Background audio, saved delays"),
    LIBRARY("Library", "Rescan"),
    ABOUT("About", "Version and licences"),
    ACCENT("Accent colour"),
}

@Composable
fun SettingsScreen(page: SettingsPage, onNavigate: (SettingsPage?) -> Unit, onRescan: () -> Unit) {
    val back = {
        onNavigate(
            when (page) {
                SettingsPage.ROOT -> null
                SettingsPage.ACCENT -> SettingsPage.APPEARANCE
                else -> SettingsPage.ROOT
            },
        )
    }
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
                    // Each folder keeps its own scroll position, starting at the top.
                    .verticalScroll(key(page) { rememberScrollState() })
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Ph.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                Spacer(Modifier.height(20.dp))
                when (page) {
                    SettingsPage.ROOT -> FolderList(onOpen = { onNavigate(it) })
                    SettingsPage.APPEARANCE -> AppearanceSection(onOpenAccent = { onNavigate(SettingsPage.ACCENT) })
                    SettingsPage.PLAYER -> PlayerSection()
                    SettingsPage.SUBTITLES -> SubtitleStyleControls(Modifier.padding(horizontal = 12.dp))
                    SettingsPage.AUDIO -> AudioSection()
                    SettingsPage.LIBRARY -> LibrarySection(onRescan)
                    SettingsPage.ABOUT -> AboutSection()
                    SettingsPage.ACCENT -> AccentPage()
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FolderList(onOpen: (SettingsPage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsPage.entries
            .filter { it != SettingsPage.ROOT && it != SettingsPage.ACCENT }
            .forEach { folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { onOpen(folder) }
                        .testTag("settings_folder_${folder.name.lowercase()}")
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ph.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(folder.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            folder.summary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Ph.CaretRight, contentDescription = null)
                }
            }
    }
}

@Composable
private fun AppearanceSection(onOpenAccent: () -> Unit) {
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
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                detail,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun PlayerSection() {
    SwitchRow("Resume playback", "Continue where you stopped",
        PlayerPrefs.resumePlayback, PlayerPrefs::updateResumePlayback)
    SwitchRow("Auto-play next video", "Next name in the same folder",
        PlayerPrefs.autoPlayNext, PlayerPrefs::updateAutoPlayNext)
    SwitchRow("Remember speed", "Use the last speed for the next video",
        PlayerPrefs.rememberSpeed, PlayerPrefs::updateRememberSpeed)
    SwitchRow("Swipe for brightness and volume", "Up or down on the left or right half",
        PlayerPrefs.swipeBrightnessVolume, PlayerPrefs::updateSwipeBrightnessVolume)
    SwitchRow("Swipe to seek", "Left or right; full width is 2 minutes",
        PlayerPrefs.swipeSeek, PlayerPrefs::updateSwipeSeek)
    SwitchRow("Pinch to zoom", "Two fingers; up to 400%",
        PlayerPrefs.pinchZoom, PlayerPrefs::updatePinchZoom)
    SwitchRow("Hold for 2× speed", "While your finger stays down",
        PlayerPrefs.holdForSpeed, PlayerPrefs::updateHoldForSpeed)
}

@Composable
private fun AudioSection() {
    val context = LocalContext.current
    var delaysCleared by remember { mutableStateOf(false) }

    SwitchRow("Background audio", "Keep a video's sound playing after leaving Lumen",
        PlayerPrefs.backgroundAudio, PlayerPrefs::updateBackgroundAudio)
    TextButton(onClick = {
        SyncDelays.clearAll(context)
        delaysCleared = true
    }) {
        Text(if (delaysCleared) "Delays cleared" else "Clear saved audio and subtitle delays")
    }
}

@Composable
private fun LibrarySection(onRescan: () -> Unit) {
    var rescanStarted by remember { mutableStateOf(false) }

    TextButton(onClick = {
        onRescan()
        rescanStarted = true
    }) {
        Text(if (rescanStarted) "Rescan started" else "Rescan library")
    }
}

@Composable
private fun AboutSection() {
    Column(Modifier.padding(horizontal = 12.dp)) {
        Text("Lumen ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
        Text(
            "Icons by Phosphor (MIT licence)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
