package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.ui.icons.Ph

/** Phones only: one tap to Phone info, to choose NR only or Auto. */
@Composable
fun NrSwitchButton() {
    val context = LocalContext.current
    val haptics = rememberLumenHaptics()
    IconButton(
        onClick = {
            haptics.tick()
            openPhoneInfo(context)
        },
        modifier = Modifier.testTag("nr_switch_button"),
    ) {
        Icon(
            Ph.ToggleRight,
            contentDescription = "Network mode",
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun openPhoneInfo(context: Context) {
    fun tryStart(intent: Intent) = runCatching { context.startActivity(intent) }.isSuccess

    val opened = listOf(
        "com.android.phone" to "com.android.phone.settings.RadioInfo",
        "com.android.settings" to "com.android.settings.RadioInfo",
    ).any { (pkg, cls) -> tryStart(Intent().setClassName(pkg, cls)) } ||
        tryStart(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS)) ||
        tryStart(Intent(Settings.ACTION_WIRELESS_SETTINGS))
    if (!opened) Toast.makeText(context, "Couldn't open network settings", Toast.LENGTH_SHORT).show()
}
