package com.example.ui.screens

import rikka.shizuku.Shizuku
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.example.data.NetworkSwitch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import com.example.ui.components.LumenChip
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.ColumnScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.PlaybackPositionStore
import com.example.ui.player.AudioEffectsControls
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.components.LocalHazeState
import com.example.ui.components.lumenHazeSource
import com.example.ui.components.rememberLumenHaptics
import dev.chrisbanes.haze.rememberHazeState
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
    SUBTITLES("Captions", "Language and style"),
    AUDIO("Audio", "Background audio, saved delays"),
    LIBRARY("Library", "Rescan"),
    NETWORK("Network", "NR only or auto"),
    ABOUT("About", "Version and licences"),
    ACCENT("Accent colour"),
}

@Composable
fun SettingsScreen(
    page: SettingsPage,
    onNavigate: (SettingsPage?) -> Unit,
    onClose: () -> Unit,
    onRescan: () -> Unit,
) {
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp >= 840 && config.screenHeightDp >= 480
    val back = {
        onNavigate(
            when (page) {
                SettingsPage.ROOT -> null
                SettingsPage.ACCENT -> SettingsPage.APPEARANCE
                else -> if (wide) null else SettingsPage.ROOT
            },
        )
    }
    BackHandler(onBack = back)

    val haptics = rememberLumenHaptics()
    val haze = rememberHazeState()
    val scroll = key(page) { rememberScrollState() }
    val canGoBack = page == SettingsPage.ACCENT || (!wide && page != SettingsPage.ROOT)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        CompositionLocalProvider(LocalHazeState provides haze) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.fillMaxSize().lumenHazeSource(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = if (wide) 1040.dp else 720.dp)
                            .fillMaxWidth()
                            .verticalScroll(scroll)
                            .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 24.dp),
                    ) {
                        val section: @Composable (SettingsPage) -> Unit = { shown ->
                        when (shown) {
                            SettingsPage.ROOT -> FolderList(onOpen = {
                                haptics.tick()
                                onNavigate(it)
                            })
                            SettingsPage.APPEARANCE -> AppearanceSection(onOpenAccent = {
                                haptics.tick()
                                onNavigate(SettingsPage.ACCENT)
                            })
                            SettingsPage.PLAYER -> PlayerSection()
                            SettingsPage.SUBTITLES -> CaptionSection()
                            SettingsPage.AUDIO -> AudioSection()
                            SettingsPage.LIBRARY -> LibrarySection(onRescan)
                            SettingsPage.NETWORK -> NetworkSection()
                            SettingsPage.ABOUT -> AboutSection()
                            SettingsPage.ACCENT -> AccentPage()
                        }
                        }
                        if (wide) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(0.4f)) { section(SettingsPage.ROOT) }
                                Column(Modifier.weight(0.6f)) {
                                    AnimatedContent(
                                        targetState = if (page == SettingsPage.ROOT) SettingsPage.APPEARANCE else page,
                                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(90)) },
                                        label = "settings_detail",
                                    ) { detail ->
                                        Column(Modifier.fillMaxWidth()) { section(detail) }
                                    }
                                }
                            }
                        } else {
                            section(page)
                        }
                    }
                }
                // Flat header; the page scrolls underneath it.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .wrapContentWidth()
                        .widthIn(max = if (wide) 1040.dp else 720.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canGoBack) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                back()
                            },
                            modifier = Modifier.testTag("settings_back_button"),
                        ) {
                            Icon(Ph.ArrowLeft, contentDescription = "Back")
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onClose()
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .testTag("settings_close_button"),
                    ) {
                        Icon(Ph.X, contentDescription = "Close settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderList(onOpen: (SettingsPage) -> Unit) {
    val folders = SettingsPage.entries.filter { it != SettingsPage.ROOT && it != SettingsPage.ACCENT }
    BoxWithConstraints {
        val columns = if (maxWidth >= 520.dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            folders.chunked(columns).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { FolderPill(it, Modifier.weight(1f)) { onOpen(it) } }
                }
            }
        }
    }
}

@Composable
private fun FolderPill(folder: SettingsPage, modifier: Modifier, onClick: () -> Unit) {
    val icon = when (folder) {
        SettingsPage.APPEARANCE -> Ph.Palette
        SettingsPage.PLAYER -> Ph.PlayFill
        SettingsPage.SUBTITLES -> Ph.ClosedCaptioning
        SettingsPage.AUDIO -> Ph.Headphones
        SettingsPage.LIBRARY -> Ph.FolderOpen
        SettingsPage.NETWORK -> Ph.CellSignal
        else -> Ph.ShieldCheck
    }
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .testTag("settings_folder_${folder.name.lowercase()}")
            .padding(start = 10.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(folder.title, style = MaterialTheme.typography.titleMedium)
            Text(
                folder.summary,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Ph.CaretRight, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AppearanceSection(onOpenAccent: () -> Unit) {
    val context = LocalContext.current
    ChoiceRow("Theme", listOf("System", "Light", "Dark"), AccentStore.themeMode, onSelect = {
        AccentStore.setTheme(context, it)
    })
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onOpenAccent)
            .testTag("settings_accent_row")
            .padding(horizontal = 24.dp, vertical = 14.dp),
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

    val haptics = rememberLumenHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .toggleable(
                value = AccentStore.amoled,
                role = Role.Switch,
                onValueChange = {
                    haptics.tick()
                    AccentStore.setAmoled(context, it)
                },
            )
            .testTag("settings_amoled_row")
            .padding(horizontal = 24.dp, vertical = 14.dp),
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
    val haptics = rememberLumenHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .toggleable(value = checked, role = Role.Switch, onValueChange = {
                haptics.tick()
                onChange(it)
            })
            .padding(horizontal = 24.dp, vertical = 14.dp),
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
    ChoiceRow("Decoder", listOf("Auto", "Hardware", "Software"), PlayerPrefs.decoder,
        PlayerPrefs::updateDecoder, detail = "Applies after you close and reopen Lumen")
    ChoiceRow("Double-tap skip (seconds)", listOf(5, 10, 15, 30), PlayerPrefs.seekStep, PlayerPrefs::updateSeekStep)
    ChoiceRow("Hold speed", listOf(1.5f, 2f, 3f), PlayerPrefs.holdSpeed, PlayerPrefs::updateHoldRate)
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
    SwitchRow("Hold to speed up", "While your finger stays down",
        PlayerPrefs.holdForSpeed, PlayerPrefs::updateHoldForSpeed)
}

@Composable
private fun AudioSection() {
    val context = LocalContext.current
    var delaysCleared by remember { mutableStateOf(false) }

    AudioEffectsControls(Modifier.padding(horizontal = 12.dp))

    SwitchRow("Background audio", "Keep a video's sound playing after leaving Lumen",
        PlayerPrefs.backgroundAudio, PlayerPrefs::updateBackgroundAudio)
    ActionRow(if (delaysCleared) "Delays cleared" else "Clear saved audio and subtitle delays") {
        SyncDelays.clearAll(context)
        delaysCleared = true
    }
}

@Composable
private fun LibrarySection(onRescan: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf("") }
    // Both destructive actions need a second tap.
    ActionRow(if (confirm == "history") "Tap again to clear history" else "Clear watch history") {
        if (confirm == "history") {
            scope.launch { PlaybackPositionStore(context.applicationContext).clearAll() }
            confirm = null
            done = "Watch history cleared"
        } else {
            confirm = "history"
        }
    }
    ActionRow(if (confirm == "reset") "Tap again to reset" else "Reset player and caption settings") {
        if (confirm == "reset") {
            PlayerPrefs.resetAll(context)
            confirm = null
            done = "Player and caption settings reset"
        } else {
            confirm = "reset"
        }
    }
    var rescanStarted by remember { mutableStateOf(false) }
    ActionRow(if (rescanStarted) "Rescan started" else "Rescan library") {
        onRescan()
        rescanStarted = true
    }
    if (done.isNotEmpty()) Text(done, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun NetworkSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(NetworkSwitch.running()) }
    var allowed by remember { mutableStateOf(NetworkSwitch.allowed()) }
    var reply by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val arrived = Shizuku.OnBinderReceivedListener {
            running = true
            allowed = NetworkSwitch.allowed()
        }
        val died = Shizuku.OnBinderDeadListener { running = false }
        val answered = Shizuku.OnRequestPermissionResultListener { _, result ->
            allowed = result == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        Shizuku.addBinderReceivedListenerSticky(arrived)
        Shizuku.addBinderDeadListener(died)
        Shizuku.addRequestPermissionResultListener(answered)
        onDispose {
            Shizuku.removeBinderReceivedListener(arrived)
            Shizuku.removeBinderDeadListener(died)
            Shizuku.removeRequestPermissionResultListener(answered)
        }
    }
    LaunchedEffect(running, allowed) {
        if (running && allowed) reply = withContext(Dispatchers.IO) { NetworkSwitch.read() }
    }

    when {
        !running -> ActionRow("Start Shizuku, then come back") {
            running = NetworkSwitch.running()
            allowed = NetworkSwitch.allowed()
        }
        !allowed -> ActionRow("Allow Lumen in Shizuku") { runCatching { Shizuku.requestPermission(1) } }
        else -> {
            val current = reply?.let(NetworkSwitch::modeOf)
            NetworkSwitch.Mode.entries.forEach { mode ->
                ActionRow(if (mode == current) "\u2713 ${mode.label}" else mode.label) {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { NetworkSwitch.set(mode) }
                            reply = withContext(Dispatchers.IO) { NetworkSwitch.read() }
                            message = if (ok) "" else "The phone refused the change"
                            busy = false
                        }
                    }
                }
            }
            val status = message.ifEmpty {
                if (current == null) "Current: ${reply ?: "could not read"}" else ""
            }
            if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
    ActionRow("Open Phone info") { failed = !openPhoneInfo(context) }
    if (failed) Text("This phone blocks the Phone info screen", style = MaterialTheme.typography.labelMedium)
}

/** Android's hidden radio screen. Its class has moved between versions, so try each. */
internal fun openPhoneInfo(context: android.content.Context): Boolean = listOf(
    "com.android.phone" to "com.android.phone.settings.RadioInfo",
    "com.android.settings" to "com.android.settings.RadioInfo",
).any { (pkg, cls) ->
    runCatching {
        context.startActivity(android.content.Intent().setClassName(pkg, cls))
    }.isSuccess
}

@Composable
private fun AboutSection() {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    SettingsCard {
        Text("Lumen ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
        Text(
            "A clean video and music player for the files on your device.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            "• Plays videos and music, with background audio\n" +
                "• Gestures for seeking, volume and brightness\n" +
                "• Subtitles, playlists and a sleep timer\n" +
                "• AMOLED black and accent colours",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    SettingsCard(onClick = { runCatching { links.openUri("https://github.com/smith-png") } }) {
        Text("Made by smith-png", style = MaterialTheme.typography.titleMedium)
        Text(
            "github.com/smith-png",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    SettingsCard {
        Text("Licences", style = MaterialTheme.typography.titleMedium)
        Text(
            "Icons by Phosphor (MIT licence)\nAudio decoding by FFmpeg (LGPL), via io.put:media3-ffmpeg-decoder",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccentPage() {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentColor.entries.forEach { accent ->
            val selected = accent == AccentStore.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = {
                            haptics.tick()
                            AccentStore.select(context, accent)
                        },
                    )
                    .testTag("accent_${accent.name.lowercase()}")
                    .padding(horizontal = 24.dp, vertical = 14.dp),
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

@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    detail: String? = null,
) {
    SettingsCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                LumenChip(option.toString(), selected == option, { onSelect(option) })
            }
        }
    }
}

/** The one container every settings block sits in. */
@Composable
private fun SettingsCard(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        content = content,
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    SettingsCard(onClick) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun CaptionSection() {
    SwitchRow("Show captions", "Turn on when a video has them",
        PlayerPrefs.captionsOn, PlayerPrefs::updateCaptionsOn)
    ChoiceRow("Preferred language", listOf("Auto", "English", "Hindi", "Marathi"),
        PlayerPrefs.captionLanguage, PlayerPrefs::updateCaptionLanguage)
    SwitchRow("Bold text", "Heavier letters", PlayerPrefs.captionBold, PlayerPrefs::updateCaptionBold)
    SwitchRow("Text shadow", "Adds contrast over bright scenes",
        PlayerPrefs.captionShadow, PlayerPrefs::updateCaptionShadow)
    SubtitleStyleControls(Modifier.padding(horizontal = 12.dp))
}
