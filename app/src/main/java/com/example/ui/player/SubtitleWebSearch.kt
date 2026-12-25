package com.example.ui.player

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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

private fun download(context: Context, id: Long, url: String, agent: String): File {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.setRequestProperty("User-Agent", agent)
    CookieManager.getInstance().getCookie(url)?.let { connection.setRequestProperty("Cookie", it) }
    var bytes = connection.inputStream.use { it.readBytes() }
    var extension = url.substringBefore('?').substringAfterLast('.').lowercase()
    if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && entry.name.substringAfterLast('.').lowercase() !in extensions) {
                entry = zip.nextEntry
            }
            extension = checkNotNull(entry).name.substringAfterLast('.').lowercase()
            bytes = zip.readBytes()
        }
    }
    check(extension in extensions)
    extensions.forEach { File(context.filesDir, "subtitle_$id.$it").delete() }
    return File(context.filesDir, "subtitle_$id.$extension").apply { writeBytes(bytes) }
}

@Composable
fun SubtitleWebSearch(title: String, mediaId: Long, onDownloaded: (File) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.systemBarsPadding()) {
                PillAction("Close", onDismiss, Modifier.padding(horizontal = 12.dp))
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { viewContext ->
                        WebView(viewContext).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            // Stay on SubDL so ad redirects are ignored
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val host = request.url.host.orEmpty()
                                    return !(host == "subdl.com" || host.endsWith(".subdl.com"))
                                }
                            }
                            setDownloadListener { url, agent, _, _, _ ->
                                scope.launch {
                                    runCatching { withContext(Dispatchers.IO) { download(context, mediaId, url, agent) } }
                                        .onSuccess(onDownloaded)
                                        .onFailure { Toast.makeText(context, "Couldn't load that subtitle", Toast.LENGTH_SHORT).show() }
                                }
                            }
                            loadUrl("https://subdl.com/search/" + Uri.encode(title))
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
    }
}
