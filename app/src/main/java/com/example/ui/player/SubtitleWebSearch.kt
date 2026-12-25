package com.example.ui.player

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.example.BuildConfig
import com.example.ui.components.LumenChip
import org.json.JSONObject
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MimeTypes
import com.example.ui.components.PillAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

private val extensions = listOf("srt", "vtt", "ass", "ssa")

fun savedSubtitle(context: Context, id: Long): File? =
    extensions.map { File(context.filesDir, "subtitle_$id.$it") }.firstOrNull { it.exists() }

fun subtitleMime(name: String): String = when (name.substringAfterLast('.').lowercase()) {
    "vtt" -> MimeTypes.TEXT_VTT
    "ass", "ssa" -> MimeTypes.TEXT_SSA
    else -> MimeTypes.APPLICATION_SUBRIP
}

private val episodeTag = Regex("(?i)s(\\d{1,2})[ ._-]?e(\\d{1,3})")

private fun cleanTitle(title: String): String = title
    .replace(Regex("(?i)\\.(mkv|mp4|avi|webm|mov)$"), "")
    .replace(Regex("\\[[^]]*]"), " ")
    .replace('.', ' ').replace('_', ' ')
    .split(Regex("(?i)\\b(s\\d{1,2} ?e\\d{1,3}|(19|20)\\d\\d|480p|720p|1080p|2160p|web-?dl|webrip|bluray|hdtv)\\b"))
    .first().trim(' ', '-', '(')

private class Found(val name: String, val detail: String, val path: String)

private fun search(key: String, query: String, language: String, title: String): List<Found> {
    var url = "https://api.subdl.com/api/v1/subtitles?api_key=${Uri.encode(key)}" +
        "&film_name=${Uri.encode(query)}&languages=$language&subs_per_page=30"
    episodeTag.find(title)?.let {
        url += "&type=tv&season_number=${it.groupValues[1].toInt()}&episode_number=${it.groupValues[2].toInt()}"
    }
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15000
    connection.readTimeout = 15000
    check(connection.responseCode !in listOf(401, 403)) { "SubDL rejected the API key" }
    check(connection.responseCode != 429) { "Daily search limit reached" }
    val stream = if (connection.responseCode < 400) connection.inputStream else connection.errorStream
    val json = JSONObject(stream.bufferedReader().use { it.readText() })
    val list = json.optJSONArray("subtitles") ?: return emptyList()
    return (0 until list.length()).map { list.getJSONObject(it) }.map {
        Found(
            it.optString("release_name", it.optString("name")),
            listOf(it.optString("lang"), it.optString("author")).filter(String::isNotBlank).joinToString(" • "),
            it.getString("url"),
        )
    }
}

private fun download(context: Context, id: Long, path: String, title: String): File {
    val connection = URL("https://dl.subdl.com$path").openConnection() as HttpURLConnection
    connection.connectTimeout = 15000
    connection.readTimeout = 15000
    var bytes = connection.inputStream.use { it.readBytes() }
    var extension = "srt"
    if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        val wanted = episodeTag.find(title)?.groupValues?.let { it[1].toInt() to it[2].toInt() }
        val files = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name.substringAfterLast('.').lowercase() in extensions) files += entry.name to zip.readBytes()
            }
        }
        // In a season pack, take the file for this episode
        val match = files.firstOrNull { (name, _) ->
            episodeTag.find(name)?.groupValues?.let { it[1].toInt() to it[2].toInt() } == wanted
        } ?: files.single()
        extension = match.first.substringAfterLast('.').lowercase()
        bytes = match.second
    }
    extensions.forEach { File(context.filesDir, "subtitle_$id.$it").delete() }
    return File(context.filesDir, "subtitle_$id.$extension").apply { writeBytes(bytes) }
}

@Composable
fun SubtitleWebSearch(title: String, mediaId: Long, onDownloaded: (File) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("subtitle_search", Context.MODE_PRIVATE) }
    var key by remember { mutableStateOf(BuildConfig.SUBDL_API_KEY.ifBlank { prefs.getString("key", "").orEmpty() }) }
    var typedKey by remember { mutableStateOf("") }
    var query by remember { mutableStateOf(cleanTitle(title)) }
    var language by remember { mutableStateOf(prefs.getString("language", "EN") ?: "EN") }
    var results by remember { mutableStateOf<List<Found>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        status = ""
        scope.launch {
            runCatching { block() }.onFailure { status = it.message ?: "Something went wrong" }
            busy = false
        }
    }
    fun find() = run {
        results = emptyList()
        results = withContext(Dispatchers.IO) { search(key, query, language, title) }
        if (results.isEmpty()) status = "No subtitles found. Try a shorter name."
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.systemBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillAction("Close", onDismiss)
                if (key.isBlank()) {
                    Text("Paste your free SubDL API key (from your SubDL account)")
                    OutlinedTextField(typedKey, { typedKey = it }, Modifier.fillMaxWidth(), singleLine = true)
                    PillAction("Save key", {
                        key = typedKey.trim()
                        prefs.edit().putString("key", key).apply()
                    }, primary = true)
                } else {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true)
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        listOf("EN" to "English", "HI" to "Hindi", "ES" to "Spanish", "FR" to "French", "AR" to "Arabic")
                            .forEach { (code, label) ->
                                LumenChip(label, language == code, {
                                    language = code
                                    prefs.edit().putString("language", code).apply()
                                })
                            }
                    }
                    PillAction("Search", { find() }, Modifier.fillMaxWidth(), primary = true)
                    if (BuildConfig.SUBDL_API_KEY.isBlank()) {
                        PillAction("Change API key", { key = "" })
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (status.isNotBlank()) Text(status)
                LazyColumn(Modifier.weight(1f)) {
                    items(results) { item ->
                        Column(
                            Modifier.fillMaxWidth().clickable {
                                run {
                                    onDownloaded(withContext(Dispatchers.IO) { download(context, mediaId, item.path, title) })
                                }
                            }.padding(vertical = 12.dp),
                        ) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium)
                            Text(item.detail, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
