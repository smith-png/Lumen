package com.example.wellbeing

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.ui.screens.ActionRow
import com.example.ui.screens.ChoiceRow

@Composable
internal fun WellbeingSection() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }

    @Composable
    fun pick(title: String, detail: String, key: String, options: List<Pair<String, Int>>) {
        val saved = remember(version) {
            if (key == "keep") Wellbeing.keepDays(context) else Wellbeing.setting(context, key)
        }
        ChoiceRow(
            title, options.map { it.first }, options.firstOrNull { it.second == saved }?.first ?: options[0].first,
            { label ->
                Wellbeing.set(context, key, options.first { it.first == label }.second)
                version++
            },
            detail,
        )
    }

    pick("Keep history", "Older days are deleted", "keep", listOf("1 week" to 7, "2 weeks" to 14, "3 weeks" to 21))
    pick("Daily focus goal", "Pomodoro focus time", "focusGoal",
        listOf("Off" to 0, "30 min" to 30, "1 hour" to 60, "2 hours" to 120))
    pick("Daily game limit", "A reminder, nothing is blocked", "gameLimit",
        listOf("Off" to 0, "15 min" to 15, "30 min" to 30, "1 hour" to 60))
    pick("Break reminder", "While watching video", "breakEvery",
        listOf("Off" to 0, "30 min" to 30, "1 hour" to 60, "90 min" to 90))
    pick("Bedtime reminder", "Shown once a night", "bedtime",
        listOf("Off" to 0, "10 pm" to 22, "11 pm" to 23, "Midnight" to 24))
    ActionRow("Reset usage history") { confirm = true }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Reset usage history?") },
            text = { Text("All recorded time and your streak will be deleted.") },
            confirmButton = {
                TextButton({
                    Wellbeing.reset(context)
                    confirm = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        )
    }
}
