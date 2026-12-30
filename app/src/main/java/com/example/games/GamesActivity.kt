package com.example.games

import androidx.compose.foundation.layout.RowScope
import com.example.ui.components.PageHeader
import com.example.ui.components.LumenPage
import com.example.ui.components.AppMenuButton
import com.example.ui.screens.HomeModule
import com.example.ui.components.MenuLock
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenTheme

/** The games shelf and the game being played. */
class GamesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LumenTheme {
                LumenPage(HomeModule.GAMES) { GamesPage(::finish) }
                com.example.ui.screens.PinnedGraph()
            }
        }
    }
}

/** Back and title, top left on every games page. */
@Composable
internal fun GameTopBar(title: String, onBack: () -> Unit, menu: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    PageHeader(title, back = if (menu) null else onBack, actions = actions)
}

@Composable
internal fun GamesPage(onClose: () -> Unit) {
                // 0 is the shelf, 1 is 2048, 2 is the cube.
                var playing by rememberSaveable { mutableIntStateOf(0) }
                BackHandler(playing != 0) { playing = 0 }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Game swipes must not open the menu.
                    SideEffect { MenuLock.locked = playing != 0 }
                    AnimatedContent(
                        playing,
                        transitionSpec = {
                            (fadeIn(tween(260, delayMillis = 60)) + scaleIn(tween(320), 0.94f)) togetherWith
                                fadeOut(tween(140))
                        },
                        label = "game",
                    ) { open ->
                        when (open) {
                            1 -> Screen2048 { playing = 0 }
                            2 -> CubeScreen { playing = 0 }
                            else -> Shelf(onBack = onClose, onPlay = { playing = it })
                        }
                    }
                }
    DisposableEffect(Unit) { onDispose { MenuLock.locked = false } }
}
