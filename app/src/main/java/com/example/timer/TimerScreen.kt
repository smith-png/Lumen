package com.example.timer

import androidx.compose.foundation.border
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.example.ui.components.PageTitle
import com.example.ui.components.PageHeader
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.graphics.Brush
import com.example.ui.components.AppMenuButton
import com.example.ui.components.MenuLock
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.app.Activity
import android.content.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.screens.AlarmSection
import com.example.ui.screens.ClockSection
import com.example.ui.screens.PomodoroSection
import com.example.ui.screens.TimerSection
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenTheme
import android.text.format.DateFormat
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.LumenChip
import com.example.ui.components.rememberLumenHaptics
import androidx.compose.animation.core.snap
import com.example.ui.components.LumenDialog
import com.example.ui.icons.Ph
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** Time left, rounded up. Capped at the saved value, because [now] can be slightly old right after Start. */
private fun remaining(endAt: Long, saved: Long, now: Long) =
    if (endAt > 0L) (endAt - now).coerceIn(0L, saved) else saved

private fun clockText(millis: Long): String {
    val s = (millis + 999) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    else "%02d:%02d".format(s / 60, s % 60)
}

private fun lengthLabel(millis: Long): String {
    val s = millis / 1000
    return listOfNotNull(
        (s / 3600).takeIf { it > 0 }?.let { "$it h" },
        (s / 60 % 60).takeIf { it > 0 }?.let { "$it min" },
        (s % 60).takeIf { it > 0 }?.let { "$it s" },
    ).joinToString(" ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimeScreen(start: Int, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    var mode by rememberSaveable { mutableIntStateOf(start) } // 0 Pomodoro, 1 Timer, 2 Clock
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            Pomodoro.finishIfDue(context)
            CountdownTimer.finishIfDue(context)
            delay(200L)
        }
    }
    val scene = Scene.entries.getOrElse(TimerPrefs.scene) { Scene.OFF }
    var immersive by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var showAlarms by rememberSaveable { mutableStateOf(false) }
    BackHandler(immersive) { immersive = false }
    // Timer stays awake while counting; Clock and immersive view stay awake while open.
    val view = LocalView.current
    val awake = immersive || mode == 2 || (mode == 1 && TimerPrefs.keepAwake && CountdownTimer.endAt > 0L)
    DisposableEffect(view, awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }

    DisposableEffect(view, immersive) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        if (immersive) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        MenuLock.locked = immersive
        onDispose {
            MenuLock.locked = false
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val titles = listOf("Pomodoro", "Timer", "Clock")
    var picking by remember { mutableStateOf(false) }
    val viewChips: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LumenChip("Scene", false, { picking = true })
            val counting = (mode == 0 && Pomodoro.endAt > 0L) || (mode == 1 && CountdownTimer.endAt > 0L)
            if (counting) LumenChip("Float", false, { TimerBubbleService.float(context) })
            FilledTonalIconButton({ immersive = true }, Modifier.size(48.dp).semantics { contentDescription = "Immersive" }) {
                Text("\u26F6", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
    // Outside SceneTheme on purpose: the panel follows the app theme, like the menu.
    if (picking) ScenePicker(scene) { picking = false }

    // 0 is the normal screen, 1 is immersive. Reversing mid-way carries on from the current value.
    val progress by animateFloatAsState(
        if (immersive) 1f else 0f,
        tween(if (immersive) 450 else 350, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
        label = "immersive",
    )
    var upPull by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(upPull >= 1f) { if (upPull >= 1f) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    val dialBounds = remember { mutableStateOf<Rect?>(null) }
    var rootAt by remember { mutableStateOf(Offset.Zero) }
    val resting by remember { derivedStateOf { progress == 0f } }
    val covered by remember { derivedStateOf { progress == 1f } }
    // Off stays Off: borrowing another scene's colours here made the screen flash.
    val off = scene == Scene.OFF
    val lightBase = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val lightBars = when (scene) {
        Scene.OFF -> lightBase
        Scene.DAWN -> true
        Scene.DUSK -> false
        Scene.MOUNTAIN -> true
        Scene.NIGHT, Scene.CITY, Scene.OCEAN, Scene.AURORA -> false
    }
    SideEffect {
        (view.context as? Activity)?.window?.let {
            val bars = WindowCompat.getInsetsController(it, view)
            bars.isAppearanceLightStatusBars = lightBars
            bars.isAppearanceLightNavigationBars = lightBars
        }
    }
    val slide: (Float, Float) -> Modifier = { x, y ->
        Modifier.graphicsLayer {
            alpha = 1f - progress
            translationX = size.width * x * progress
            translationY = size.height * y * progress
        }
    }

    LaunchedEffect(CountdownTimer.held) {
        if (CountdownTimer.held) {
            kotlinx.coroutines.delay(1_200)
            CountdownTimer.held = false
        }
    }

    SceneTheme(scene) {
    CompositionLocalProvider(LocalImmersiveProgress provides { progress }) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    Crossfade(scene, animationSpec = tween(300), label = "scene") { shownScene ->
    if (shownScene != Scene.OFF) {
        val sunAt = {
            val time = System.currentTimeMillis()
            when (mode) {
                0 -> 1f - remaining(Pomodoro.endAt, Pomodoro.left, time).toFloat() / Pomodoro.total()
                1 -> if (CountdownTimer.held) 1f else 1f - remaining(CountdownTimer.endAt, CountdownTimer.left, time).toFloat() / CountdownTimer.total
                else -> Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalTime()
                    .toNanoOfDay() / 86_400e9f
            }
        }
        SceneBackground(shownScene, sunAt, Modifier.fillMaxSize(), clock = mode == 2)
    }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { rootAt = it.positionInRoot() }) {
    AnimatedVisibility(
        upPull > 0f && !immersive,
        Modifier.align(Alignment.BottomCenter).zIndex(1f).navigationBarsPadding().padding(bottom = 32.dp),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut(),
    ) { PullHint(upPull >= 1f, upPull, "\u2191 Swipe up for immersive", "Release to enter") }
    // Stays composed under the immersive view, so the ticks and digit positions survive.
    BoxWithConstraints(
        Modifier.fillMaxSize()
            // The bottom inset is applied inside each layout, so scrolling content reaches the screen edge.
            .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.only(androidx.compose.foundation.layout.WindowInsetsSides.Top + androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))
            .graphicsLayer { alpha = if (covered) 0f else 1f }
            .then(if (immersive) Modifier else Modifier.swipeUp({ upPull = it }) { immersive = true })
            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        val wide = maxWidth >= 720.dp
        val roomyHeader = maxWidth >= 960.dp
        val tabs: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                titles.forEachIndexed { i, label -> LumenChip(label, mode == i, { mode = i }) }
            }
        }
        val header: @Composable () -> Unit = {
            PageHeader(
                titles[mode], slide(0f, -2f),
                titleContent = {
                    AnimatedContent(titles[mode], transitionSpec = { modeChange() }, label = "title") { PageTitle(it) }
                },
            ) {
                if (wide) {
                    if (roomyHeader) {
                        viewChips()
                        Spacer(Modifier.width(24.dp))
                    }
                    tabs()
                }
                Spacer(Modifier.width(8.dp))
                IconButton({ settingsOpen = true }) { Icon(Ph.GearSix, "${titles[mode]} settings") }
            }
        }
        val clockSide: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LumenChip("Calendar", !showAlarms, { showAlarms = false })
                LumenChip("Alarms", showAlarms, { showAlarms = true })
            }
            AnimatedContent(showAlarms, transitionSpec = { modeChange() }, label = "clockSide") { alarms ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (alarms) AlarmsPanel(context)
                    else PanelCard("Calendar") { CalendarCard(today(now)) }
                }
            }
        }
        if (wide) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.only(androidx.compose.foundation.layout.WindowInsetsSides.Bottom))) {
            header()
            Column(
                Modifier.weight(1f).padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!roomyHeader) {
                    Row(slide(0f, -3f), verticalAlignment = Alignment.CenterVertically) { viewChips() }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        val dial = minOf(maxWidth, maxHeight, 560.dp)
                        AnimatedContent(
                            mode,
                            Modifier.graphicsLayer { alpha = 1f - progress },
                            transitionSpec = { modeChange() },
                            contentAlignment = Alignment.Center,
                            label = "face",
                        ) { m ->
                            // Only the incoming face may report where the immersive copy starts.
                            val spare = remember { mutableStateOf<Rect?>(null) }
                            val bounds = if (m == mode) dialBounds else spare
                            when (m) {
                                0 -> PomodoroDial(now, dial, scene, resting, bounds)
                                1 -> TimerDial(context, now, dial, scene, resting, bounds)
                                else -> ClockFace(context, now, scene, dial, resting, bounds)
                            }
                        }
                    }
                    Surface(
                        slide(1.15f, 0f).width(380.dp).fillMaxHeight(),
                        shape = RoundedCornerShape(32.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        val scroll = rememberScrollState()
                        val edge = MaterialTheme.colorScheme.surfaceContainerLow
                        Box {
                            Column(
                                Modifier.verticalScroll(scroll).fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AnimatedContent(
                                    mode,
                                    transitionSpec = {
                                        val from = if (targetState > initialState) 1 else -1
                                        (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { from * it / 4 } +
                                            fadeIn(tween(260, delayMillis = 60))) togetherWith
                                            (slideOutHorizontally(tween(160)) { -from * it / 6 } + fadeOut(tween(120))) using
                                            SizeTransform(clip = false)
                                    },
                                    label = "panel",
                                ) { m ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        when (m) {
                                            0 -> PomodoroPanel(context, now)
                                            1 -> TimerPanel(context)
                                            else -> clockSide()
                                        }
                                    }
                                }
                            }
                            // A soft edge says there is more below, instead of a hard cut.
                            if (scroll.canScrollForward) {
                                Box(
                                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp)
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, edge))),
                                )
                            }
                        }
                    }
                }
            }
            }
        } else {
            Column(slide(0f, 0f).fillMaxSize().verticalScroll(rememberScrollState())) {
            header()
            Column(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.only(androidx.compose.foundation.layout.WindowInsetsSides.Bottom)).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                tabs()
                viewChips()
                AnimatedContent(mode, transitionSpec = { modeChange() }, label = "page") { m ->
                    val spare = remember { mutableStateOf<Rect?>(null) }
                    val bounds = if (m == mode) dialBounds else spare
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        when (m) {
                            0 -> { PomodoroDial(now, 340.dp, scene, resting, bounds); PomodoroPanel(context, now) }
                            1 -> { TimerDial(context, now, 340.dp, scene, resting, bounds); TimerPanel(context) }
                            else -> {
                                ClockFace(context, now, scene, 340.dp, resting, bounds)
                                Column(
                                    Modifier.widthIn(max = 420.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) { clockSide() }
                            }
                        }
                    }
                }
            }
            }
        }
    }
    if (!resting) {
        if (off) {
            val base = MaterialTheme.colorScheme.background
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress }.background(base))
        }
        ImmersiveView(context, mode, now, scene, { progress }, dialBounds, rootAt,
            { mode = it }) { immersive = false }
    }
    }
    }
    }
    if (settingsOpen) TimeSettingsDialog(mode) { settingsOpen = false }
}

/** Only the current tab's settings, plus the alarm's, over the time page. */
@Composable
private fun TimeSettingsDialog(mode: Int, onDismiss: () -> Unit) {
    val height = LocalConfiguration.current.screenHeightDp
    val (motion, close) = com.example.ui.components.rememberDialogMotion()
    Dialog({ close(onDismiss) }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            motion.padding(24.dp).widthIn(max = 560.dp).fillMaxWidth()
                .heightIn(max = (height - 80).coerceAtLeast(240).dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column {
                Row(
                    Modifier.padding(start = 24.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val title = listOf("Pomodoro", "Timer", "Clock")[mode]
                    Text("$title settings", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton({ close(onDismiss) }) { Icon(Ph.X, "Close settings") }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
                    when (mode) {
                        0 -> PomodoroSection()
                        1 -> TimerSection()
                        else -> ClockSection()
                    }
                    Text(
                        "Alarm sound and behaviour",
                        Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    AlarmSection()
                }
            }
        }
    }
}

private val LocalImmersiveProgress = compositionLocalOf<() -> Float> { { 0f } }

/** The next tab grows in as the last one fades. */
private fun AnimatedContentTransitionScope<*>.modeChange(): ContentTransform =
    (fadeIn(tween(260, delayMillis = 60)) +
        scaleIn(spring(stiffness = Spring.StiffnessMediumLow), initialScale = 0.94f)) togetherWith
        fadeOut(tween(120)) using SizeTransform(clip = false)

private val themes = listOf("System", "Light", "Dark")

/** Cycles System, Light and Dark. */
@Composable
private fun ThemeChip(onUsed: () -> Unit = {}) {
    val context = LocalContext.current.applicationContext
    val mode = AccentStore.themeMode
    LumenChip("Theme: $mode", false, {
        AccentStore.setTheme(context, themes[(themes.indexOf(mode) + 1) % themes.size])
        onUsed()
    }, icon = Ph.Sun)
}

/** Big digits that grow out of the dial. Tap to show or hide the buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImmersiveView(
    context: Context,
    mode: Int,
    now: Long,
    scene: Scene,
    progress: () -> Float,
    dialBounds: State<Rect?>,
    rootAt: Offset,
    onMode: (Int) -> Unit,
    onExit: () -> Unit,
) {
    var controls by rememberSaveable { mutableStateOf(true) }
    var used by remember { mutableIntStateOf(0) } // a button press restarts the hide delay
    LaunchedEffect(controls, used) {
        if (controls) {
            delay(3000L)
            controls = false
        }
    }
    val running = if (mode == 0) Pomodoro.endAt > 0L else CountdownTimer.endAt > 0L
    val text = when (mode) {
        0 -> clockText(remaining(Pomodoro.endAt, Pomodoro.left, now))
        1 -> clockText(if (CountdownTimer.held) 0L else remaining(CountdownTimer.endAt, CountdownTimer.left, now))
        else -> clockNow(context, now)
    }
    val exit by rememberUpdatedState(onExit)
    // A long, deliberate pull that starts below the status bar area. The digits follow the
    // finger and a label says when letting go will leave.
    val haptics = rememberLumenHaptics()
    var pull by remember { mutableFloatStateOf(0f) }
    var limit by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(pull, if (dragging) snap() else spring(), label = "pull")
    val ready = pull >= limit
    LaunchedEffect(ready) { if (ready) haptics.tick() }
    val swipeDown = Modifier.pointerInput(Unit) {
        var armed = false
        detectVerticalDragGestures(
            onDragStart = {
                armed = it.y > 64.dp.toPx()
                limit = maxOf(160.dp.toPx(), size.height * 0.25f)
                pull = 0f
                dragging = armed
            },
            onDragEnd = {
                val leave = armed && pull >= limit
                dragging = false
                pull = 0f
                if (leave) exit()
            },
            onDragCancel = { dragging = false; pull = 0f },
        ) { _, amount -> if (armed) pull = (pull + amount).coerceAtLeast(0f) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().then(swipeDown).clickable(interactionSource = null, indication = null) { controls = !controls }) {
        val byWidth = maxWidth * 0.9f / clockEms(text)
        val size = with(LocalDensity.current) { minOf(byWidth, maxHeight * 0.6f).toSp() }
        val flip = mode == 2 && scene == Scene.OFF && TimerPrefs.clockStyle == "Flip"
        val follow = Modifier.graphicsLayer {
            translationY = shown * 0.4f
            alpha = 1f - 0.5f * (shown / limit).coerceIn(0f, 1f)
        }
        val grow = Modifier.align(Alignment.Center).then(follow).wrapContentSize(unbounded = true).graphicsLayer {
            val p = progress()
            // Plain clock digits have no matching face to grow from, so they only fade in.
            val from = dialBounds.value.takeIf { mode != 2 || flip }
            if (from == null) {
                alpha = p
            } else {
                val full = constraints
                val start = from.width / this.size.width
                scaleX = start + (1f - start) * p
                scaleY = scaleX
                translationX = (from.center.x - rootAt.x - full.maxWidth / 2f) * (1f - p)
                translationY = (from.center.y - rootAt.y - full.maxHeight / 2f) * (1f - p)
            }
        }
        if (flip) {
            FlipCards(context, now, minOf((maxWidth * 0.94f - FlipGap) / 2, maxHeight * 0.7f), grow)
        } else {
            ClockDigits(text, size, scene, grow)
        }
        AnimatedVisibility(
            dragging && pull > 0f,
            // Moved here, not on the pill, so that the fade cannot clip it as it travels.
            Modifier.align(Alignment.TopCenter).padding(top = 96.dp)
                .graphicsLayer { translationY = shown.coerceAtMost(limit) * 0.3f },
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PullHint(ready, (pull / limit).coerceIn(0f, 1f), "\u2193 Swipe down to exit", "Release to exit")
        }
        AnimatedVisibility(
            controls,
            Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
        ) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility).padding(12.dp)
                    .graphicsLayer { alpha = ((progress() - 0.5f) * 2f).coerceIn(0f, 1f) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(48.dp)) // balances the close button
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("Clock", "Timer", "Pomodoro").zip(listOf(2, 1, 0)).forEach { (label, target) ->
                            LumenChip(label, mode == target, { used++; onMode(target) })
                        }
                    }
                }
                FilledTonalIconButton(onExit, Modifier.size(48.dp)) { Icon(Ph.X, "Exit immersive") }
            }
        }
        AnimatedVisibility(
            controls,
            Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            FlowRow(
                Modifier.windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility).padding(24.dp)
                    .graphicsLayer { alpha = ((progress() - 0.5f) * 2f).coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mode != 2) LumenChip(if (running) "Pause" else "Start", false, {
                    used++
                    if (mode == 0) { if (running) Pomodoro.pause(context) else Pomodoro.start(context) }
                    else { if (running) CountdownTimer.pause(context) else CountdownTimer.start(context) }
                })
                LumenChip("Scene: ${scene.label}", false, {
                    used++
                    TimerPrefs.updateScene((scene.ordinal + 1) % Scene.entries.size)
                })
                ThemeChip { used++ }
            }
        }
    }
}

private fun today(now: Long) = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()

/** Sixty ticks around the digits; the lit ones show how much is left. */
@Composable
private fun Dial(fraction: Float, accent: Color, size: Dp, content: @Composable ColumnScope.() -> Unit) {
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.sizeIn(maxWidth = size, maxHeight = size).fillMaxWidth().aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        val expand = LocalImmersiveProgress.current
        val ticks = ceil(60 * fraction.coerceIn(0f, 1f))
        val lit = remember { Animatable(0f) }
        LaunchedEffect(ticks) { lit.animateTo(ticks, spring(stiffness = Spring.StiffnessLow)) }
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            scaleX = 1f + 0.12f * expand()
            scaleY = scaleX
        }) {
            repeat(60) { i ->
                val length = this.size.width * if (i % 5 == 0) 0.055f else 0.03f
                rotate(i * 6f) {
                    drawLine(
                        lerp(track, accent, (lit.value - i).coerceIn(0f, 1f)),
                        Offset(center.x, 2.dp.toPx()),
                        Offset(center.x, 2.dp.toPx() + length),
                        3.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/** The dial's digits. Hidden while the immersive copy is moving, and remembers where they sit. */
@Composable
private fun Digits(text: String, dial: Dp, scene: Scene, resting: Boolean, bounds: MutableState<Rect?>) {
    // Sized from the dial, so tablets get big digits; hours need a smaller size to fit.
    val size = with(LocalDensity.current) { (dial * if (text.length > 5) 0.22f else 0.285f).toSp() }
    ClockDigits(
        text,
        size,
        scene,
        Modifier
            .onGloballyPositioned {
                bounds.value = Rect(it.positionInRoot(), it.size.toSize())
            }
            .graphicsLayer { alpha = if (resting) 1f else 0f },
    )
}

@Composable
private fun Controls(running: Boolean, onToggle: () -> Unit, onReset: () -> Unit, onSkip: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        FilledTonalIconButton(onReset, Modifier.size(56.dp)) { Icon(Ph.ArrowCounterClockwise, "Reset") }
        val corner by animateDpAsState(
            if (running) 28.dp else 44.dp,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "corner",
        )
        // A bouncy spring can overshoot, and a corner must never go negative.
        FilledIconButton(onToggle, Modifier.size(88.dp), shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))) {
            AnimatedContent(
                running,
                transitionSpec = { (scaleIn(initialScale = 0.5f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.5f) + fadeOut()) },
                label = "play",
            ) { on ->
                Icon(if (on) Ph.PauseFill else Ph.PlayFill, if (on) "Pause" else "Start", Modifier.size(38.dp))
            }
        }
        if (onSkip != null) {
            FilledTonalIconButton(onSkip, Modifier.size(56.dp)) { Icon(Ph.SkipForwardFill, "Skip") }
        } else {
            Spacer(Modifier.size(56.dp)) // keeps Play centred
        }
    }
}

@Composable
private fun phaseAccent() =
    if (Pomodoro.phase == Phase.FOCUS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

@Composable
private fun PomodoroDial(now: Long, size: Dp, scene: Scene, resting: Boolean, bounds: MutableState<Rect?>) {
    val left = remaining(Pomodoro.endAt, Pomodoro.left, now)
    val accent = phaseAccent()
    Dial(left.toFloat() / Pomodoro.total(), accent, size) {
        Digits(clockText(left), size, scene, resting, bounds)
        Text(Pomodoro.phase.label, color = accent, style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PomodoroPanel(context: Context, now: Long) {
    val colors = MaterialTheme.colorScheme
    val running = Pomodoro.endAt > 0L

    PanelCard("Phase") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Phase.values().forEach { p ->
                LumenChip(p.label, Pomodoro.phase == p, { Pomodoro.set(context, p) })
            }
        }
    }
    Controls(
        running,
        { if (running) Pomodoro.pause(context) else Pomodoro.start(context) },
        { Pomodoro.set(context, Pomodoro.phase) },
        { Pomodoro.advance(context) },
    )
    PanelCard("Presets") {
        FocusPresetChips(context)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(25, 5, 15), Triple(50, 10, 20)).forEach { (focus, short, long) ->
                LumenChip(
                    "$focus / $short",
                    TimerPrefs.focusMin == focus && TimerPrefs.shortMin == short,
                    {
                        TimerPrefs.updateLengths(focus, short, long)
                        Pomodoro.set(context, Phase.FOCUS)
                    },
                )
            }
        }
    }
    // All stay lit through the long break they earned.
    val total = TimerPrefs.sessions
    val lit = if (Pomodoro.phase == Phase.LONG && Pomodoro.done > 0 && Pomodoro.done % total == 0) total
        else Pomodoro.done % total
    PanelCard("Progress") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(total) { i ->
                val dot by animateColorAsState(
                    if (i < lit) colors.primary else colors.surfaceContainerHighest, tween(500), label = "dot")
                Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
            }
        }
        Text("Focus sessions completed: " + Pomodoro.done, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun TimerDial(
    context: Context,
    now: Long,
    size: Dp,
    scene: Scene,
    resting: Boolean,
    bounds: MutableState<Rect?>,
) {
    val running = CountdownTimer.endAt > 0L
    val left = if (CountdownTimer.held) 0L else remaining(CountdownTimer.endAt, CountdownTimer.left, now)
    val accent = MaterialTheme.colorScheme.primary
    var editing by rememberSaveable { mutableStateOf(false) }

    Dial(left.toFloat() / CountdownTimer.total, accent, size) {
        Box(Modifier.clickable(enabled = !running, onClickLabel = "Set time") { editing = true }) {
            Digits(clockText(left), size, scene, resting, bounds)
        }
        val steps = CountdownTimer.steps.size
        Text(
            if (steps == 0) lengthLabel(CountdownTimer.total)
            else "${CountdownTimer.sequence} ${CountdownTimer.step + 1}/$steps",
            color = accent, style = MaterialTheme.typography.titleMedium)
    }
    if (editing) TimeEntry(context) { editing = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerPanel(context: Context) {
    val running = CountdownTimer.endAt > 0L
    var editing by rememberSaveable { mutableStateOf(false) }

    Controls(
        running,
        { if (running) CountdownTimer.pause(context) else CountdownTimer.start(context) },
        {
            val name = CountdownTimer.sequence
            val saved = Presets.timers.firstOrNull { it.name == name }
            if (saved != null) CountdownTimer.load(context, saved) else CountdownTimer.set(context)
        },
    )
    // Changing the length restarts a running timer, so these are off while it counts.
    AnimatedVisibility(!running, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val step = TimerPrefs.stepMin
        PanelCard("Adjust") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LumenChip("- $step min", false, { CountdownTimer.set(context, CountdownTimer.total - step * 60_000L) })
                LumenChip("+ $step min", false, { CountdownTimer.set(context, CountdownTimer.total + step * 60_000L) })
            }
        }
        PanelCard("My timers") { TimerSequenceChips(context) }
        PanelCard("Quick presets") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TimerPrefs.presets.forEach { m ->
                    LumenChip(lengthLabel(m * 60_000L), CountdownTimer.total == m * 60_000L,
                        { CountdownTimer.set(context, m * 60_000L) })
                }
            }
        }
        PanelCard("Custom") {
            LumenChip("Set time", false, { editing = true }, icon = Ph.PencilSimple)
        }
    }
    }
    if (editing) TimeEntry(context) { editing = false }
}

/** Typed hours, minutes and seconds. */
@Composable
private fun TimeEntry(context: Context, onDismiss: () -> Unit) {
    val start = CountdownTimer.total / 1000
    var h by rememberSaveable { mutableStateOf((start / 3600).toString()) }
    var m by rememberSaveable { mutableStateOf((start / 60 % 60).toString()) }
    var sec by rememberSaveable { mutableStateOf((start % 60).toString()) }
    val millis = ((h.toLongOrNull() ?: 0L) * 3600 + (m.toLongOrNull() ?: 0L) * 60 + (sec.toLongOrNull() ?: 0L)) * 1000

    LumenDialog(
        title = "Set time",
        confirmLabel = "Set",
        onConfirm = { CountdownTimer.set(context, millis); onDismiss() },
        onDismiss = onDismiss,
        confirmEnabled = millis > 0,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("Hours", h, Modifier.weight(1f)) { h = it }
            TimeField("Minutes", m, Modifier.weight(1f)) { m = it }
            TimeField("Seconds", sec, Modifier.weight(1f)) { sec = it }
        }
    }
}

@Composable
private fun TimeField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { text -> onChange(text.filter { it.isDigit() }.take(2)) },
        modifier.onFocusChanged { if (it.isFocused && value == "0") onChange("") },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

private val FlipGap = 16.dp

/** Hours and minutes on two cards, with the date, AM/PM and seconds in their corners. */
@Composable
private fun FlipCards(context: Context, now: Long, card: Dp, modifier: Modifier = Modifier) {
    val date = Date(now)
    val is24 = TimerPrefs.is24(context)
    fun part(pattern: String) = DateFormat.format(pattern, date).toString()
    val size = with(LocalDensity.current) { (card * 0.065f).toSp() }
    val style = MaterialTheme.typography.titleMedium.copy(fontSize = size, lineHeight = size)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val inset = card * 0.06f

    @Composable
    fun BoxScope.Label(text: String, at: Alignment) =
        Text(text, Modifier.align(at).padding(inset), color = color, style = style, maxLines = 1)

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(FlipGap)) {
        Box {
            FlipCard(part(if (is24) "HH" else "hh"), card)
            if (TimerPrefs.showDate) Label(part("dd/MM/yy"), Alignment.TopCenter)
            if (!is24) Label(part("a").uppercase(), Alignment.BottomStart)
        }
        Box {
            FlipCard(part("mm"), card)
            if (TimerPrefs.showDate) Label(part("EEEE"), Alignment.TopCenter)
            if (TimerPrefs.seconds) Label(part("ss"), Alignment.BottomEnd)
        }
    }
}

/** The flip clock as large as its space allows. */
@Composable
private fun FlipClock(context: Context, now: Long, modifier: Modifier) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FlipCards(context, now, minOf((maxWidth - FlipGap) / 2, maxHeight, 420.dp), modifier)
    }
}

private fun clockNow(context: Context, now: Long): String {
    val hours = if (TimerPrefs.is24(context)) "HH" else "h"
    val pattern = if (TimerPrefs.seconds) "$hours:mm:ss" else "$hours:mm"
    return DateFormat.format(pattern, Date(now)).toString()
}

/** The Clock tab's face, in the chosen style. */
@Composable
private fun ClockFace(
    context: Context,
    now: Long,
    scene: Scene,
    size: Dp,
    resting: Boolean,
    bounds: MutableState<Rect?>,
) {
    if (TimerPrefs.clockStyle == "Flip") {
        // With Off, these cards are what grows to full screen, so hide them while the copy moves.
        FlipClock(context, now, Modifier
            .onGloballyPositioned { bounds.value = Rect(it.positionInRoot(), it.size.toSize()) }
            .graphicsLayer { alpha = if (resting || scene != Scene.OFF) 1f else 0f })
        return
    }
    val text = clockNow(context, now)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val digits = with(LocalDensity.current) { (size * 0.9f / clockEms(text)).toSp() }
        ClockDigits(text, digits, scene)
        if (TimerPrefs.showDate) {
            Text(
                DateFormat.format("EEEE, d MMMM", Date(now)).toString(),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

/** One titled group in the side panel. */
@Composable
private fun PanelCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

/** The card that follows a pull, and says when letting go will act. */
@Composable
private fun PullHint(ready: Boolean, part: Float, idle: String, armed: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (ready) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (ready) colors.onPrimary else colors.onSurface,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(if (ready) armed else idle, style = MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(
                progress = { part },
                modifier = Modifier.width(120.dp),
                color = if (ready) colors.onPrimary else colors.primary,
                trackColor = colors.outlineVariant,
                drawStopIndicator = {},
            )
        }
    }
}

/** A deliberate upward pull, acted on at release. A scrolling page has to reach its end first. */
@Composable
private fun Modifier.swipeUp(onPull: (Float) -> Unit, onSwipe: () -> Unit): Modifier {
    val action by rememberUpdatedState(onSwipe)
    val report by rememberUpdatedState(onPull)
    val limit = with(LocalDensity.current) { 120.dp.toPx() }
    val pull = remember { floatArrayOf(0f) }
    fun add(dy: Float) {
        pull[0] = (pull[0] - dy).coerceIn(0f, limit)
        report(pull[0] / limit)
    }
    fun end(act: Boolean) {
        val go = act && pull[0] >= limit
        pull[0] = 0f
        report(0f)
        if (go) action()
    }
    val leftover = remember(limit) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Pulling back down cancels before the page scrolls.
                if (source == NestedScrollSource.UserInput && available.y > 0f && pull[0] > 0f) {
                    add(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f) add(available.y)
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                end(true)
                return Velocity.Zero
            }
        }
    }
    return nestedScroll(leftover).pointerInput(limit) {
        detectVerticalDragGestures(
            onDragStart = { end(false) },
            onDragEnd = { end(true) },
            onDragCancel = { end(false) },
        ) { _, dy -> add(dy) }
    }
}

/** Scenes, styled like the menu: a side panel on a tablet, a bottom sheet on a phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScenePicker(current: Scene, onDone: () -> Unit) {
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
    val accent = MaterialTheme.colorScheme.primary
    val rows: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        Text(
            "Scene", Modifier.padding(24.dp, 20.dp),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
        )
        HorizontalDivider(Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f, fill = wide).verticalScroll(rememberScrollState()).padding(12.dp)) {
            Scene.entries.forEach { s ->
                NavigationDrawerItem(
                    label = { Text(s.label, style = MaterialTheme.typography.titleMedium) },
                    icon = { SceneSwatch(s) },
                    selected = s == current,
                    onClick = { TimerPrefs.updateScene(s.ordinal) },
                    modifier = if (s == current) {
                        Modifier.border(1.dp, accent, androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    } else {
                        Modifier
                    },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = accent.copy(alpha = 0.14f),
                        selectedTextColor = accent,
                    ),
                )
            }
        }
        com.example.ui.components.ThemeSwitch()
    }
    if (wide) {
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false)) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().clickable(onClick = onDone))
                androidx.compose.animation.AnimatedVisibility(
                    shown, Modifier.align(Alignment.CenterEnd),
                    enter = androidx.compose.animation.slideInHorizontally { it },
                ) {
                    Surface(
                        Modifier.width(300.dp).fillMaxHeight(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) { Column(content = rows) }
                }
            }
        }
    } else {
        ModalBottomSheet(onDone, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) { rows() }
    }
}

/** A small stand-in for a scene: its sky, sun or moon, and horizon. */
@Composable
private fun SceneSwatch(scene: Scene) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    val outline = MaterialTheme.colorScheme.outlineVariant
    val plain = MaterialTheme.colorScheme.background
    val inner = androidx.compose.foundation.shape.RoundedCornerShape(11.dp)
    androidx.compose.foundation.Canvas(
        Modifier.width(56.dp).height(44.dp).background(outline, shape).padding(1.dp).clip(inner),
    ) {
        val w = size.width
        val h = size.height
        fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(w * x, h * y)
        fun block(x: Float, y: Float, width: Float, color: Color) =
            drawRect(color, at(x, y), androidx.compose.ui.geometry.Size(w * width, h * (1f - y)))
        if (scene == Scene.OFF) {
            drawRect(plain)
            return@Canvas
        }
        drawRect(Brush.verticalGradient(listOf(scene.top, scene.low)))
        drawCircle(scene.orb, h * 0.13f, at(0.68f, 0.32f))
        when (scene) {
            Scene.CITY -> {
                block(0.05f, 0.45f, 0.25f, scene.near)
                block(0.34f, 0.62f, 0.22f, scene.far)
                block(0.62f, 0.52f, 0.3f, scene.near)
                block(0f, 0.8f, 1f, scene.near)
            }
            Scene.OCEAN -> block(0f, 0.62f, 1f, scene.near)
            else -> {
                drawCircle(scene.far, w * 0.5f, at(0.25f, 1.25f))
                drawCircle(scene.near, w * 0.55f, at(0.85f, 1.45f))
            }
        }
    }
}
