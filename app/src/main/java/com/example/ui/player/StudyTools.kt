package com.example.ui.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.playback.PlayerTools
import com.example.ui.components.LumenChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Bookmark(val positionMs: Long, val note: String)

object Bookmarks {
    private fun prefs(context: Context) = context.getSharedPreferences("lumen_bookmarks", Context.MODE_PRIVATE)

    fun load(context: Context, key: String): List<Bookmark> = runCatching {
        val array = JSONArray(prefs(context).getString(key, "[]"))
        List(array.length()) {
            val o = array.getJSONObject(it)
            Bookmark(o.getLong("t"), o.optString("n"))
        }
    }.getOrDefault(emptyList())

    fun save(context: Context, key: String, list: List<Bookmark>) {
        val array = JSONArray()
        list.forEach { array.put(JSONObject().put("t", it.positionMs).put("n", it.note)) }
        prefs(context).edit().putString(key, array.toString()).apply()
    }
}

private fun stamp(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

private fun saveFrame(context: Context, uri: Uri, positionMs: Long): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    return runCatching {
        val retriever = MediaMetadataRetriever()
        val frame = try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(positionMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
        } finally {
            retriever.release()
        } ?: return false
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Lumen_${System.currentTimeMillis()}.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Lumen")
        }
        val resolver = context.contentResolver
        val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(target)?.use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
    }.getOrDefault(false)
}

@Composable
fun StudySection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val key = PlayerTools.currentKey ?: return
    var marks by remember(key) { mutableStateOf(Bookmarks.load(context, key)) }
    var draftAt by remember(key) { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf("") }

    fun keep(list: List<Bookmark>) {
        marks = list.sortedBy { it.positionMs }
        Bookmarks.save(context, key, marks)
    }

    fun step(direction: Int) {
        val target = (PlayerTools.positionMs + direction * PlayerTools.frameMs).coerceAtLeast(0L)
        PlayerTools.pauseRequest = true
        PlayerTools.seekRequest = target
        PlayerTools.positionMs = target
    }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LumenChip("Bookmark", false, { draftAt = PlayerTools.positionMs; note = "" })
        LumenChip("< Frame", false, { step(-1) })
        LumenChip("Frame >", false, { step(1) })
        if (Build.VERSION.SDK_INT >= 29) {
            LumenChip("Save frame", false, {
                val uri = PlayerTools.currentUri
                val at = PlayerTools.positionMs
                if (uri != null) scope.launch {
                    val ok = withContext(Dispatchers.IO) { saveFrame(context, uri, at) }
                    Toast.makeText(context, if (ok) "Saved to Pictures/Lumen" else "Couldn't save this frame",
                        Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    LumenChip("Open Pomodoro", false, {
        com.example.ui.screens.HomeRoute.timerMode = 0
        com.example.ui.screens.HomeRoute.module = com.example.ui.screens.HomeModule.TIMERS
    })

    marks.forEach { mark ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stamp(mark.positionMs) + "  " + mark.note,
                Modifier.weight(1f).clickable { PlayerTools.seekRequest = mark.positionMs }.padding(vertical = 10.dp),
            )
            TextButton({ keep(marks - mark) }) { Text("Remove") }
        }
    }

    if (marks.isNotEmpty()) {
        LumenChip("Share notes", false, {
            val text = PlayerTools.currentTitle + "\n\n" +
                marks.sortedBy { it.positionMs }.joinToString("\n") {
                    "• " + stamp(it.positionMs) + if (it.note.isBlank()) "" else "  " + it.note
                }
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, "Share notes"))
        })
    }

    draftAt?.let { at ->
        AlertDialog(
            onDismissRequest = { draftAt = null },
            title = { Text("Bookmark at " + stamp(at)) },
            text = { OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }) },
            confirmButton = {
                TextButton({ keep(marks + Bookmark(at, note.trim())); draftAt = null }) { Text("Save") }
            },
            dismissButton = { TextButton({ draftAt = null }) { Text("Cancel") } },
        )
    }
}
