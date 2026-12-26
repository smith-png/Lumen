package com.example.timer

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.components.LumenChip
import com.example.ui.icons.Ph
import com.example.ui.components.PillAction
import com.example.ui.components.LumenDialog

data class FocusPreset(val name: String, val focus: Int, val short: Int, val long: Int, val sessions: Int)

/** Steps are in minutes and run in order. */
data class TimerSequence(val name: String, val steps: List<Int>)

/** The presets you name yourself, one per line. */
object Presets {
    var focus by mutableStateOf(listOf<FocusPreset>())
        private set
    var timers by mutableStateOf(listOf<TimerSequence>())
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("lumen_presets", Context.MODE_PRIVATE)

    fun clean(name: String) = name.replace("|", " ").replace("\n", " ").take(24)

    fun load(c: Context) {
        focus = prefs(c).getString("focus", "").orEmpty().lines().mapNotNull { line ->
            val parts = line.split("|")
            val n = parts.drop(1).mapNotNull { it.toIntOrNull() }
            if (n.size == 4) FocusPreset(parts[0], n[0], n[1], n[2], n[3]) else null
        }
        timers = prefs(c).getString("timers", "").orEmpty().lines().mapNotNull { line ->
            val steps = parseSteps(line.substringAfter("|", ""))
            if (steps.isEmpty()) null else TimerSequence(line.substringBefore("|"), steps)
        }
    }

    fun parseSteps(text: String) = text.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..999 }

    /** Replaces [old] with [new]; null for either adds or deletes. */
    fun change(c: Context, old: FocusPreset?, new: FocusPreset?) {
        focus = focus.filter { it != old && it.name != new?.name } + listOfNotNull(new)
        prefs(c).edit().putString("focus", focus.joinToString("\n") {
            "${it.name}|${it.focus}|${it.short}|${it.long}|${it.sessions}"
        }).apply()
    }

    fun change(c: Context, old: TimerSequence?, new: TimerSequence?) {
        timers = timers.filter { it != old && it.name != new?.name } + listOfNotNull(new)
        prefs(c).edit().putString("timers", timers.joinToString("\n") {
            "${it.name}|${it.steps.joinToString(",")}"
        }).apply()
    }
}

@Composable
private fun Field(label: String, value: String, number: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
    )
}

/** The saved chips, with New and Edit beside them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> PresetChips(
    items: List<T>,
    name: (T) -> String,
    selected: (T) -> Boolean,
    onUse: (T) -> Unit,
    onOpen: (T?) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            LumenChip(
                if (editing) "Edit ${name(item)}" else name(item),
                !editing && selected(item),
                { if (editing) { editing = false; onOpen(item) } else onUse(item) },
            )
        }
        // Outlined, with a plus, so it reads as an action and not as a saved preset.
        PillAction(
            "Create new", { onOpen(null) },
            icon = Ph.Plus, border = MaterialTheme.colorScheme.primary,
        )
        if (items.isNotEmpty()) LumenChip("Edit", editing, { editing = !editing })
    }
}

@Composable
internal fun FocusPresetChips(context: Context) {
    var open by remember { mutableStateOf(false) }
    var old by remember { mutableStateOf<FocusPreset?>(null) }
    PresetChips(
        Presets.focus,
        { it.name },
        {
            it.focus == TimerPrefs.focusMin && it.short == TimerPrefs.shortMin &&
                it.long == TimerPrefs.longMin && it.sessions == TimerPrefs.sessions
        },
        {
            TimerPrefs.updateLengths(it.focus, it.short, it.long)
            TimerPrefs.updateSessions(it.sessions)
            Pomodoro.set(context, Phase.FOCUS)
        },
        { old = it; open = true },
    )
    if (!open) return
    var name by remember { mutableStateOf(old?.name ?: "") }
    var focus by remember { mutableStateOf("${old?.focus ?: TimerPrefs.focusMin}") }
    var short by remember { mutableStateOf("${old?.short ?: TimerPrefs.shortMin}") }
    var long by remember { mutableStateOf("${old?.long ?: TimerPrefs.longMin}") }
    var sessions by remember { mutableStateOf("${old?.sessions ?: TimerPrefs.sessions}") }
    val f = focus.toIntOrNull()
    val s = short.toIntOrNull()
    val l = long.toIntOrNull()
    val n = sessions.toIntOrNull()
    LumenDialog(
        title = if (old == null) "New preset" else "Edit preset",
        confirmLabel = "Save",
        onConfirm = {
            Presets.change(context, old, FocusPreset(Presets.clean(name.trim()), f!!, s!!, l!!, n!!))
            open = false
        },
        onDismiss = { open = false },
        confirmEnabled = name.isNotBlank() && f in 1..180 && s in 1..60 && l in 1..90 && n in 2..8,
    ) {
        Column(
            Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Field("Name", name, false) { name = it }
            Field("Focus (1-180 min)", focus, true) { focus = it }
            Field("Short break (1-60 min)", short, true) { short = it }
            Field("Long break (1-90 min)", long, true) { long = it }
            Field("Sessions (2-8)", sessions, true) { sessions = it }
            if (old != null) LumenChip("Delete", false, { Presets.change(context, old, null); open = false })
        }
    }
}

@Composable
internal fun TimerSequenceChips(context: Context) {
    var open by remember { mutableStateOf(false) }
    var old by remember { mutableStateOf<TimerSequence?>(null) }
    PresetChips(
        Presets.timers,
        { it.name },
        { it.name == CountdownTimer.sequence },
        { CountdownTimer.load(context, it) },
        { old = it; open = true },
    )
    if (!open) return
    var name by remember { mutableStateOf(old?.name ?: "") }
    var text by remember { mutableStateOf(old?.steps?.joinToString(", ") ?: "") }
    val steps = Presets.parseSteps(text)
    LumenDialog(
        title = if (old == null) "New timer" else "Edit timer",
        confirmLabel = "Save",
        onConfirm = {
            Presets.change(context, old, TimerSequence(Presets.clean(name.trim()), steps))
            open = false
        },
        onDismiss = { open = false },
        confirmEnabled = name.isNotBlank() && steps.isNotEmpty() && steps.size == text.trim().trimEnd(',').split(",").size,
    ) {
        Field("Name", name, false) { name = it }
        // A text keyboard, because number pads often have no comma.
        Field("Minutes per step, e.g. 25, 5, 10", text, false) { text = it }
        if (old != null) LumenChip("Delete", false, { Presets.change(context, old, null); open = false })
    }
}
