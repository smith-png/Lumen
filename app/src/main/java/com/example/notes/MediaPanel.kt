package com.example.notes

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.compose.ContentFrame
import com.example.playback.LumenPlaybackService
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A moment in a video or song. [id] is a media library number or a content address. */
data class MediaRef(val video: Boolean, val id: String, val ms: Long)

private val MEDIA_LINK = Regex("#@([va])([^@\\[\\]\\s]+)@(\\d+)")

fun mediaRef(text: String): MediaRef? = MEDIA_LINK.find(text)?.let {
  val (kind, id, ms) = it.destructured
  ms.toLongOrNull()?.let { at -> MediaRef(kind == "v", id, at) }
}

/** The link for a typed [time] in the file [playing]. */
fun timeLink(time: String, playing: MediaRef) =
  "[[$time#@${if (playing.video) "v" else "a"}${playing.id}@${timeMs(time)}]]"

fun clock(ms: Long): String {
  val s = ms / 1000
  return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private fun address(video: Boolean, id: String): Uri? = if (id.startsWith("content:")) Uri.parse(id) else id.toLongOrNull()?.let {
  ContentUris.withAppendedId(
    if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it,
  )
}

private fun mediaItem(video: Boolean, id: String, uri: Uri, title: String) = MediaItem.Builder()
  .setMediaId(id)
  .setUri(uri)
  .setMediaMetadata(
    MediaMetadata.Builder().setTitle(title)
      .setMediaType(if (video) MediaMetadata.MEDIA_TYPE_VIDEO else MediaMetadata.MEDIA_TYPE_MUSIC).build(),
  )
  .build()

/**
 * Puts [panel] beside [content] (below it on a tall screen) with a divider to drag.
 * [content] stays composed when the panel opens or closes, so it keeps its state.
 */
@Composable
fun SplitView(open: Boolean, modifier: Modifier, panel: @Composable () -> Unit, content: @Composable () -> Unit) {
  var share by remember { mutableFloatStateOf(0.4f) }
  var size by remember { mutableStateOf(1 to 1) }
  Layout(
    content = {
      Box(propagateMinConstraints = true) { content() }
      if (open) {
        Box(
          Modifier.background(MaterialTheme.colorScheme.outlineVariant).pointerInput(Unit) {
            detectDragGestures { change, drag ->
              change.consume()
              val (w, h) = size
              share = (share - if (w > h) drag.x / w else drag.y / h).coerceIn(0.2f, 0.7f)
            }
          },
        )
        Box(propagateMinConstraints = true) { panel() }
      }
    },
    modifier = modifier,
  ) { children, limits ->
    val w = limits.maxWidth
    val h = limits.maxHeight
    size = w to h
    val across = w > h
    val bar = if (open) 16.dp.roundToPx() else 0
    val side = if (open) ((if (across) w else h) * share).toInt() else 0
    val main = (if (across) w else h) - side - bar
    fun box(length: Int) = if (across) Constraints.fixed(length, h) else Constraints.fixed(w, length)
    val placed = children.mapIndexed { i, child -> child.measure(box(listOf(main, bar, side)[i])) }
    layout(w, h) {
      var at = 0
      placed.forEachIndexed { i, child ->
        if (across) child.place(at, 0) else child.place(0, at)
        at += listOf(main, bar, side)[i]
      }
    }
  }
}

/**
 * A small player for the same playback as the rest of Lumen. [onStamp] gets a link to the
 * current moment; [onFrame], when given, gets the current video picture as JPEG text and size.
 */
@OptIn(UnstableApi::class)
@Composable
fun MediaPanel(
  request: MediaRef?,
  onHandled: () -> Unit,
  onStamp: ((String) -> Unit)?,
  onFrame: ((String, Int, Int) -> Unit)?,
  onClose: () -> Unit,
  onPlaying: (MediaRef?) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var player by remember { mutableStateOf<MediaController?>(null) }
  DisposableEffect(Unit) {
    val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, LumenPlaybackService::class.java)))
      .buildAsync()
    future.addListener({ runCatching { future.get() }.onSuccess { player = it } }, ContextCompat.getMainExecutor(context))
    onDispose {
      player = null
      MediaController.releaseFuture(future)
    }
  }
  var current by remember { mutableStateOf<MediaItem?>(null) }
  var position by remember { mutableLongStateOf(0L) }
  var length by remember { mutableLongStateOf(0L) }
  var playing by remember { mutableStateOf(false) }
  var dragged by remember { mutableStateOf<Float?>(null) }
  LaunchedEffect(player) {
    val from = player ?: return@LaunchedEffect
    while (true) {
      current = from.currentMediaItem
      position = from.currentPosition.coerceAtLeast(0L)
      length = from.duration.coerceAtLeast(0L)
      playing = from.isPlaying
      delay(400)
    }
  }
  val video = current?.mediaMetadata?.mediaType == MediaMetadata.MEDIA_TYPE_VIDEO
  val title = current?.mediaMetadata?.title?.toString().orEmpty()
  val now = current?.mediaId?.takeIf { it.isNotEmpty() }?.let { MediaRef(video, it, 0L) }
  LaunchedEffect(now) { onPlaying(now) }
  DisposableEffect(Unit) { onDispose { onPlaying(null) } }

  LaunchedEffect(player, request) {
    val to = player ?: return@LaunchedEffect
    val wanted = request ?: return@LaunchedEffect
    if (to.currentMediaItem?.mediaId == wanted.id) to.seekTo(wanted.ms)
    else {
      val uri = address(wanted.video, wanted.id)
      if (uri == null) toast(context, "That file can't be found")
      else {
        to.setMediaItem(mediaItem(wanted.video, wanted.id, uri, displayName(context, uri)), wanted.ms)
        to.prepare()
      }
    }
    to.play()
    onHandled()
  }

  val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    val to = player
    if (uri != null && to != null) {
      // Keeps the file readable so a saved timestamp still works later.
      runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      val isVideo = context.contentResolver.getType(uri)?.startsWith("audio") != true
      to.setMediaItem(mediaItem(isVideo, uri.toString(), uri, displayName(context, uri)))
      to.prepare()
      to.play()
    }
  }
  // Video has no business playing once its picture is off screen.
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (video) player?.pause() }

  Surface(color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize().padding(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title.ifEmpty { "Nothing playing" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton({ pick.launch(arrayOf("video/*", "audio/*")) }) { Text("Open") }
        TextButton({
          if (video) player?.pause()
          onClose()
        }) { Text("Close") }
      }
      Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
        val shown = player
        if (shown != null && video) ContentFrame(player = shown, modifier = Modifier.fillMaxSize())
        else if (current != null) Text(title)
        else Text("Open a video or a song")
      }
      Slider(
        dragged ?: if (length > 0) position.toFloat() / length else 0f,
        { dragged = it },
        enabled = length > 0,
        onValueChangeFinished = {
          dragged?.let { player?.seekTo((it * length).toLong()) }
          dragged = null
        },
      )
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ player?.let { if (it.isPlaying) it.pause() else it.play() } }) { Text(if (playing) "Pause" else "Play") }
        Text("${clock(position)} / ${clock(length)}", Modifier.weight(1f), maxLines = 1)
      }
      Row {
        val id = current?.mediaId.orEmpty()
        if (onStamp != null) TextButton({
          val now = player?.currentPosition ?: 0L
          val label = NoteStore.clean("${clock(now).replace(':', '.')} $title")
          onStamp("[[$label#@${if (video) "v" else "a"}$id@$now]]")
        }, enabled = id.isNotEmpty()) { Text("Add timestamp") }
        if (onFrame != null && video) TextButton({
          val uri = address(true, id)
          val now = player?.currentPosition ?: 0L
          if (uri != null) scope.launch {
            val frame = withContext(Dispatchers.IO) { frame(context, uri, now) }
            if (frame == null) toast(context, "Could not save that frame")
            else onFrame(frame.first, frame.second, frame.third)
          }
        }) { Text("Save frame") }
      }
    }
  }
}

private fun displayName(context: Context, uri: Uri): String =
  com.example.ui.player.resolveDisplayName(context, uri).orEmpty()

private fun frame(context: Context, uri: Uri, ms: Long): Triple<String, Int, Int>? = runCatching {
  val reader = MediaMetadataRetriever()
  try {
    reader.setDataSource(context, uri)
    val full = reader.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST)!!
    val scale = minOf(1f, 1200f / maxOf(full.width, full.height))
    val small = Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
    val out = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, 85, out)
    Triple(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), small.width, small.height)
  } finally {
    reader.release()
  }
}.getOrNull()

private fun toast(context: Context, message: String) =
  android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
