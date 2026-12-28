package com.example.ui.components

import android.app.Activity
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.MainActivity
import com.example.ui.screens.HomeModule

/** A module page outside the main screen: same side menu, status icons readable on Lumen's theme. */
@Composable
internal fun LumenPage(current: HomeModule, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    SideEffect {
        (context as? Activity)?.window?.let {
            val bars = WindowCompat.getInsetsController(it, view)
            bars.isAppearanceLightStatusBars = light
            bars.isAppearanceLightNavigationBars = light
        }
    }
    fun go(extras: Intent.() -> Unit) {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .apply(extras),
        )
        (context as? Activity)?.finish()
    }
    AppMenu(
        current = current,
        onModule = { module -> if (module != current) go { putExtra("module", module.name) } },
        onHome = { go { putExtra("home", true) } },
        onOpenSettings = { page -> go { putExtra("settings", page.name) } },
        content = content,
    )
}
