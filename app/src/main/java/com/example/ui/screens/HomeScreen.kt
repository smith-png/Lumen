package com.example.ui.screens

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.example.ui.components.friendlyTitle
import com.example.ui.components.friendlyTitle
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.games.GamesActivity
import com.example.share.ShareActivity
import com.example.share.ShareName
import com.example.timer.CountdownTimer
import com.example.timer.Pomodoro
import com.example.timer.PomodoroActivity
import com.example.ui.components.AppMenuButton
import com.example.ui.components.LumenEmblem
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.icons.Ph
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

internal enum class HomeModule(val title: String, val detail: String) {
    NOTES("Notes", "Markdown notes"),
    MEDIA("Media Player", "Videos and music"),
    TIMERS("Timers", "Pomodoro, timer, clock"),
    MISC("Miscellaneous", "Games, sharing, wellbeing"),
}

/** The module Lumen opens straight into; null shows the welcome screen. */
internal object HomeStore {
    private fun prefs(context: Context) = context.getSharedPreferences("lumen_home", Context.MODE_PRIVATE)

    fun defaultModule(context: Context): HomeModule? {
        val saved = prefs(context).getString("default", null)
        return HomeModule.entries.firstOrNull { it.name == saved }
    }

    fun setDefault(context: Context, module: HomeModule?) {
        prefs(context).edit().putString("default", module?.name).apply()
    }
}

internal fun moduleIcon(module: HomeModule): ImageVector = when (module) {
    HomeModule.NOTES -> Ph.Notebook
    HomeModule.MEDIA -> Ph.FilmStrip
    HomeModule.TIMERS -> Ph.Timer
    HomeModule.MISC -> Ph.SquaresFour
}

private class LastVideo(val id: Long, val uri: Uri, val title: String)

private fun lastVideo(context: Context): LastVideo? {
    val saved = context.getSharedPreferences("lumen_widget", Context.MODE_PRIVATE)
    val uri = saved.getString("uri", null)?.let(Uri::parse) ?: return null
    // A deleted file has no row left, so it is not offered.
    val exists = runCatching {
        context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { it.moveToFirst() }
    }.getOrNull() == true
    return if (exists) LastVideo(saved.getLong("id", 0L), uri, saved.getString("title", null) ?: "Video") else null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeScreen(
    onModule: (HomeModule) -> Unit,
    onResumeVideo: (Uri, Long) -> Unit,
    onResumeTimer: (Int) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    var default by remember { mutableStateOf(HomeStore.defaultModule(context)) }
    val name = ShareName.saved(context).trim()
    // Read away from the main thread, so opening is not held up.
    val video by produceState<LastVideo?>(null) {
        value = withContext(Dispatchers.IO) { lastVideo(context) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val columns = if (maxWidth >= 700.dp) 4 else 2
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    // On a wide screen the page sits in the middle instead of leaving the lower half empty.
                    verticalArrangement = Arrangement.spacedBy(
                        20.dp, if (columns == 4) Alignment.CenterVertically else Alignment.Top,
                    ),
                ) {
                    Spacer(Modifier.height(16.dp))
                    LumenEmblem(height = 64.dp, contentDescription = "Lumen")
                    Greeting(name)
                    ContinueSection(video, onResumeVideo, onResumeTimer)
                    Column(Modifier.widthIn(max = 880.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HomeModule.entries.chunked(columns).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { module ->
                                    Column(
                                        Modifier.weight(1f)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .combinedClickable(
                                                onClick = { onModule(module) },
                                                onLongClickLabel = "Set as default",
                                                onLongClick = {
                                                    haptics.click()
                                                    default = if (default == module) null else module
                                                    HomeStore.setDefault(context, default)
                                                },
                                            )
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            moduleIcon(module), null, Modifier.size(32.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(module.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                                            overflow = TextOverflow.Ellipsis)
                                        Text(
                                            if (default == module) "Default" else module.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (default == module) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            minLines = 2,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        "Hold a card to make it your default",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            bottomBar()
        }
    }
}

/** One greeting per session: it lasts until the app is closed or the time of day moves on. */
private object SessionGreeting {
    private var period = ""
    private var choice = 0

    fun text(name: String): String {
        val calendar = java.util.Calendar.getInstance()
        val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
        val day = calendar.get(java.util.Calendar.DAY_OF_WEEK)
        val to = if (name.isEmpty()) "" else ", $name"
        val after = if (name.isEmpty()) "" else " $name"
        val time = when (hour) {
            in 0..4 -> "late"
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..20 -> "evening"
            else -> "night"
        }
        val greetings = mutableListOf(
            "Hi$after, what’s cooking?",
            "Hi$after, ready when you are!",
            "Hi$after, what shall we open?",
            "Welcome$to!",
            "Hey there$to!",
            "How’s it going$to?",
            if (name.isEmpty()) "Welcome back!" else "$name returns!",
        )
        when (time) {
            "late" -> greetings += listOf("Up late$to?", "Hello, night owl!", "What’s on your mind tonight?")
            "morning" -> greetings += "Good morning$to!"
            "afternoon" -> greetings += "Good afternoon$to!"
            "evening" -> greetings += listOf("Good evening$to!", "Evening$to!", "How was your day$to?")
            else -> greetings += listOf(
                "Good evening$to!", "Evening$to!", "How was your day$to?", "What’s on your mind tonight?",
            )
        }
        if (day == java.util.Calendar.SATURDAY || day == java.util.Calendar.SUNDAY) {
            greetings += "Welcome to the weekend$to!"
        }
        val now = "$day $time"
        if (now != period) {
            period = now
            choice = kotlin.random.Random.nextInt(greetings.size)
        }
        return greetings[choice % greetings.size]
    }
}

@Composable
private fun Greeting(name: String) {
    val greeting = remember(name) { SessionGreeting.text(name) }
    Text(
        greeting,
        style = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            fontSize = 30.sp,
            lineHeight = 38.sp,
        ),
        textAlign = TextAlign.Center,
    )
}

/** The last video and any running timers; the countdown ticks only in here. */
@Composable
private fun ContinueSection(
    video: LastVideo?,
    onResumeVideo: (Uri, Long) -> Unit,
    onResumeTimer: (Int) -> Unit,
) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        Pomodoro.load(context)
        CountdownTimer.load(context)
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val timers = listOf(
        Triple("Pomodoro", Pomodoro.endAt, 0),
        Triple("Timer", CountdownTimer.endAt, 1),
    ).filter { it.second > now }
    if (video == null && timers.isEmpty()) return
    Column(Modifier.widthIn(max = 880.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Continue", style = MaterialTheme.typography.titleMedium)
        if (video != null) {
            ContinueRow(Ph.FilmStrip, friendlyTitle(video.title), "Last video") {
                onResumeVideo(video.uri, video.id)
            }
        }
        timers.forEach { (label, endAt, mode) ->
            val left = (endAt - now) / 1000L
            ContinueRow(Ph.Timer, label, "%d:%02d left".format(left / 60, left % 60)) {
                onResumeTimer(mode)
            }
        }
    }
}

@Composable
private fun ContinueRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Surface(onClick, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Ph.CaretRight, null)
        }
    }
}

internal fun openTimers(context: Context, mode: Int = 0) {
    context.startActivity(Intent(context, PomodoroActivity::class.java).putExtra("mode", mode))
}

/** A request from another screen's menu to show a page here. */
internal object HomeRoute {
    var module by mutableStateOf<HomeModule?>(null)
    var settings by mutableStateOf<SettingsPage?>(null)
    var home by mutableStateOf(false)

    fun read(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra("module")?.let { name -> module = HomeModule.entries.firstOrNull { it.name == name } }
        intent.getStringExtra("settings")?.let { name -> settings = SettingsPage.entries.firstOrNull { it.name == name } }
        if (intent.getBooleanExtra("home", false)) home = true
    }
}

/** Pinned notes first, then the last opened ones; each opens straight into the editor. */
@Composable
private fun RecentNotes() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { version++ }
    val notes = remember(version) {
        val store = com.example.notes.NoteStore
        val root = store.root(context)
        val pins = store.pins(context)
        (pins.sorted() + store.recents(context)).distinct()
            .map { java.io.File(root, it) }
            .filter { it.isFile && it.parentFile?.name != com.example.notes.TRASH }
            .take(6)
            .map { it to (it.relativeTo(root).path in pins) }
    }
    notes.forEach { (file, pinned) ->
        ContinueRow(Ph.Notebook, file.nameWithoutExtension, if (pinned) "Pinned" else "Recent") {
            context.startActivity(
                Intent(context, com.example.notes.NotesActivity::class.java).putExtra("open", file.path),
            )
        }
    }
}

private fun openHandwriting(context: Context, file: java.io.File) {
    context.startActivity(
        Intent(context, com.example.notes.HandActivity::class.java).putExtra("file", file.path),
    )
}

/** Copies a chosen PDF into the notes folder and opens it for marking. */
@Composable
private fun ImportPdf() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) scope.launch {
            val copy = withContext(Dispatchers.IO) {
                runCatching {
                    val store = com.example.notes.NoteStore
                    val shown = context.contentResolver.query(
                        uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null,
                    )?.use { if (it.moveToFirst()) it.getString(0) else null }
                    val name = store.clean(shown.orEmpty().substringBeforeLast('.')).ifEmpty { "PDF" }
                    val target = store.free(java.io.File(store.root(context), "PDFs/$name.pdf"))
                    target.parentFile?.mkdirs()
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        target.outputStream().use { input.copyTo(it) }
                    }
                    target
                }.getOrNull()
            }
            if (copy != null) openHandwriting(context, copy)
        }
    }
    ContinueRow(Ph.Notebook, "Import a PDF", "Read, highlight and write on it") {
        picker.launch(arrayOf("application/pdf"))
    }
}

@Composable
private fun PdfNotes() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { version++ }
    val files = remember(version) { com.example.notes.NoteStore.pdfs(context) }
    files.forEach { file ->
        ContinueRow(Ph.Notebook, file.nameWithoutExtension, "PDF") { openHandwriting(context, file) }
    }
}

@Composable
private fun HandwrittenNotes() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { version++ }
    val files = remember(version) {
        // Marks that belong to a PDF are reached through the PDF.
        com.example.notes.NoteStore.handwritten(context)
            .filterNot { java.io.File(it.parentFile, "${it.nameWithoutExtension}.pdf").exists() }
    }
    files.forEach { file ->
        ContinueRow(Ph.Notebook, file.nameWithoutExtension, "Handwritten") { openHandwriting(context, file) }
    }
}

/** The Notes and Miscellaneous pages. */
@Composable
internal fun ModulePage(module: HomeModule, bottomBar: @Composable () -> Unit) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppMenuButton()
                Spacer(Modifier.width(8.dp))
                Text(module.title, style = MaterialTheme.typography.headlineMedium)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (module == HomeModule.NOTES) {
                    Icon(Ph.Notebook, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Your notes, saved as Markdown", style = MaterialTheme.typography.titleMedium)
                    Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ContinueRow(Ph.Notebook, "Open notes", "Write, tick off and search") {
                            context.startActivity(Intent(context, com.example.notes.NotesActivity::class.java))
                        }
                        ContinueRow(Ph.Notebook, "Notes test", "PDF, highlight and stylus check") {
                            context.startActivity(Intent(context, com.example.notes.NotesTestActivity::class.java))
                        }
                        ContinueRow(Ph.Notebook, "New handwritten note", "Full-screen pages for the stylus") {
                            val root = com.example.notes.NoteStore.root(context)
                            val name = java.text.SimpleDateFormat("d MMM yyyy HH.mm", java.util.Locale.getDefault())
                                .format(java.util.Date())
                            openHandwriting(
                                context,
                                com.example.notes.NoteStore.free(java.io.File(root, "Handwriting/$name.ink")),
                            )
                        }
                        if (androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) {
                            ContinueRow(Ph.Notebook, "Review", "Flashcards, highlights and sticky notes") {
                                context.startActivity(Intent(context, com.example.notes.ReviewActivity::class.java))
                            }
                        }
                        ImportPdf()
                        RecentNotes()
                        PdfNotes()
                        HandwrittenNotes()
                    }
                } else {
                    Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ContinueRow(Ph.GameController, "Games", "2048 and cube") {
                            context.startActivity(Intent(context, GamesActivity::class.java))
                        }
                        ContinueRow(Ph.Hourglass, "Digital wellbeing", "How you use Lumen") {
                            context.startActivity(
                                Intent(context, com.example.wellbeing.WellbeingActivity::class.java),
                            )
                        }
                        if (ShareActivity.supported) {
                            ContinueRow(Ph.ShareNetwork, "Nearby Share", "Send files to nearby devices") {
                                ShareActivity.open(context)
                            }
                        }
                    }
                }
            }
            bottomBar()
        }
    }
}
