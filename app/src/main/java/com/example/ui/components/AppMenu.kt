package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import com.example.share.ShareName
import com.example.timer.Pomodoro
import com.example.timer.CountdownTimer
import com.example.ui.screens.HomeModule
import com.example.ui.screens.moduleIcon
import androidx.compose.foundation.clickable
import com.example.ui.icons.Ph
import com.example.ui.screens.SettingsPage
import com.example.ui.theme.AccentStore
import kotlinx.coroutines.launch

/** Set while a full-screen view should not be swiped into the menu. */
internal object MenuLock {
    var locked by mutableStateOf(false)
}

/** Opens the side menu; null where there is no menu. */
val LocalOpenMenu = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun AppMenuButton(modifier: Modifier = Modifier) {
    val open = LocalOpenMenu.current ?: return
    IconButton(open, modifier.testTag("menu_button")) {
        LumenEmblem(height = 30.dp, contentDescription = "Menu")
    }
}

/** The side menu for extras, drawn over the library. */
@Composable
internal fun AppMenu(
    current: HomeModule,
    onModule: (HomeModule) -> Unit,
    onHome: () -> Unit,
    onOpenSettings: (SettingsPage) -> Unit,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf(false) }
    fun close(then: () -> Unit = {}) {
        scope.launch { drawer.close() }
        then()
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        // Swipe right to open. Rows that scroll sideways keep their own swipes.
        gesturesEnabled = !MenuLock.locked || drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(300.dp)) {
                val name = ShareName.saved(context).trim()
                // Who you are at the top, the modules in the middle, the rest at the bottom.
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { close { onOpenSettings(SettingsPage.PROFILE) } }
                        .padding(24.dp, 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LumenEmblem(height = 28.dp, contentDescription = "Lumen")
                    Text(name.ifEmpty { "Set your name" }, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)) {
                    LaunchedEffect(Unit) {
                        Pomodoro.load(context)
                        CountdownTimer.load(context)
                    }
                    MenuRow(Ph.House, "Home") { close(onHome) }
                    HomeModule.shown.forEach { module ->
                        val running = module == HomeModule.TIMERS &&
                            (Pomodoro.endAt > 0L || CountdownTimer.endAt > 0L)
                        MenuRow(
                            moduleIcon(module), module.title,
                            status = if (running) "Running" else null,
                            selected = module == current,
                        ) { close { onModule(module) } }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                Column(Modifier.padding(horizontal = 12.dp)) {
                    MenuRow(com.example.update.UpdateIcon, "Update",
                        status = com.example.update.updateStatus(com.example.update.Updater.state)) { close { update = true } }
                    if (com.example.together.Together.available) {
                        MenuRow(Ph.UsersThree, "Join room") { close { com.example.together.Together.joinCode = "" } }
                    }
                    MenuRow(Ph.GearSix, "Settings") { close { onOpenSettings(SettingsPage.ROOT) } }
                    MenuRow(Ph.Info, "About") { close { onOpenSettings(SettingsPage.ABOUT) } }
                }
                ThemeSwitch()
            }
        },
    ) {
        CompositionLocalProvider(LocalOpenMenu provides { scope.launch { drawer.open() }; Unit }, content = content)
    }
    BackHandler(drawer.isOpen) { close() }
    if (update) com.example.update.UpdateOverlay { update = false }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    status: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    NavigationDrawerItem(
        label = {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        icon = {
            Icon(icon, null, Modifier.size(24.dp),
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
        },
        badge = status?.let { { Text(it, color = accent) } },
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = accent.copy(alpha = 0.14f),
            selectedTextColor = accent,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemeSwitch() {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    HorizontalDivider(Modifier.padding(horizontal = 12.dp))
    val modes = listOf("System", "Light", "Dark")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp)) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = AccentStore.themeMode == mode,
                onClick = {
                    haptics.tick()
                    AccentStore.setTheme(context, mode)
                },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    activeContentColor = MaterialTheme.colorScheme.primary,
                ),
            ) { Text(mode, maxLines = 1) }
        }
    }
}
