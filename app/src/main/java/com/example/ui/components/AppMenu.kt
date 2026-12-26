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
                    Text(name.ifEmpty { "Set your name" }, style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)) {
                    LaunchedEffect(Unit) {
                        Pomodoro.load(context)
                        CountdownTimer.load(context)
                    }
                    MenuRow(Ph.House, "Home") { close(onHome) }
                    HomeModule.entries.forEach { module ->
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
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    status: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    NavigationDrawerItem(
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = {
            val accent = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
            Box(Modifier.size(40.dp).background(accent.copy(alpha = 0.16f), CircleShape), Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), tint = accent)
            }
        },
        badge = status?.let { { Text(it, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary) } },
        selected = selected,
        onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.onPrimary,
        ),
    )
}

@Composable
private fun ThemeSwitch() {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    HorizontalDivider(Modifier.padding(horizontal = 12.dp))
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Theme", Modifier.padding(start = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System", "Light", "Dark").forEach { mode ->
                LumenChip(mode, AccentStore.themeMode == mode, {
                    haptics.tick()
                    AccentStore.setTheme(context, mode)
                }, Modifier.weight(1f))
            }
        }
    }
}
