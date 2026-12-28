package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.games.GamesPage
import com.example.share.Phase
import com.example.share.ShareScreen
import com.example.share.ShareService
import com.example.share.ShareState
import com.example.timer.CountdownTimer
import com.example.timer.Pomodoro
import com.example.timer.TimeScreen
import com.example.wellbeing.WellbeingPage

/** A module shown inside the main screen, above the mini player. */
@Composable
internal fun ModuleHost(
    module: HomeModule,
    timerMode: Int,
    miniPlayerShown: Boolean,
    miniPlayer: @Composable () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    fun bars() {
        (context as? Activity)?.window?.let {
            val controller = WindowCompat.getInsetsController(it, view)
            controller.isAppearanceLightStatusBars = light
            controller.isAppearanceLightNavigationBars = light
        }
    }
    // The timer's scenes recolour the status bar, so put it back on the way out.
    DisposableEffect(light) {
        if (module != HomeModule.TIMERS) bars()
        onDispose { bars() }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            Box(
                Modifier.weight(1f).then(
                    if (miniPlayerShown) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier,
                ),
            ) {
                when (module) {
                    HomeModule.GAMES -> GamesPage(onClose)
                    HomeModule.WELLBEING -> WellbeingPage()
                    HomeModule.SHARE -> {
                        DisposableEffect(Unit) {
                            onDispose {
                                val phase = ShareState.session.phase
                                if (Build.VERSION.SDK_INT >= 29 && (phase == Phase.STARTING || phase == Phase.SHOWING_CODE)) {
                                    ShareService.cancel(context)
                                }
                            }
                        }
                        if (Build.VERSION.SDK_INT >= 29) ShareScreen(onBack = onClose)
                    }
                    HomeModule.TIMERS -> {
                        remember {
                            Pomodoro.load(context)
                            CountdownTimer.load(context)
                        }
                        LaunchedEffect(Unit) {
                            if (Build.VERSION.SDK_INT >= 33) {
                                (context as? Activity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                            }
                        }
                        key(timerMode) { TimeScreen(timerMode, onBack = onClose) }
                    }
                    HomeModule.MEDIA -> Unit
                }
            }
            if (miniPlayerShown) Box(Modifier.navigationBarsPadding()) { miniPlayer() }
        }
    }
}
