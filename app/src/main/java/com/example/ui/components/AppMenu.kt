package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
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
import com.example.share.ShareActivity
import com.example.share.ShareName
import com.example.ui.icons.Ph
import com.example.ui.screens.SettingsPage
import com.example.ui.screens.openPhoneInfo
import kotlinx.coroutines.launch

/** Opens the side menu; null where there is no menu. */
val LocalOpenMenu = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun AppMenuButton(modifier: Modifier = Modifier) {
    val open = LocalOpenMenu.current ?: return
    IconButton(open, modifier.testTag("menu_button")) {
        Icon(Ph.Menu, "Menu", tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** The side menu for extras, drawn over the library. */
@Composable
fun AppMenu(onOpenSettings: (SettingsPage) -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit = {}) {
        scope.launch { drawer.close() }
        then()
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        // Swipes belong to the library until the menu is open.
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(300.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    val name = ShareName.saved(context).trim()
                    MenuRow(Ph.UserCircle, name.ifEmpty { "Set your name" }) {
                        close { onOpenSettings(SettingsPage.PROFILE) }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    if (ShareActivity.supported) {
                        MenuRow(Ph.ArrowsDownUp, "Nearby Share") { close { ShareActivity.open(context) } }
                    }
                    MenuRow(Ph.CellSignal, "Phone info") {
                        close { if (!openPhoneInfo(context)) onOpenSettings(SettingsPage.NETWORK) }
                    }
                    MenuRow(Ph.Info, "About") { close { onOpenSettings(SettingsPage.ABOUT) } }
                }
            }
        },
    ) {
        CompositionLocalProvider(LocalOpenMenu provides { scope.launch { drawer.open() }; Unit }, content = content)
    }
    BackHandler(drawer.isOpen) { close() }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = { Icon(icon, null) },
        selected = false,
        onClick = onClick,
    )
}
