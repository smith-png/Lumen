package com.example.ui.player

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.playback.PlayerTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** The video frame near the point being dragged to. */
@Composable
fun SeekThumbnail(positionMs: Long) {
    val context = LocalContext.current.applicationContext
    val uri = PlayerTools.currentUri ?: return
    if (PlayerTools.videoSize == null) return
    val position by rememberUpdatedState(positionMs)
    var frame by remember(uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uri) {
        val retriever = MediaMetadataRetriever()
        try {
            withContext(Dispatchers.IO) {
                runCatching { retriever.setDataSource(context, uri) }
            }
            // Only the newest position is read; older ones are skipped while a frame loads.
            snapshotFlow { position / 1000 }.conflate().collect { second ->
                val next = withContext(Dispatchers.IO) {
                    runCatching {
                        val timeUs = second * 1_000_000L
                        val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        if (Build.VERSION.SDK_INT >= 27) {
                            retriever.getScaledFrameAtTime(timeUs, option, 320, 320)
                        } else {
                            retriever.getFrameAtTime(timeUs, option)
                        }
                    }.getOrNull()
                }
                if (next != null) frame = next
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    frame?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.padding(bottom = 6.dp).sizeIn(maxWidth = 200.dp, maxHeight = 120.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
    }
}
