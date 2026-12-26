package com.example.timer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.components.LumenChip
import com.example.ui.components.LumenDialog
import com.example.ui.icons.Ph

private val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

private fun daysLabel(days: Int) = when (days) {
    0 -> "Once"
    127 -> "Every day"
    31 -> "Weekdays"
    96 -> "Weekends"
    else -> dayNames.filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(" ")
}

private fun timeLabel(context: Context, hour: Int, minute: Int) =
    if (TimerPrefs.is24(context)) "%02d:%02d".format(hour, minute)
    else "%d:%02d %s".format((hour + 11) % 12 + 1, minute, if (hour < 12) "am" else "pm")

/** A readable name for a ringtone or an audio file. */
internal fun soundName(context: Context, sound: String): String {
    val uri = Uri.parse(sound)
    return runCatching {
        if (DocumentsContract.isDocumentUri(context, uri)) {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } else {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)
        }
    }.getOrNull() ?: "Sound not found"
}

/** Opens the file picker and keeps read access to the chosen audio after a restart. */
@Composable
internal fun rememberAudioFilePicker(onPicked: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onPicked(uri.toString())
        }
    }
    return { launcher.launch(arrayOf("audio/*")) }
}

@Composable
internal fun rememberRingtonePicker(current: String, onPicked: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = if (Build.VERSION.SDK_INT >= 33) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            onPicked(uri?.toString() ?: "")
        }
    }
    return {
        launcher.launch(
            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(
                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    current.takeIf { it.isNotEmpty() }?.let(Uri::parse),
                ),
        )
    }
}

/** The alarm list shown beside the clock. */
@Composable
internal fun AlarmsPanel(context: Context) {
    var editing by remember { mutableStateOf<Alarm?>(null) }
    LaunchedEffect(Unit) { Alarms.restore(context) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Alarms.list.forEach { alarm ->
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    Modifier.clickable { editing = alarm }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(timeLabel(context, alarm.hour, alarm.minute), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            listOf(alarm.label, daysLabel(alarm.days), if (alarm.snoozeAt > 0L) "Snoozed" else "")
                                .filter { it.isNotEmpty() }.joinToString(" \u00b7 "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(alarm.on || alarm.snoozeAt > 0L, { Alarms.put(context, alarm.copy(on = it)) })
                }
            }
        }
        if (Alarms.list.isEmpty()) {
            Text("No alarms yet", Modifier.align(Alignment.CenterHorizontally),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LumenChip("Add alarm", true, { editing = Alarm() }, Modifier.align(Alignment.CenterHorizontally), Ph.Plus)
    }
    editing?.let { AlarmEditor(context, it) { editing = null } }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmEditor(context: Context, alarm: Alarm, onDismiss: () -> Unit) {
    val time = rememberTimePickerState(alarm.hour, alarm.minute, TimerPrefs.is24(context))
    var days by remember { mutableIntStateOf(alarm.days) }
    var label by remember { mutableStateOf(alarm.label) }
    var sound by remember { mutableStateOf(alarm.sound) }
    val pickRingtone = rememberRingtonePicker(sound) { sound = it }
    val pickFile = rememberAudioFilePicker { sound = it }
    val soundText = remember(sound) { if (sound.isEmpty()) "Default sound" else soundName(context, sound) }

    LumenDialog(
        title = if (alarm.id == 0) "New alarm" else "Edit alarm",
        confirmLabel = "Save",
        onConfirm = {
            Alarms.put(
                context,
                alarm.copy(
                    hour = time.hour, minute = time.minute, days = days,
                    label = label.trim(), sound = sound, on = true,
                ),
            )
            onDismiss()
        },
        onDismiss = onDismiss,
    ) {
        Column(
            Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp - 220).coerceAtLeast(160).dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TimeInput(time, Modifier.align(Alignment.CenterHorizontally))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dayNames.forEachIndexed { i, name ->
                    LumenChip(name, days and (1 shl i) != 0, { days = days xor (1 shl i) })
                }
            }
            OutlinedTextField(
                label, { label = it.take(40) }, Modifier.fillMaxWidth(),
                label = { Text("Label") }, singleLine = true,
            )
            Text(soundText, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LumenChip("Default", sound.isEmpty(), { sound = "" })
                LumenChip("Ringtone", false, pickRingtone)
                LumenChip("Audio file", false, pickFile)
            }
            if (alarm.id != 0) {
                LumenChip("Delete alarm", false, { Alarms.remove(context, alarm.id); onDismiss() }, icon = Ph.Trash)
            }
        }
    }
}
