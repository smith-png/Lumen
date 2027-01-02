package com.example.together

import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import kotlinx.coroutines.launch
import org.json.JSONObject

/** A Supabase project that hosts rooms. An empty ref is the Lumen default. */
data class Server(val ref: String, val url: String, val key: String) {
    val label get() = if (ref.isEmpty()) "Lumen default" else "$ref.supabase.co"

    companion object {
        val DEFAULT = Server("", BuildConfig.SUPABASE_URL.trimEnd('/'), BuildConfig.SUPABASE_KEY)
        private val address = Regex("(?:https://)?([a-z0-9]{20})(?:\\.supabase\\.co)?/?")
        private val publishable = Regex("sb_publishable_[A-Za-z0-9_-]{10,100}")

        /** Only public keys: a publishable key or a legacy anon key, never a secret one. */
        private fun isPublic(key: String) = publishable.matches(key) || runCatching {
            val body = Base64.decode(key.split(".")[1], Base64.URL_SAFE)
            JSONObject(String(body)).getString("role") == "anon"
        }.getOrDefault(false)

        /** Accepts a project URL or ref; null if either value is unusable. */
        fun of(urlOrRef: String, key: String): Server? {
            val ref = address.matchEntire(urlOrRef.trim())?.groupValues?.get(1) ?: return null
            val clean = key.trim()
            return if (isPublic(clean)) Server(ref, "https://$ref.supabase.co", clean) else null
        }

        /** The server a room link names. No fragment means the default; null means a broken one. */
        fun fromLink(link: String): Server? {
            val fragment = link.substringAfter('#', "").takeWhile { !it.isWhitespace() }
            if (!fragment.startsWith("ref=")) return DEFAULT
            val values = fragment.split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            return of(values["ref"].orEmpty(), values["key"].orEmpty())
        }
    }
}

/** Settings: choose the Lumen default or your own Supabase project. */
@Composable
internal fun ServerPicker() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val chosen = Together.chosen
    var own by remember { mutableStateOf(chosen.ref.isNotEmpty()) }
    var url by remember { mutableStateOf(if (chosen.ref.isEmpty()) "" else chosen.url) }
    var key by remember { mutableStateOf(chosen.key.takeIf { chosen.ref.isNotEmpty() }.orEmpty()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { Together.useChosen() }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Server", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!own, { own = false; message = ""; Together.choose(context, Server.DEFAULT) }, { Text("Lumen default") })
            FilterChip(own, { own = true }, { Text("My Supabase") })
        }
        val uri = androidx.compose.ui.platform.LocalUriHandler.current
        androidx.compose.material3.TextButton({ runCatching { uri.openUri("https://lumen-web-zeta.vercel.app/setup/") } }) {
            Text("How to set up your own Supabase")
        }
        if (own) {
            OutlinedTextField(
                url, { url = it; message = "" }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Project URL") }, shape = RoundedCornerShape(16.dp),
            )
            OutlinedTextField(
                key, { key = it; message = "" }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Publishable key") }, shape = RoundedCornerShape(16.dp),
            )
            Button({
                val server = Server.of(url, key)
                if (server == null) {
                    message = "Check the URL and use the publishable key, not a secret key."
                } else {
                    busy = true
                    scope.launch {
                        if (Together.test(server)) {
                            Together.choose(context, server)
                            message = "Connected. Using this server."
                        } else {
                            message = "Could not connect. Check the values and that the setup SQL ran."
                        }
                        busy = false
                    }
                }
            }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "Testing…" else "Test and use") }
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
        }
        Text("In use: ${chosen.label}", style = MaterialTheme.typography.bodySmall)
    }
}
