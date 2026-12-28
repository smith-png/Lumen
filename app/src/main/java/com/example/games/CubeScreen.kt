package com.example.games

import com.example.ui.theme.DmSansFontFamily
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ui.components.LumenChip
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.icons.Ph
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

internal val cubeFaceColors = listOf(
    Color(0xFFF4F4F1), Color(0xFFFFD23C), Color(0xFF25B366),
    Color(0xFF2C6FE0), Color(0xFFE23B36), Color(0xFFFF8A26),
)
internal val cubeBody = Color(0xFF2A2A30)

internal fun cubeTime(millis: Long): String {
    val hundredths = millis / 10
    val seconds = hundredths / 100
    return if (seconds >= 60) "%d:%02d.%02d".format(seconds / 60, seconds % 60, hundredths % 100)
    else "%d.%02d".format(seconds, hundredths % 100)
}

private fun now() = System.currentTimeMillis()

@Composable
internal fun CubeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    var ui by remember { mutableIntStateOf(0) } // the panel redraws when this changes
    var frame by remember { mutableIntStateOf(0) } // the cube redraws when this changes
    val prefs = remember { context.getSharedPreferences("lumen_games", Context.MODE_PRIVATE) }
    val cube = remember {
        CubeController().apply { restore { prefs.getString("cube_$it", null) } }
    }
    fun save() {
        val editor = prefs.edit()
        cube.save().forEach { (key, value) -> editor.putString("cube_$key", value) }
        editor.apply()
    }
    DisposableEffect(cube) {
        cube.onTurn = { haptics.tick() }
        cube.onSolved = { haptics.click() }
        cube.onChange = { ui++; frame++; save() }
        onDispose { save() }
    }
    LaunchedEffect(cube) {
        while (true) {
            if (cube.resting(now())) delay(32L)
            else withFrameMillis { if (cube.update(now())) frame++ }
        }
    }

    val view = LocalView.current
    val awake = ui >= 0 && (cube.phase == Phase.READY || cube.phase == Phase.SOLVING)
    DisposableEffect(view, awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }

    val actions: @Composable () -> Unit = {
        ui // read so that changes show
        val ready = !cube.busy
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Button(
            onClick = {
                haptics.click()
                cube.startScramble(now(), LocalDate.now().toEpochDay())
            },
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().height(52.dp),
            enabled = ready,
        ) {
            Icon(Ph.Shuffle, null)
            Spacer(Modifier.width(8.dp))
            Text("Scramble")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundButton(Ph.ArrowCounterClockwise, "Undo", cube.canUndo) { cube.undo(now()) }
            RoundButton(Ph.Lightbulb, "Teach me", ready, primary = cube.guide) { cube.toggleGuide() }
            RoundButton(Ph.ArrowClockwise, "Reset", ready) { cube.reset(now()) }
        }
        }
    }
    val options: @Composable () -> Unit = {
        ui
        Row(
            Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Picker(cube.kind.label, ScrambleKind.entries, cube.kind, { it.label }, Modifier.weight(1f)) {
                cube.choose(it)
            }
            if (cube.kind == ScrambleKind.PRACTICE) {
                Picker(cube.stage.title, Stage.entries, cube.stage, { it.title }, Modifier.weight(1.4f)) {
                    cube.choose(it)
                }
            }
            if (cube.kind == ScrambleKind.PATTERN) {
                Picker(cube.pattern.label, CubePattern.entries, cube.pattern, { it.label }, Modifier.weight(1.4f)) {
                    cube.choose(it)
                }
            }
        }
    }
    val readout: @Composable () -> Unit = {
        ui
        var clock by remember { mutableLongStateOf(now()) }
        LaunchedEffect(cube.phase) {
            while (cube.phase == Phase.SOLVING) {
                clock = now()
                delay(30L)
            }
        }
        val time = when (cube.phase) {
            Phase.SOLVING -> (clock - cube.startedAt).coerceAtLeast(0L)
            Phase.SOLVED -> cube.finalMs
            else -> 0L
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                cubeTime(time),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = DmSansFontFamily, fontFeatureSettings = "tnum",
                ),
            )
            val hint = cube.hint
            val status = when {
                cube.offCourse -> "Not that one. Tap Undo, or follow the arrow back"
                hint != null -> "Follow the arrow"
                cube.phase == Phase.SCRAMBLING -> "Scrambling"
                cube.phase == Phase.READY -> "The first turn starts the clock"
                cube.phase == Phase.SOLVING -> "${cube.moves} moves"
                cube.phase == Phase.SOLVED ->
                    "Solved in ${cube.moves} moves" + if (cube.assisted) ", assisted" else ""
                else -> "Swipe a layer, or drag outside to look around"
            }
            Text(status, color = MaterialTheme.colorScheme.primary)
            cube.lesson?.let { (lesson, done) ->
                Text(
                    "Stage ${lesson.stage.ordinal + 1} of 7: ${lesson.stage.title}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(lesson.stage.why, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Moves (yellow on top): " + lesson.text.joinToString("  ") + "   $done/${lesson.turns.size}",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                )
                LumenChip("Show me", false, { cube.showMe(now()) })
            }
        }
    }
    val stage: @Composable (Modifier) -> Unit = { modifier ->
        // Not clipped, and drawn under the rest, so the pieces can fly across the whole page.
        Box(modifier.zIndex(-1f)) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(cube) {
                    awaitEachGesture {
                        do {
                            val event = awaitPointerEvent()
                            cube.width = size.width.toFloat()
                            cube.height = size.height.toFloat()
                            event.changes.forEach { change ->
                                val finger = change.id.value
                                val x = change.position.x
                                val y = change.position.y
                                if (change.pressed && !change.previousPressed) cube.down(finger, x, y, now())
                                else if (change.pressed) cube.move(finger, x, y, now())
                                else if (change.previousPressed) cube.up(finger, now())
                                change.consume()
                            }
                            frame++
                        } while (event.changes.any { it.pressed })
                    }
                },
            ) {
                frame // read so that each change redraws
                cube.width = size.width
                cube.height = size.height
                drawCube(cube)
            }
        }
    }

    val topBar: @Composable () -> Unit = {
        GameTopBar("Cube", onBack) {
            Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundButton(Ph.Crosshair, "Recentre", true) { cube.recentre(now()) }
                RoundButton(Ph.Minus, "Zoom out", true) { cube.zoomBy(1 / 1.1f) }
                RoundButton(Ph.Plus, "Zoom in", true) { cube.zoomBy(1.1f) }
            }
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
    topBar()
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        val wide = maxWidth > maxHeight
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        options()
                        readout()
                        actions()
                    }
                    stage(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                options()
                stage(Modifier.weight(1f).fillMaxWidth())
                // Capped so that a long lesson scrolls instead of squeezing the cube.
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    readout()
                }
                actions()
            }
        }
    }
    }
}

@Composable
private fun <T> Picker(
    current: String,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        FilledTonalButton({ open = true }, Modifier.fillMaxWidth().height(52.dp)) {
            Text(current, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("▾")
        }
        DropdownMenu(open, { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label(choice),
                            color = if (choice == selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    onClick = {
                        open = false
                        onPick(choice)
                    },
                )
            }
        }
    }
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FilledIconButton(
        onClick,
        Modifier.size(48.dp),
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (primary) colors.primary else colors.surfaceContainer,
            contentColor = if (primary) colors.onPrimary else colors.onSurface,
        ),
    ) { Icon(icon, label) }
}

private fun path(points: FloatArray) = Path().apply {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    close()
}

private fun DrawScope.drawCube(cube: CubeController) {
    val camera = cube.camera()
    val unit = camera.scale
    val hint = cube.hint
    val pulse = (now() % 1200L) / 1200f
    val pieces = cube.lesson?.first?.pieces.orEmpty()
    // The squares on the pieces this lesson is about.
    val marked = if (pieces.isEmpty()) emptySet() else cube.cube.stickers.groupBy { it.p.joinToString() }.values
        .filter { piece -> piece.map { it.color }.toSet() in pieces }.flatten().toSet()
    val beat = 0.5f + 0.5f * sin(pulse * 6.283f)
    val shapes = if (cube.burst >= 0f) {
        burstShapes(camera, cube.cube, cube::spread)
    } else {
        cubeShapes(camera, cube.cube, cube.turning, cube.angle, cube::glow, marked)
    }
    // A soft shadow below, so the cube seems to float.
    val floor = Offset(size.width / 2, size.height / 2 + unit * 2.9f)
    val spread = unit * 2.6f
    scale(1f, 0.18f, floor) {
        drawCircle(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent), floor, spread),
            spread, floor,
        )
    }
    shapes.forEach { shape ->
        val base = if (shape.color < 0) cubeBody else cubeFaceColors[shape.color]
        var lit = Color(
            (base.red * shape.light).coerceAtMost(1f),
            (base.green * shape.light).coerceAtMost(1f),
            (base.blue * shape.light).coerceAtMost(1f),
        )
        if (shape.glow > 0f) lit = lerp(lit, Color.White, shape.glow)
        val outline = path(shape.points)
        drawPath(outline, lit)
        if (shape.marked) {
            // Dark under white reads on every sticker colour.
            drawPath(outline, Color.Black, style = Stroke(unit * 0.14f, join = StrokeJoin.Round))
            drawPath(outline, Color.White, style = Stroke(unit * (0.05f + 0.04f * beat), join = StrokeJoin.Round))
        }
    }
    if (hint != null && cube.turning == null) {
        // Glides along the turn, fades out, and starts again while unseen.
        val cycle = (now() % 1600L) / 1600f
        val left = 1f - (cycle / 0.8f).coerceAtMost(1f)
        val fade = minOf(cycle / 0.15f, (0.9f - cycle) / 0.2f).coerceIn(0f, 1f)
        val points = hintArrow(camera, hint, 1f - left * left * left)
        val dark = Color.Black.copy(alpha = fade)
        val light = Color.White.copy(alpha = fade)
        val line = Path().apply {
            moveTo(points[0][0], points[0][1])
            points.drop(1).forEach { lineTo(it[0], it[1]) }
        }
        val tip = points.last()
        val back = points[points.size - 3]
        val dx = tip[0] - back[0]
        val dy = tip[1] - back[1]
        val length = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
        val head = unit * 0.45f
        val forward = Offset(dx / length, dy / length) * head
        val across = Offset(-forward.y, forward.x) * 0.7f
        val end = Offset(tip[0], tip[1])
        val arrow = Path().apply {
            val point = end + forward
            moveTo(point.x, point.y)
            lineTo((end + across).x, (end + across).y)
            lineTo((end - across).x, (end - across).y)
            close()
        }
        // A dark edge keeps the arrow readable over every sticker colour.
        drawPath(line, dark, style = Stroke(unit * 0.2f, cap = StrokeCap.Round))
        drawPath(arrow, dark, style = Stroke(unit * 0.08f, join = StrokeJoin.Round))
        drawPath(line, light, style = Stroke(unit * 0.11f, cap = StrokeCap.Round))
        drawPath(arrow, light)
    }
    if (cube.celebration >= 0f) confetti(cube.celebration)
}

private fun DrawScope.confetti(progress: Float) {
    val random = Random(7)
    val reach = size.minDimension
    repeat(140) { i ->
        val direction = random.nextFloat() * 6.283f
        val speed = reach * (0.25f + random.nextFloat() * 0.55f)
        val x = center.x + cos(direction) * speed * progress
        val y = center.y + sin(direction) * speed * progress + reach * 0.7f * progress * progress
        rotate(direction * 57f + progress * 720f, Offset(x, y)) {
            drawRect(
                cubeFaceColors[i % cubeFaceColors.size].copy(alpha = (2f - 2f * progress).coerceIn(0f, 1f)),
                Offset(x, y),
                Size(9.dp.toPx(), 5.dp.toPx()),
            )
        }
    }
}
