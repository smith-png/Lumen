package com.example.ui.player

import android.app.Activity
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.playback.PlayerTools

@Composable
fun PlayerToolsButton() {
    val activity = LocalContext.current as? Activity
    var open by remember { mutableStateOf(false) }
    val active = PlayerTools.sleepEndsAt != null || PlayerTools.sleepAtEnd || PlayerTools.pointA != null
    IconButton(onClick = { open = true }) {
        Icon(
            Icons.Filled.MoreVert,
            contentDescription = "Player tools",
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(label: String, action: () -> Unit) =
                DropdownMenuItem(text = { Text(label) }, onClick = { action(); open = false })

            if (activity != null && PlayerTools.videoSize != null && PlayerTools.canPip(activity)) {
                item("Picture-in-picture") { PlayerTools.enterPip(activity) }
                HorizontalDivider()
            }
            item("Queue") { com.example.ui.components.ItemActions.showQueue = true }
            val a = PlayerTools.pointA
            if (a == null) item("Repeat: set A") { PlayerTools.pointA = PlayerTools.positionMs }
            else if (PlayerTools.pointB == null) item("Repeat: set B") {
                if (PlayerTools.positionMs > a + 1000) PlayerTools.pointB = PlayerTools.positionMs
            }
            if (a != null) item("Clear A-B repeat") { PlayerTools.clearRepeat() }
            HorizontalDivider()
            val left = PlayerTools.sleepEndsAt?.let {
                (it - android.os.SystemClock.elapsedRealtime()) / 60_000 + 1
            }
            if (left != null) item("Sleep in $left min: cancel") { PlayerTools.cancelSleep() }
            else if (PlayerTools.sleepAtEnd) item("Sleeping at end: cancel") { PlayerTools.cancelSleep() }
            listOf(15, 30, 45, 60).forEach { m -> item("Sleep: $m min") { PlayerTools.startSleep(m) } }
            item("Sleep: end of video") {
                PlayerTools.cancelSleep()
                PlayerTools.sleepAtEnd = true
            }
        }
    }
}
