package com.example.together

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Password field and unlock button, shared by Settings and the dialogs. */
@Composable
internal fun PasswordEntry(action: String = "Unlock") {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun unlock() {
        if (input.isEmpty() || busy) return
        busy = true
        message = ""
        scope.launch {
            when (Together.unlock(context, input)) {
                true -> input = ""
                false -> message = "Wrong password."
                null -> message = "Could not check. Check your connection."
            }
            busy = false
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it; message = "" },
            placeholder = { Text("Password") },
            singleLine = true,
            isError = message.isNotEmpty(),
            shape = RoundedCornerShape(16.dp),
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            keyboardActions = KeyboardActions(onDone = { unlock() }),
            trailingIcon = { TextButton({ shown = !shown }) { Text(if (shown) "Hide" else "Show") } },
            modifier = Modifier.fillMaxWidth(),
        )
        if (message.isNotEmpty()) {
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Button({ unlock() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = input.isNotEmpty() && !busy) {
            Text(if (busy) "Checking…" else action)
        }
    }
}

/** Asks for the password where it is needed, instead of sending people to Settings. */
@Composable
internal fun PasswordDialog(title: String, body: String, action: String, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(body)
                PasswordEntry(action)
            }
        },
        confirmButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}
