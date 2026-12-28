package com.example.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.R

enum class AccentColor(
    val label: String,
    val color: Color,
    val containerLight: Color,
    val containerDark: Color,
    @DrawableRes val emblem: Int,
    @DrawableRes val pane: Int,
    val launcherAlias: String,
) {
    ORANGE("Orange", LumenMatteOrange, OrangeContainerLight, OrangeContainerDark,
        R.drawable.lumen_emblem_orange, R.drawable.lumen_pane_orange, "com.example.IconOrange"),
    TEAL("Teal", Color(0xFF2FB0A5), Color(0xFFCFE6E0), Color(0xFF13302D),
        R.drawable.lumen_emblem_teal, R.drawable.lumen_pane_teal, "com.example.IconTeal"),
    VIOLET("Violet", Color(0xFF8A6BDB), Color(0xFFE0D8F2), Color(0xFF261F3D),
        R.drawable.lumen_emblem_violet, R.drawable.lumen_pane_violet, "com.example.IconViolet"),
    ROSE("Rose", Color(0xFFD4537A), Color(0xFFF2D6DD), Color(0xFF3A1A25),
        R.drawable.lumen_emblem_rose, R.drawable.lumen_pane_rose, "com.example.IconRose"),
}

/** Holds the chosen accent and remembers it across app restarts. */
object AccentStore {
    private const val PREFS = "lumen_appearance"
    private const val KEY = "accent"

    var current by mutableStateOf(AccentColor.TEAL)
        private set

    /** Pure black dark theme. */
    var amoled by mutableStateOf(false)
        private set

    /** "System", "Light" or "Dark". */
    var themeMode by mutableStateOf("System")
        private set

    /** Android 12+: lets the system's own launch frame follow the in-app theme. */
    private fun applyNight(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 31) return
        val ui = context.getSystemService(android.app.UiModeManager::class.java)
        ui.setApplicationNightMode(
            when {
                themeMode == "Dark" || (themeMode == "System" && amoled) -> android.app.UiModeManager.MODE_NIGHT_YES
                themeMode == "Light" -> android.app.UiModeManager.MODE_NIGHT_NO
                else -> android.app.UiModeManager.MODE_NIGHT_AUTO
            },
        )
    }

    fun setTheme(context: Context, mode: String) {
        themeMode = mode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("theme", mode).apply()
        applyNight(context)
    }

    fun setAmoled(context: Context, enabled: Boolean) {
        amoled = enabled
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("amoled", enabled).apply()
        applyNight(context)
    }

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        amoled = prefs.getBoolean("amoled", false)
        themeMode = prefs.getString("theme", "System") ?: "System"
        applyNight(context)
        val saved = prefs.getString(KEY, null)
        current = AccentColor.entries.firstOrNull { it.name == saved } ?: AccentColor.TEAL
    }

    fun select(context: Context, accent: AccentColor) {
        current = accent
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, accent.name).apply()
    }

    /**
     * Matches the launcher icon to the accent. Called when the app leaves the screen,
     * because some launchers close the app if the icon changes while it is open.
     */
    fun syncLauncherIcon(context: Context) {
        val pm = context.packageManager
        // Enable the new icon first so there is always one launcher entry.
        AccentColor.entries.sortedByDescending { it == current }.forEach { accent ->
            val component = ComponentName(context.packageName, accent.launcherAlias)
            val wanted = if (accent == current) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val state = pm.getComponentEnabledSetting(component)
            val alreadyDefault = state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
                (accent == AccentColor.TEAL) == (accent == current)
            if (state != wanted && !alreadyDefault) {
                pm.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
