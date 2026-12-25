package com.example.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.model.PermissionStatus
import com.example.ui.components.LumenChip
import com.example.ui.components.PermissionGateScreen
import com.example.ui.components.openManageFiles
import com.example.ui.components.rowDivider

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO,
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun has(c: Context, permission: String) =
    ContextCompat.checkSelfPermission(c, permission) == PackageManager.PERMISSION_GRANTED

private fun hasMedia(c: Context) =
    mediaPermissions().filterNot { it.endsWith("USER_SELECTED") }.all { has(c, it) }

private fun openSettings(c: Context, action: String, ownPage: Boolean = true) {
    val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (ownPage) intent.data = Uri.fromParts("package", c.packageName, null)
    runCatching { c.startActivity(intent) }.onFailure {
        runCatching {
            c.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

class Access(val title: String, val why: String, val granted: Boolean, val fix: () -> Unit)

/** Everything Lumen may need, with its state right now. */
internal fun accessList(c: Context): List<Access> = buildList {
    add(Access("Media", "Find your videos and music", hasMedia(c)) {
        openSettings(c, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    })
    if (Build.VERSION.SDK_INT >= 30) {
        add(Access("Manage files", "Delete and rename", Environment.isExternalStorageManager()) { openManageFiles(c) })
    }
    val notices = c.getSystemService(NotificationManager::class.java)
    add(Access("Notifications", "Alarms and playback controls", notices.areNotificationsEnabled()) {
        runCatching {
            c.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    })
    if (Build.VERSION.SDK_INT >= 31) {
        val alarms = c.getSystemService(AlarmManager::class.java)
        add(Access("Exact alarms", "Timers ring on time", alarms.canScheduleExactAlarms()) {
            openSettings(c, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
        })
    }
    if (Build.VERSION.SDK_INT >= 34) {
        add(Access("Full-screen alerts", "Time's Up over the lock screen", notices.canUseFullScreenIntent()) {
            openSettings(c, Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
        })
    }
    if (Build.VERSION.SDK_INT >= 29) {
        val nearby = com.example.share.sharePermissions(camera = false).all { has(c, it) }
        add(Access("Nearby devices", "Nearby Share", nearby) {
            openSettings(c, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        })
        add(Access("Camera", "Scan a Nearby Share code", has(c, Manifest.permission.CAMERA)) {
            openSettings(c, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        })
    }
    val power = c.getSystemService(PowerManager::class.java)
    add(Access("Unrestricted battery", "Stops Android delaying alarms", power.isIgnoringBatteryOptimizations(c.packageName)) {
        openSettings(c, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, ownPage = false)
    })
}

@Composable
internal fun PermissionSection() {
    val context = LocalContext.current
    var list by remember { mutableStateOf(accessList(context)) }
    var onboarding by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { list = accessList(context) }

    list.forEach { access ->
        Row(
            Modifier.fillMaxWidth().rowDivider(24.dp).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(access.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    access.why,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (access.granted) Text("Allowed", color = MaterialTheme.colorScheme.primary)
            else LumenChip("Allow", true, access.fix)
        }
    }
    val missing = list.count { !it.granted }
    ActionRow(if (missing == 0) "Everything is allowed" else "Fix missing ($missing)") {
        if (missing > 0) onboarding = true
    }
    if (onboarding) Onboarding { onboarding = false; list = accessList(context) }
}

/** The first-launch screen again, plus whatever else is still missing. */
@Composable
private fun Onboarding(onDone: () -> Unit) {
    val context = LocalContext.current
    var media by remember { mutableStateOf(hasMedia(context)) }
    var refused by remember { mutableStateOf(false) }
    var others by remember { mutableStateOf(accessList(context).drop(1)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        media = hasMedia(context)
        others = accessList(context).drop(1)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        media = hasMedia(context)
        refused = !media
    }
    Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            PermissionGateScreen(
                permissionStatus = when {
                    media -> PermissionStatus.GRANTED
                    refused -> PermissionStatus.DENIED_PERMANENTLY
                    else -> PermissionStatus.DENIED_CAN_ASK
                },
                onRequestPermission = { launcher.launch(mediaPermissions()) },
                onOpenSettings = { openSettings(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS) },
                onContinue = onDone,
                extra = others.filter { !it.granted && it.title != "Manage files" },
                canSkip = true,
            )
        }
    }
}
