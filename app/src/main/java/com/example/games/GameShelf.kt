package com.example.games

import com.example.ui.components.AppMenuButton
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Two cards side by side, each with its best score. */
@Composable
internal fun Shelf(onBack: () -> Unit, onPlay: (Int) -> Unit) {
    val context = LocalContext.current
    val game = remember { State2048(context) }
    val cube = remember {
        val prefs = context.getSharedPreferences("lumen_games", Context.MODE_PRIVATE)
        CubeController().apply { restore { prefs.getString("cube_$it", null) } }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
    GameTopBar("Games", onBack, menu = true)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.widthIn(max = 900.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GameCard(
                title = "2048",
                detail = if (game.best > 0) "Best ${game.best}" else "No score yet",
                resume = game.board.score > 0 && !game.over,
                current = if (game.board.score > 0 && !game.over) "Current score ${game.board.score}" else "No game in progress",
                modifier = Modifier.weight(1f),
                onClick = { onPlay(1) },
            )
            GameCard(
                title = "Cube",
                detail = cube.best?.let { "Best " + cubeTime(it) } ?: "No time yet",
                resume = !cube.cube.isSolved(),
                current = if (!cube.cube.isSolved()) "Current moves ${cube.moves}" else "No solve in progress",
                modifier = Modifier.weight(1f),
                onClick = { onPlay(2) },
            )
        }
    }
    }
}

@Composable
private fun GameCard(
    title: String,
    detail: String,
    resume: Boolean,
    current: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        val score = detail.removePrefix("Best ")
        Text(if (score == detail) "–" else score, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text(if (score == detail) detail else "Best", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Text(current, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, minLines = 2)
        Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if (resume) "Continue" else "Play") }
    }
}
