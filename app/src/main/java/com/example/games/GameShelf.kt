package com.example.games

import android.content.Context
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.log2

/** Two cards side by side, each showing the saved game as it stands. */
@Composable
internal fun Shelf(onBack: () -> Unit, onPlay: (Int) -> Unit) {
    val context = LocalContext.current
    val game = remember { State2048(context) }
    val cube = remember {
        val prefs = context.getSharedPreferences("lumen_games", Context.MODE_PRIVATE)
        CubeController().apply { restore { prefs.getString("cube_$it", null) } }
    }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GameTopBar("Games", onBack)
        Row(
            Modifier.widthIn(max = 900.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GameCard(
                title = "2048",
                detail = if (game.best > 0) "Best ${game.best}" else "No score yet",
                resume = game.board.score > 0 && !game.over,
                modifier = Modifier.weight(1f),
                onClick = { onPlay(1) },
            ) { Preview2048(game.board) }
            GameCard(
                title = "Cube",
                detail = cube.best?.let { "Best " + cubeTime(it) } ?: "No time yet",
                resume = !cube.cube.isSolved(),
                modifier = Modifier.weight(1f),
                onClick = { onPlay(2) },
            ) { CubePreview(cube) }
        }
    }
}

@Composable
private fun GameCard(
    title: String,
    detail: String,
    resume: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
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
        // The preview is a picture only; the card and button do the work.
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clearAndSetSemantics {}) { preview() }
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, minLines = 2)
        Button(onClick, Modifier.fillMaxWidth()) { Text(if (resume) "Continue" else "Play") }
    }
}

@Composable
private fun Preview2048(board: Board) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxSize().background(colors.surfaceContainerLow, RoundedCornerShape(16.dp)),
    ) {
        val gap = maxWidth * 0.03f
        val cell = (maxWidth - gap * (SIZE_2048 + 1)) / SIZE_2048
        repeat(SIZE_2048 * SIZE_2048) { i ->
            val row = i / SIZE_2048
            val col = i % SIZE_2048
            val value = board.tiles.firstOrNull { it.row == row && it.col == col }?.value
            val level = value?.let { log2(it.toFloat()) } ?: 0f
            // The same shades as the game's own tiles.
            val fill = when {
                value == null -> colors.surfaceContainerHigh
                level <= 7f -> lerp(colors.surfaceContainerHighest, colors.primary, level / 7f)
                else -> lerp(colors.primary, Color(0xFFFFC857), ((level - 7f) / 4f).coerceAtMost(1f))
            }
            Box(
                Modifier.offset(gap + (cell + gap) * col, gap + (cell + gap) * row).size(cell)
                    .background(fill, RoundedCornerShape(cell * 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                if (value != null) {
                    val digits = value.toString().length
                    val size = with(LocalDensity.current) {
                        (cell * if (digits < 3) 0.44f else 1.25f / (digits + 0.3f)).toSp()
                    }
                    Text(
                        "$value",
                        color = if (fill.luminance() > 0.36f) Color(0xFF14101C) else Color.White,
                        fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold, maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun CubePreview(controller: CubeController) {
    Canvas(Modifier.fillMaxSize()) {
        // A little closer than in play, to fill the card.
        val camera = Camera(controller.cube.n, size.width, size.height, controller.rotation, 1.15f)
        cubeShapes(camera, controller.cube).forEach { drawFlat(it) }
    }
}

private fun DrawScope.drawFlat(shape: CubeShape) {
    val base = if (shape.color < 0) cubeBody else cubeFaceColors[shape.color]
    val path = Path().apply {
        moveTo(shape.points[0], shape.points[1])
        for (i in 2 until shape.points.size step 2) lineTo(shape.points[i], shape.points[i + 1])
        close()
    }
    drawPath(
        path,
        Color(
            (base.red * shape.light).coerceAtMost(1f),
            (base.green * shape.light).coerceAtMost(1f),
            (base.blue * shape.light).coerceAtMost(1f),
        ),
    )
}
