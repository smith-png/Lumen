package com.example.ui.components

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.model.MediaItem
import com.example.model.VideoItem
import com.example.viewmodel.LumenViewModel
import com.example.viewmodel.PlaybackSession

class FileActions(
    val canEdit: Boolean,
    val share: (MediaItem) -> Unit,
    val info: (MediaItem) -> Unit,
    val rename: (MediaItem) -> Unit,
    val delete: (MediaItem) -> Unit,
)

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

@Composable
fun rememberFileActions(session: PlaybackSession?, viewModel: LumenViewModel): FileActions {
    val context = LocalContext.current
    val latest by rememberUpdatedState(session)
    var infoFor by remember { mutableStateOf<MediaItem?>(null) }
    var renameFor by remember { mutableStateOf<MediaItem?>(null) }
    var newName by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<((Context) -> Unit)?>(null) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) pending?.invoke(context)
        pending = null
    }

    infoFor?.let { item ->
        val lines = listOfNotNull(
            item.displayName,
            "Folder: ${item.relativePath}",
            "Size: ${item.formattedSize}",
            "Length: ${item.formattedDuration}",
            (item as? VideoItem)?.let { "Resolution: ${it.formattedResolution}" },
            "Type: ${item.mimeType}",
        )
        AlertDialog(
            onDismissRequest = { infoFor = null },
            title = { Text("File info") },
            text = { Text(lines.joinToString("\n")) },
            confirmButton = { TextButton({ infoFor = null }) { Text("Close") } },
        )
    }

    renameFor?.let { item ->
        AlertDialog(
            onDismissRequest = { renameFor = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(newName, { newName = it }, singleLine = true) },
            confirmButton = {
                TextButton({
                    val base = newName.trim()
                    renameFor = null
                    if (base.isEmpty() || base.contains('/')) {
                        toast(context, "That name can't be used")
                    } else if (Build.VERSION.SDK_INT >= 30) {
                        val ext = item.displayName.substringAfterLast('.', "")
                        val full = if (ext.isEmpty()) base else "$base.$ext"
                        pending = { c ->
                            val ok = runCatching {
                                val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, full) }
                                c.contentResolver.update(item.contentUri, values, null, null) > 0
                            }.getOrDefault(false)
                            if (ok) viewModel.rescanLibrary() else toast(c, "Rename failed")
                        }
                        val request = MediaStore.createWriteRequest(context.contentResolver, listOf(item.contentUri))
                        consent.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton({ renameFor = null }) { Text("Cancel") } },
        )
    }

    return FileActions(
        canEdit = Build.VERSION.SDK_INT >= 30,
        share = { item ->
            val send = Intent(Intent.ACTION_SEND)
                .setType(item.mimeType)
                .putExtra(Intent.EXTRA_STREAM, item.contentUri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = android.content.ClipData.newRawUri("", item.contentUri)
            context.startActivity(Intent.createChooser(send, "Share"))
        },
        info = { infoFor = it },
        rename = { newName = it.title; renameFor = it },
        delete = { item ->
            if (Build.VERSION.SDK_INT >= 30) {
                pending = { _ ->
                    latest?.let { s ->
                        val at = s.queue.indexOfFirst { it.contentUri == item.contentUri }
                        if (at == s.currentIndex) viewModel.closePlayer()
                        else if (at >= 0) viewModel.removeFromQueue(at)
                    }
                    viewModel.rescanLibrary()
                }
                val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(item.contentUri))
                consent.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }
        },
    )
}
