package com.example.games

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
                // 0 is the shelf, 1 is 2048, 2 is the cube.
                var playing by rememberSaveable { mutableIntStateOf(0) }
                BackHandler(playing != 0) { playing = 0 }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
                            else -> Shelf(onBack = ::finish, onPlay = { playing = it })
                        }
                    }
                }
            }
        }
    }
}

/** Back and title, top left on every games page. */
@Composable
internal fun GameTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Ph.ArrowLeft, "Back") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun Shelf(onBack: () -> Unit, onPlay: (Int) -> Unit) {
    val context = LocalContext.current
    val best = remember {
        context.getSharedPreferences("lumen_games", Context.MODE_PRIVATE).getInt("2048_best", 0)
    }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GameTopBar("Games", onBack)
        GameCard("2048", if (best > 0) "Best $best" else "Swipe to merge the tiles") { onPlay(1) }
        val cubeBest = remember {
            context.getSharedPreferences("lumen_games", Context.MODE_PRIVATE)
                .getString("cube_best3", null)?.toLongOrNull()
        }
        GameCard("Cube", cubeBest?.let { "Best " + cubeTime(it) } ?: "Play and learn the 3\u00d73") { onPlay(2) }
    }
}

@Composable
private fun GameCard(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Ph.CaretRight, null)
    }
}
