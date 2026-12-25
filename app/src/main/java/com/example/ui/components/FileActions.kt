package com.example.ui.components

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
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
    val share: (List<MediaItem>) -> Unit,
    val info: (MediaItem) -> Unit,
    val rename: (MediaItem) -> Unit,
    /** Runs [after] only once something was actually deleted. */
    val delete: (List<MediaItem>, after: () -> Unit) -> Unit,
)

/** True once "Manage files" is on, so no system prompt is needed. */
private fun managesFiles() = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()

fun openManageFiles(context: Context) {
    if (Build.VERSION.SDK_INT < 30) return
    val mine = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(mine) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

@Composable
fun rememberFileActions(session: PlaybackSession?, viewModel: LumenViewModel): FileActions {
    val context = LocalContext.current
    val latest by rememberUpdatedState(session)
    var infoFor by remember { mutableStateOf<MediaItem?>(null) }
    var renameFor by remember { mutableStateOf<MediaItem?>(null) }
    var newName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<Pair<List<MediaItem>, () -> Unit>?>(null) }
    var pending by remember { mutableStateOf<((Context) -> Unit)?>(null) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) pending?.invoke(context)
        pending = null
    }

    fun dropFromQueue(items: List<MediaItem>) {
        val session = latest ?: return
        val uris = items.map { it.contentUri }.toSet()
        val gone = session.queue.indices.filter { session.queue[it].contentUri in uris }
        if (session.currentIndex in gone) viewModel.closePlayer()
        else gone.asReversed().forEach { viewModel.removeFromQueue(it) }
    }

    confirmDelete?.let { (items, after) ->
        val what = if (items.size == 1) items.first().displayName else "${items.size} files"
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete?") },
            text = { Text("$what will be permanently deleted.") },
            confirmButton = {
                TextButton({
                    confirmDelete = null
                    val gone = items.filter {
                        runCatching { context.contentResolver.delete(it.contentUri, null, null) > 0 }.getOrDefault(false)
                    }
                    if (gone.size < items.size) toast(context, "Some files couldn't be deleted")
                    if (gone.isNotEmpty()) {
                        dropFromQueue(gone)
                        viewModel.rescanLibrary()
                        after()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } },
        )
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
                        if (managesFiles()) {
                            pending?.invoke(context)
                            pending = null
                        } else {
                            val request = MediaStore.createWriteRequest(context.contentResolver, listOf(item.contentUri))
                            consent.launch(IntentSenderRequest.Builder(request.intentSender).build())
                        }
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton({ renameFor = null }) { Text("Cancel") } },
        )
    }

    return FileActions(
        canEdit = Build.VERSION.SDK_INT >= 30,
        share = { items ->
            val uris = ArrayList(items.map { it.contentUri })
            if (uris.isNotEmpty()) {
                val kinds = items.map { it.mimeType.substringBefore('/') }.distinct()
                val send = if (items.size == 1) {
                    Intent(Intent.ACTION_SEND).setType(items.first().mimeType)
                        .putExtra(Intent.EXTRA_STREAM, uris.first())
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE)
                        .setType(if (kinds.size == 1) "${kinds.first()}/*" else "*/*")
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val clip = android.content.ClipData.newRawUri("", uris.first())
                uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
                send.clipData = clip
                context.startActivity(Intent.createChooser(send, "Share"))
            }
        },
        info = { infoFor = it },
        rename = { newName = it.title; renameFor = it },
        delete = { items, after ->
            if (managesFiles()) {
                confirmDelete = items to after
            } else if (Build.VERSION.SDK_INT >= 30) {
                pending = { _ ->
                    dropFromQueue(items)
                    viewModel.rescanLibrary()
                    after()
                }
                val request = MediaStore.createDeleteRequest(context.contentResolver, items.map { it.contentUri })
                consent.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }
        },
    )
}
