package com.example.games

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ui.components.LumenChip
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.icons.Ph
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val SLIDE_MS = 120

@Composable
internal fun Screen2048(onBack: () -> Unit) {
    val context = LocalContext.current
    val game = remember { State2048(context) }
    val haptics = rememberLumenHaptics()
    val scope = rememberCoroutineScope()
    val nudge = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val density = LocalDensity.current

    fun move(dir: Dir) {
        val moved = game.move(dir)
        if (moved) {
            if (game.merged.isEmpty()) haptics.tick() else haptics.click()
        }
        // The board leans the way it was pushed; further when nothing could move.
        val push = with(density) { (if (moved) 6.dp else 12.dp).toPx() }
        val target = when (dir) {
            Dir.LEFT -> Offset(-push, 0f)
            Dir.RIGHT -> Offset(push, 0f)
            Dir.UP -> Offset(0f, -push)
            Dir.DOWN -> Offset(0f, push)
        }
        scope.launch {
            nudge.animateTo(target, tween(70))
            nudge.animateTo(Offset.Zero, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
        }
    }

    val swipe = Modifier.pointerInput(game) {
        var total = Offset.Zero
        var used = false
        detectDragGestures(onDragStart = { total = Offset.Zero; used = false }) { change, amount ->
            change.consume()
            total += amount
            // One move per swipe, made as soon as the finger has clearly picked a direction.
            if (!used && maxOf(abs(total.x), abs(total.y)) > 24.dp.toPx()) {
                used = true
                move(
                    if (abs(total.x) > abs(total.y)) {
                        if (total.x > 0) Dir.RIGHT else Dir.LEFT
                    } else {
                        if (total.y > 0) Dir.DOWN else Dir.UP
                    },
                )
            }
        }
    }

    // Swipes count anywhere on the page. The board sits high, leaving room for the thumb below it.
    Column(Modifier.fillMaxSize().then(swipe).systemBarsPadding()) {
    GameTopBar("2048", onBack)
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
        val wide = maxWidth > maxHeight
        val swipeZone = maxHeight * 0.24f
        val side = (if (wide) minOf(maxHeight, maxWidth - 300.dp, 640.dp)
        else minOf(maxWidth, maxHeight - 160.dp - swipeZone, 560.dp)).coerceAtLeast(200.dp)
        val board: @Composable () -> Unit = {
            BoardView(game, side, Modifier.graphicsLayer {
                translationX = nudge.value.x
                translationY = nudge.value.y
            })
        }
        val scores: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    ScoreCard("Score", game.board.score)
                    GainedLabel(game, Modifier.align(Alignment.TopEnd))
                }
                ScoreCard("Best", game.best)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LumenChip("Undo", false, { if (game.canUndo) { haptics.tick(); game.undo() } },
                    icon = Ph.ArrowCounterClockwise)
                LumenChip("New game", true, { haptics.click(); game.restart() })
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    scores()
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { board() }
            }
        } else {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                scores()
                board()
            }
        }
    }
    }
}

@Composable
private fun ScoreCard(label: String, value: Int) {
    val shown by animateIntAsState(value, tween(250), label = "score")
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.widthIn(min = 108.dp).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$shown", style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/** The points just won, floating up and fading. */
@Composable
private fun GainedLabel(game: State2048, modifier: Modifier) {
    if (game.gained <= 0) return
    key(game.moves) {
        val rise = remember { Animatable(0f) }
        LaunchedEffect(Unit) { rise.animateTo(1f, tween(600, easing = LinearOutSlowInEasing)) }
        Text(
            "+${game.gained}",
            modifier.graphicsLayer {
                translationY = -28.dp.toPx() * rise.value
                alpha = 1f - rise.value
            }.padding(end = 10.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun BoardView(game: State2048, side: Dp, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val gap = side * 0.025f
    val cell = (side - gap * 5) / SIZE_2048
    fun at(index: Int) = gap + (cell + gap) * index

    Box(modifier.size(side).background(colors.surfaceContainer, RoundedCornerShape(side * 0.05f))) {
        repeat(SIZE_2048 * SIZE_2048) { i ->
            Box(
                Modifier.offset(at(i % SIZE_2048), at(i / SIZE_2048)).size(cell)
                    .background(colors.surfaceContainerHigh, RoundedCornerShape(cell * 0.18f)),
            )
        }
        // One list in id order, so a tile keeps its animation when it becomes a ghost.
        (game.ghosts + game.board.tiles).sortedBy { it.id }.forEach { tile ->
            key(tile.id) {
                val x by animateDpAsState(at(tile.col), tween(SLIDE_MS, easing = FastOutSlowInEasing), label = "x")
                val y by animateDpAsState(at(tile.row), tween(SLIDE_MS, easing = FastOutSlowInEasing), label = "y")
                val ghost = tile in game.ghosts
                TileView(
                    tile.value,
                    cell,
                    pop = tile.id in game.merged,
                    grow = tile.id in game.spawned,
                    modifier = Modifier
                        .zIndex(if (ghost) 0f else 1f)
                        .offset { IntOffset(x.toPx().roundToInt(), y.toPx().roundToInt()) },
                )
            }
        }
        if (game.won) Floodlights(Modifier.matchParentSize().zIndex(2f))
        AnimatedVisibility(
            game.won || game.over,
            Modifier.matchParentSize().zIndex(3f),
            enter = fadeIn(tween(400, delayMillis = 300)) + scaleIn(tween(400, delayMillis = 300), 0.92f),
            exit = fadeOut(),
        ) {
            Column(
                Modifier.fillMaxSize()
                    .background(colors.background.copy(alpha = 0.72f), RoundedCornerShape(side * 0.05f)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Text(if (game.won) "You made 2048" else "No moves left",
                    style = MaterialTheme.typography.headlineMedium)
                if (game.won) LumenChip("Keep going", true, game::continuePlaying)
                else if (game.canUndo) LumenChip("Undo", true, game::undo)
                LumenChip("New game", false, game::restart)
            }
        }
    }
}

@Composable
private fun TileView(value: Int, cell: Dp, pop: Boolean, grow: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val scale = remember { Animatable(if (pop) 0f else if (grow) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (scale.value < 1f) {
            // Waits for the slide to arrive before appearing.
            kotlinx.coroutines.delay(SLIDE_MS - 20L)
            if (pop) {
                scale.snapTo(0.8f)
                scale.animateTo(1.16f, tween(90))
            }
            scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
        }
    }
    // 2 is faint, 128 is the full accent, and 2048 shades beyond it.
    val level = log2(value.toFloat())
    val fill = if (level <= 7f) lerp(colors.surfaceContainerHighest, colors.primary, level / 7f)
    else lerp(colors.primary, Color(0xFFFFC857), ((level - 7f) / 4f).coerceAtMost(1f))
    val text = if (fill.luminance() > 0.36f) Color(0xFF14101C) else Color.White
    val shape = RoundedCornerShape(cell * 0.18f)
    val digits = value.toString().length
    val size = with(LocalDensity.current) { (cell * if (digits < 3) 0.44f else 1.25f / (digits + 0.3f)).toSp() }

    Box(
        modifier
            .size(cell)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .shadow(if (level >= 7f) 16.dp else 0.dp, shape, ambientColor = fill, spotColor = fill)
            .background(fill, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$value", color = text, fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = size), maxLines = 1,
        )
    }
}

/** Four beams from the corners sweeping the board, for the win. */
@Composable
private fun Floodlights(modifier: Modifier) {
    val beam = MaterialTheme.colorScheme.primary
    val on = remember { Animatable(0f) }
    LaunchedEffect(Unit) { on.animateTo(1f, tween(900)) }
    val sweep by rememberInfiniteTransition(label = "lights").animateFloat(
        -1f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sweep",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        listOf(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h)).forEachIndexed { i, from ->
            val aim = Offset(w / 2 + sweep * w * 0.3f * if (i % 2 == 0) 1 else -1, h / 2)
            val across = Offset(-(aim.y - from.y), aim.x - from.x) * 0.22f
            val end = from + (aim - from) * 1.5f
            val path = Path().apply {
                moveTo(from.x, from.y)
                lineTo(end.x + across.x, end.y + across.y)
                lineTo(end.x - across.x, end.y - across.y)
                close()
            }
            drawPath(path, Brush.linearGradient(
                listOf(beam.copy(alpha = 0.55f * on.value), Color.Transparent), from, end,
            ))
        }
    }
}
