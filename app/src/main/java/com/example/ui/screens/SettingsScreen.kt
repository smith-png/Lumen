package com.example.ui.screens

import androidx.compose.material3.OutlinedTextField
import com.example.ui.components.LumenLogoLockup
import com.example.share.ShareName
import androidx.compose.ui.graphics.Color
import com.example.ui.components.rowDivider
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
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
import androidx.compose.foundation.layout.fillMaxHeight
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

enum class SettingsPage(val title: String, val summary: String = "", val group: String = "") {
    ROOT("Settings"),
    PROFILE("Profile", "Your name", "General"),
    APPEARANCE("Appearance", "Theme and accent", "General"),
    PERMISSIONS("Permissions", "Check and fix access", "General"),
    PLAYBACK("Playback", "Resume, speed, decoder", "Media player"),
    GESTURES("Gestures", "Swipe, pinch, hold", "Media player"),
    SUBTITLES("Captions", "Language and style", "Media player"),
    AUDIO("Audio", "Background audio, effects", "Media player"),
    POMODORO("Pomodoro", "Lengths and auto-start", "Time"),
    TIMER("Timer", "Presets and step", "Time"),
    CLOCK("Clock", "Format, style, scene", "Time"),
    ALARM("Alarm", "Sound, snooze, full screen", "Time"),
    LIBRARY("Library", "Folders, backup, rescan", "Library & system"),
    NETWORK("Network", "NR only or auto", "Library & system"),
    ABOUT("About", "Version and licences", "Library & system"),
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
    val listScroll = rememberScrollState() // the folder list keeps its place beside any page
    val canGoBack = page == SettingsPage.ACCENT || (!wide && page != SettingsPage.ROOT)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        CompositionLocalProvider(LocalHazeState provides haze) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.fillMaxSize().lumenHazeSource(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = if (wide) 1040.dp else 720.dp)
                            .fillMaxWidth()
                            // Two panes scroll on their own; a single page scrolls as a whole.
                            .then(if (wide) Modifier.fillMaxHeight() else Modifier.verticalScroll(scroll))
                            .padding(start = 16.dp, end = 16.dp, top = 72.dp)
                            .then(if (wide) Modifier else Modifier.padding(bottom = 24.dp)),
                    ) {
                        val section: @Composable (SettingsPage) -> Unit = { shown ->
                        // One panel per page; the rows inside are divided by hairlines.
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                        when (shown) {
                            SettingsPage.ROOT -> FolderList(onOpen = {
                                haptics.tick()
                                onNavigate(it)
                            })
                            SettingsPage.APPEARANCE -> AppearanceSection(onOpenAccent = {
                                haptics.tick()
                                onNavigate(SettingsPage.ACCENT)
                            })
                            SettingsPage.PROFILE -> ProfileSection()
                            SettingsPage.PERMISSIONS -> PermissionSection()
                            SettingsPage.PLAYBACK -> PlaybackSection()
                            SettingsPage.GESTURES -> GestureSection()
                            SettingsPage.POMODORO -> PomodoroSection()
                            SettingsPage.TIMER -> TimerSection()
                            SettingsPage.CLOCK -> ClockSection()
                            SettingsPage.ALARM -> AlarmSection()
                            SettingsPage.SUBTITLES -> CaptionSection()
                            SettingsPage.AUDIO -> AudioSection()
                            SettingsPage.LIBRARY -> LibrarySection(onRescan)
                            SettingsPage.NETWORK -> NetworkSection()
                            SettingsPage.ABOUT -> AboutSection()
                            SettingsPage.ACCENT -> AccentPage()
                        }
                        }
                        }
                        if (wide) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(
                                    Modifier.weight(0.4f).fillMaxHeight().verticalScroll(listScroll)
                                        .padding(bottom = 24.dp),
                                ) { section(SettingsPage.ROOT) }
                                Column(
                                    Modifier.weight(0.6f).fillMaxHeight().verticalScroll(scroll)
                                        .padding(bottom = 24.dp),
                                ) {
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
        Column {
            folders.groupBy { it.group }.forEach { (group, pages) ->
                Text(
                    group,
                    Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                pages.chunked(columns).forEach { pair ->
                    Row {
                        pair.forEach { FolderPill(it, Modifier.weight(1f)) { onOpen(it) } }
                        if (pair.size < columns) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderPill(folder: SettingsPage, modifier: Modifier, onClick: () -> Unit) {
    val icon = when (folder) {
        SettingsPage.PROFILE -> Ph.UserCircle
        SettingsPage.APPEARANCE -> Ph.Palette
        SettingsPage.PERMISSIONS -> Ph.ShieldCheck
        SettingsPage.PLAYBACK, SettingsPage.GESTURES -> Ph.PlayFill
        SettingsPage.POMODORO, SettingsPage.TIMER, SettingsPage.CLOCK, SettingsPage.ALARM -> Ph.Gauge
        SettingsPage.SUBTITLES -> Ph.ClosedCaptioning
        SettingsPage.AUDIO -> Ph.Headphones
        SettingsPage.LIBRARY -> Ph.FolderOpen
        SettingsPage.NETWORK -> Ph.CellSignal
        else -> Ph.ShieldCheck
    }
    Row(
        modifier = modifier
            .rowDivider(70.dp)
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
            .rowDivider(24.dp)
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

    val haptics = rememberLumenHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowDivider(24.dp)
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
internal fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = rememberLumenHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowDivider(24.dp)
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
}

@Composable
private fun FileRows() {
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val library: com.example.viewmodel.LumenViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val folderPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                com.example.data.Companions.setFolder(appContext, uri)
            }
        }
    }
    ActionRow("Choose subtitle and lyrics folder") { folderPicker.launch(null) }
    var hidden by remember { mutableStateOf(com.example.data.Companions.hidden(appContext)) }
    hidden.forEach { id ->
        val name = remember(id) { com.example.data.Companions.hiddenName(appContext, id) }
        ActionRow("Hidden: $name (tap to show)") {
            com.example.data.Companions.unhide(appContext, id)
            hidden = com.example.data.Companions.hidden(appContext)
            library.rescanLibrary()
        }
    }
}

@Composable
private fun PlaybackSection() {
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
}

@Composable
private fun GestureSection() {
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

    AudioEffectsControls(Modifier.rowDivider(24.dp).padding(horizontal = 24.dp, vertical = 14.dp))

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
    val backupContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val backupScope = rememberCoroutineScope()
    fun report(ok: Boolean, good: String) = android.widget.Toast.makeText(
        backupContext, if (ok) good else "That didn't work", android.widget.Toast.LENGTH_LONG,
    ).show()
    val saveBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) backupScope.launch {
            val ok = withContext(Dispatchers.IO) { com.example.data.Backup.write(backupContext, uri) }
            report(ok, "Backup saved")
        }
    }
    val openBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) backupScope.launch {
            val ok = withContext(Dispatchers.IO) { com.example.data.Backup.read(backupContext, uri) }
            report(ok, "Restored. Close and reopen Lumen.")
        }
    }
    FileRows()
    ActionRow("Back up my data") { saveBackup.launch("lumen-backup.json") }
    ActionRow("Restore a backup") { openBackup.launch(arrayOf("*/*")) }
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
    if (done.isNotEmpty()) Text(done, modifier = Modifier.padding(24.dp, 12.dp), style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun NetworkSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var failed by remember { mutableStateOf(false) }
    ActionRow("Open Phone info") { failed = !openPhoneInfo(context) }
    if (failed) Text("This phone blocks the Phone info screen", modifier = Modifier.padding(24.dp, 12.dp), style = MaterialTheme.typography.labelMedium)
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
private fun ProfileSection() {
    val context = LocalContext.current
    var name by remember { mutableStateOf(ShareName.saved(context)) }
    SettingsCard {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it.take(40)
                ShareName.set(context, name)
            },
            label = { Text("Your name") },
            placeholder = { Text(ShareName.get(context)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Stays on this device. Others see it when you use Nearby Share.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun AboutSection() {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    SettingsCard {
        LumenLogoLockup(emblemHeight = 40.dp)
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
        Text("A clean video and music player for the files on your device.", style = MaterialTheme.typography.bodyMedium)
    }
    AboutCard(
        "What's new",
        "• A redesigned Nearby Share, with Accept in the notification\n" +
            "• A menu for Nearby Share, Phone info and About\n" +
            "• Your own profile name\n" +
            "• A simpler time page\n" +
            "• Cleaner icon and widget fonts",
    )
    AboutCard(
        "Features",
        "• Video and music, with background audio\n" +
            "• Gestures for seeking, volume and brightness\n" +
            "• Subtitles, playlists and bookmarks\n" +
            "• Pomodoro, timer, clock and widgets\n" +
            "• Nearby Share between devices",
    )
    SettingsCard(onClick = { runCatching { links.openUri("https://github.com/smith-png/Lumen") } }) {
        Text("Made by smith-png", style = MaterialTheme.typography.titleMedium)
        Text(
            "github.com/smith-png/Lumen",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    AboutCard(
        "Licences",
        "Phosphor icons (MIT)\nFFmpeg (LGPL), via io.put:media3-ffmpeg-decoder\n" +
            "AndroidX, Media3, Coil, Haze and ZXing (Apache 2.0)\n" +
            "DM Sans, Manrope, Syne and Big Shoulders fonts (OFL)",
    )
}

@Composable
private fun AboutCard(title: String, body: String) {
    SettingsCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun AccentPage() {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    Column {
        AccentColor.entries.forEach { accent ->
            val selected = accent == AccentStore.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .rowDivider(72.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent,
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
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
        )
    }
}

@Composable
internal fun <T> ChoiceRow(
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
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
            .rowDivider(24.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        content = content,
    )
}

@Composable
internal fun ActionRow(label: String, onClick: () -> Unit) {
    SettingsCard(onClick) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun CaptionSection() {
    SwitchRow("Show captions", "Turn on when a video has them",
        PlayerPrefs.captionsOn, PlayerPrefs::updateCaptionsOn)
    ChoiceRow("Preferred language", listOf("Auto", "English", "Hindi"),
        PlayerPrefs.captionLanguage, PlayerPrefs::updateCaptionLanguage)
    SwitchRow("Bold text", "Heavier letters", PlayerPrefs.captionBold, PlayerPrefs::updateCaptionBold)
    SwitchRow("Text shadow", "Adds contrast over bright scenes",
        PlayerPrefs.captionShadow, PlayerPrefs::updateCaptionShadow)
    SubtitleStyleControls(Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
}
