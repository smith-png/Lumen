package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.example.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One release on GitHub that is newer than this app. */
internal data class Release(
    val version: String,
    val notes: String,
    val size: Long,
    val url: String,
    val sha256: String,
)

internal sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val part: Float) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

/** A message that is safe to show as it is. */
private class Problem(message: String) : Exception(message)

/** Manual app update from GitHub releases. Nothing runs unless it is asked for. */
internal object Updater {
    private const val LATEST = "https://api.github.com/repos/smith-png/Lumen/releases/latest"

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    // Outlives the Settings page, so a download carries on when you leave it.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    private fun folder(context: Context) = File(context.cacheDir, "updates")

    fun check(context: Context) {
        val app = context.applicationContext
        job?.cancel()
        state = UpdateState.Checking
        job = scope.launch {
            state = attempt(null) {
                withContext(Dispatchers.IO) {
                    folder(app).deleteRecursively()
                    val release = latest()
                    if (release == null) UpdateState.UpToDate else UpdateState.Available(release)
                }
            }
        }
    }

    fun download(context: Context, release: Release) {
        val app = context.applicationContext
        job?.cancel()
        state = UpdateState.Downloading(release, 0f)
        job = scope.launch {
            state = attempt(release) {
                withContext(Dispatchers.IO) {
                    val dir = folder(app).apply { deleteRecursively(); mkdirs() }
                    if (dir.usableSpace < release.size + 50L * 1024 * 1024) {
                        throw Problem("Not enough storage. Free some space and try again.")
                    }
                    val file = File(dir, "Lumen-${release.version}.apk")
                    fetch(release, file) { part ->
                        scope.launch {
                            if (state is UpdateState.Downloading) state = UpdateState.Downloading(release, part)
                        }
                    }
                    verify(app, file, release)
                    UpdateState.Ready(release, file)
                }
            }
        }
    }

    fun cancel(context: Context) {
        val current = state
        job?.cancel()
        folder(context).deleteRecursively()
        state = if (current is UpdateState.Downloading) UpdateState.Available(current.release) else UpdateState.Idle
    }

    /** Back to the start once the sheet is closed; a running or finished download is kept. */
    fun dismiss() {
        if (state !is UpdateState.Downloading && state !is UpdateState.Ready) state = UpdateState.Idle
    }

    /** Opens Android's installer, or first the switch that lets Lumen ask it. */
    fun install(context: Context, file: File) {
        runCatching {
            if (!context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { state = UpdateState.Failed("Android's installer did not open. Try again.") }
    }

    /** Removes downloaded files that are already installed or older. */
    fun cleanUp(context: Context) {
        folder(context).listFiles()?.forEach {
            val version = it.name.removePrefix("Lumen-").removeSuffix(".apk")
            if (!newer(version, BuildConfig.VERSION_NAME)) it.delete()
        }
    }

    private suspend fun attempt(release: Release?, block: suspend () -> UpdateState): UpdateState = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Problem) {
        UpdateState.Failed(e.message.orEmpty(), release)
    } catch (e: UnknownHostException) {
        UpdateState.Failed("No internet connection.", release)
    } catch (e: IOException) {
        UpdateState.Failed("The connection broke. Check your internet and try again.", release)
    } catch (e: Exception) {
        UpdateState.Failed("The update could not be read. Try again later.", release)
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", "Lumen/${BuildConfig.VERSION_NAME}")
        val code = connection.responseCode
        if (code == 200) return connection
        connection.disconnect()
        throw Problem(
            when (code) {
                403, 429 -> "GitHub is limiting requests. Try again in an hour."
                404 -> "No release was found on GitHub."
                else -> "GitHub did not answer (error $code). Try again later."
            },
        )
    }

    private fun latest(): Release? {
        val connection = open(LATEST)
        val json = try {
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
        val version = json.getString("tag_name").removePrefix("v")
        if (!newer(version, BuildConfig.VERSION_NAME)) return null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") }
            ?: throw Problem("Version $version has no app file yet. Try again in a few minutes.")
        val digest = apk.optString("digest")
        if (!digest.startsWith("sha256:")) throw Problem("Version $version has no checksum, so it was not downloaded.")
        return Release(
            version = version,
            notes = json.optString("body").takeUnless { it == "null" }.orEmpty().replace("**", "").trim(),
            size = apk.getLong("size"),
            url = apk.getString("browser_download_url"),
            sha256 = digest.removePrefix("sha256:"),
        )
    }

    private suspend fun fetch(release: Release, file: File, progress: (Float) -> Unit) {
        val connection = open(release.url)
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = 0
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        val percent = (done * 100 / release.size.coerceAtLeast(1)).toInt()
                        if (percent != shown) {
                            shown = percent
                            progress((percent / 100f).coerceAtMost(1f))
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Checksum, package name, signing key and version, all before Android sees the file. */
    private fun verify(context: Context, file: File, release: Release) {
        fun refuse(why: String): Nothing {
            file.delete()
            throw Problem(why)
        }
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                hash.update(buffer, 0, read)
            }
        }
        val hex = hash.digest().joinToString("") { "%02x".format(it) }
        if (file.length() != release.size || !hex.equals(release.sha256, ignoreCase = true)) {
            refuse("The download was damaged. Try again.")
        }
        val packages = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val new = packages.getPackageArchiveInfo(file.path, flags) ?: refuse("The download is not an app file.")
        val old = packages.getPackageInfo(context.packageName, flags)
        if (new.packageName != context.packageName) refuse("The download is a different app.")
        val newKeys = keys(new)
        if (newKeys.isEmpty() || newKeys != keys(old)) {
            refuse("The new version is signed with a different key, so it cannot update this one.")
        }
        if (code(new) <= code(old)) refuse("The download is not newer than this app.")
    }

    private fun keys(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners
            else @Suppress("DEPRECATION") info.signatures
        return signatures?.map { it.toCharsString() }?.toSet().orEmpty()
    }

    private fun code(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()

    private fun newer(version: String, than: String): Boolean {
        fun parts(v: String) = v.split(".").map { it.toIntOrNull() ?: 0 }
        val a = parts(version)
        val b = parts(than)
        for (i in 0 until maxOf(a.size, b.size)) {
            val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (difference != 0) return difference > 0
        }
        return false
    }
}
