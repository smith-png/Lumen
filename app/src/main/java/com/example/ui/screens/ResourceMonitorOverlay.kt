package com.example.ui.screens

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Process
import android.os.storage.StorageManager
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.monitor.ResourceMonitor
import com.example.ui.components.rememberDialogMotion
import com.example.ui.icons.Ph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A small task manager for Lumen itself. */
@Composable
internal fun ResourceMonitorOverlay(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val (motion, close) = rememberDialogMotion()
    val leave = { close(onDismiss) }
    DisposableEffect(Unit) {
        ResourceMonitor.show()
        onDispose { ResourceMonitor.hide() }
    }
    val storage by produceState("Checking\u2026") { value = withContext(Dispatchers.IO) { storage(context) } }

    Dialog(leave, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            motion.padding(16.dp).widthIn(max = 720.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Resource monitor", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(leave) { Icon(Ph.X, "Close") }
                }
                SwitchRow(
                    "Keep recording",
                    "Keeps 5 minutes instead of 1, also while Lumen is in the background. Uses a little power.",
                    ResourceMonitor.keep,
                    ResourceMonitor::keepRecording,
                )
                val pinnable = LocalConfiguration.current.smallestScreenWidthDp >= 600
                BoxWithConstraints(Modifier.padding(horizontal = 24.dp)) {
                    val charts: List<@Composable (Modifier) -> Unit> = List(METRICS) { i ->
                        { m: Modifier ->
                            Column(m) {
                                MetricChart(i, Modifier.fillMaxWidth())
                                if (pinnable) {
                                    val pinned = ResourceMonitor.pinned == i
                                    TextButton({ ResourceMonitor.pinned = if (pinned) null else i }) {
                                        Text(if (pinned) "Unpin" else "Pin to corner")
                                    }
                                }
                            }
                        }
                    }
                    val columns = if (maxWidth >= 520.dp) 2 else 1
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        charts.chunked(columns).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                row.forEach { it(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Text("Storage", style = MaterialTheme.typography.titleSmall)
                    Text(storage, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Frames are counted on the screen behind this panel; a still screen draws few.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private const val METRICS = 6

@Composable
internal fun MetricChart(index: Int, modifier: Modifier) {
    val context = LocalContext.current
    val samples = ResourceMonitor.samples
    val last = samples.lastOrNull()
    val span = if (ResourceMonitor.keep) 300 else 60
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    when (index) {
        0 -> Chart("Processor", last?.let { "%.1f%%".format(it.cpu) }, samples.map { it.cpu }, span, modifier, floor = 10f)
        1 -> Chart("Memory", last?.let { "${size(it.memory)} \u00b7 ${size(it.free)} free" }, samples.map { it.memory.toFloat() }, span, modifier)
        2 -> Chart("Download", last?.let { "${size(it.down)}/s" }, samples.map { it.down.toFloat() }, span, modifier, floor = 10_000f)
        3 -> Chart("Upload", last?.let { "${size(it.up)}/s" }, samples.map { it.up.toFloat() }, span, modifier, floor = 10_000f)
        4 -> Chart("Frames drawn", last?.let { "${it.frames}/s \u00b7 ${it.slow} slow" }, samples.map { it.frames.toFloat() }, span, modifier, floor = 60f)
        else -> Chart("Threads", last?.threads?.toString(), samples.map { it.threads.toFloat() }, span, modifier)
    }
}

/** The pinned graph, floating top right over other screens. Tablets only. */
@Composable
internal fun PinnedGraph() {
    val index = ResourceMonitor.pinned ?: return
    if (ResourceMonitor.open || LocalConfiguration.current.smallestScreenWidthDp < 600) return
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density) + with(density) { 8.dp.roundToPx() }
    val end = with(density) { 12.dp.roundToPx() }
    Popup(alignment = Alignment.TopEnd, offset = IntOffset(-end, top)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(Modifier.width(220.dp)) {
                MetricChart(index, Modifier.fillMaxWidth().padding(12.dp))
                IconButton({ ResourceMonitor.pinned = null }, Modifier.align(Alignment.TopEnd)) {
                    Icon(Ph.X, "Unpin graph", Modifier.size(16.dp))
                }
            }
        }
    }
}

/** A line graph of the latest [span] seconds, newest at the right. */
@Composable
private fun Chart(title: String, now: String?, values: List<Float>, span: Int, modifier: Modifier, floor: Float = 1f) {
    val line = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.outlineVariant
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(now ?: "\u2026", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(64.dp)) {
            drawLine(rail, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height), 1.dp.toPx())
            if (values.size < 2) return@Canvas
            val top = maxOf(values.max() * 1.15f, floor)
            val step = size.width / (span - 1)
            val start = size.width - step * (values.size - 1)
            val path = Path()
            values.forEachIndexed { i, v ->
                val x = start + step * i
                val y = size.height * (1f - v / top)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, line, style = Stroke(2.dp.toPx()))
            path.lineTo(size.width, size.height)
            path.lineTo(start, size.height)
            path.close()
            drawPath(path, line.copy(alpha = 0.12f))
        }
    }
}

private fun storage(context: Context): String = runCatching {
    val stats = context.getSystemService(StorageStatsManager::class.java)
        .queryStatsForPackage(StorageManager.UUID_DEFAULT, context.packageName, Process.myUserHandle())
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    "App ${size(stats.appBytes)} \u00b7 Data ${size(stats.dataBytes)}, of which cache ${size(stats.cacheBytes)}"
}.getOrDefault("Not available")
