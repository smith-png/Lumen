package com.example.wellbeing

import com.example.ui.components.LumenPage
import com.example.ui.components.AppMenuButton
import com.example.ui.screens.HomeModule
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenTheme
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val areas = listOf("media" to "Media", "timers" to "Timers", "games" to "Games", "other" to "Other")
private val shades = listOf(1f, 0.7f, 0.45f, 0.25f)

class WellbeingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            android.content.Intent(this, com.example.MainActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("module", "WELLBEING")
                .putExtra("mode", intent.getIntExtra("mode", 0)),
        )
        finish()
    }
}

@Composable
internal fun WellbeingPage() {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(5_000L)
        }
    }
    val today = LocalDate.now().toEpochDay()
    var back by remember { mutableIntStateOf(0) } // weeks before this one
    var picked by remember { mutableIntStateOf(6) }
    val oldest = (Wellbeing.keepDays(context) - 1) / 7
    val end = today - back * 7L
    val week = remember(now, back) { (6 downTo 0).map { Wellbeing.day(context, end - it) } }
    val previous = remember(now, back) { (13 downTo 7).map { Wellbeing.day(context, end - it) } }
    val current = week[picked]
    val date = end - 6 + picked
    val name = if (date == today) "Today" else LocalDate.ofEpochDay(date)
        .format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"))

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AppMenuButton()
            Text("Digital wellbeing", Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.headlineMedium)
            IconButton({
                context.startActivity(
                    Intent(context, MainActivity::class.java).putExtra("settings", "WELLBEING")
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            }) { Icon(Ph.GearSix, "Wellbeing settings") }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Block(name) {
                Text(usageTime(areas.sumOf { current.optLong(it.first) / 60_000L } * 60_000L), style = MaterialTheme.typography.displaySmall)
                areas.forEachIndexed { i, (key, label) -> Line(label, usageTime(current.optLong(key)), shades[i]) }
                Line("Background playback", usageTime(current.optLong("bg")))
                val limit = Wellbeing.setting(context, "gameLimit")
                if (limit > 0) Goal("Game limit", current.optLong("games"), limit)
            }
            Block(if (back == 0) "This week" else "Earlier") {
                Chart(week, end, picked) { picked = it }
                Row {
                    TextButton({ back++; picked = 6 }, enabled = back < oldest) { Text("Previous week") }
                    Spacer(Modifier.weight(1f))
                    TextButton({ back--; picked = 6 }, enabled = back > 0) { Text("Next week") }
                }
                val thisWeek = week.sumOf { Wellbeing.total(it) }
                val lastWeek = previous.sumOf { Wellbeing.total(it) }
                Text(
                    when {
                        Wellbeing.keepDays(context) < 14 -> "Keep 2 weeks or more to compare with last week."
                        lastWeek == 0L -> "No data from the week before."
                        else -> usageTime(kotlin.math.abs(thisWeek - lastWeek)) +
                            (if (thisWeek >= lastWeek) " more" else " less") + " than the week before"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Block("Focus") {
                Line("Pomodoro sessions", current.optLong("sessions").toString())
                Line("Focus time", usageTime(current.optLong("focus")))
                Line("Current streak", Wellbeing.streak(context).let { if (it == 1) "1 day" else "$it days" })
                val goal = Wellbeing.setting(context, "focusGoal")
                if (goal > 0) Goal("Daily goal", current.optLong("focus"), goal)
            }
            Block("Watching and listening") {
                Line("Video", usageTime(current.optLong("video")))
                Line("Music", usageTime(current.optLong("music")))
                Line("Late night, 11 pm to 5 am", usageTime(current.optLong("late")))
            }
        }
    }
}

@Composable
private fun Block(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun Line(label: String, value: String, shade: Float? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (shade != null) {
            Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = shade)))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

@Composable
private fun Goal(label: String, spent: Long, minutes: Int) {
    Line(label, usageTime(spent) + " of " + usageTime(minutes * 60_000L))
    LinearProgressIndicator(
        progress = { (spent / (minutes * 60_000f)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Chart(week: List<JSONObject>, end: Long, picked: Int, onPick: (Int) -> Unit) {
    val most = week.maxOf { Wellbeing.total(it) }.coerceAtLeast(60_000L)
    Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        week.forEachIndexed { index, day ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = null, indication = null) { onPick(index) }.alpha(if (index == picked) 1f else 0.45f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))) {
                        areas.indices.reversed().forEach { i ->
                            val part = day.optLong(areas[i].first).toFloat() / most
                            Box(
                                Modifier.fillMaxWidth().height(132.dp * part)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = shades[i])),
                            )
                        }
                    }
                }
                Text(
                    LocalDate.ofEpochDay(end - 6 + index).dayOfWeek
                        .getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
