package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Companions
import com.example.data.PlaybackPositionStore
import com.example.data.key
import com.example.model.MediaItem
import com.example.model.VideoItem
import com.example.ui.icons.Ph
import com.example.viewmodel.LumenViewModel
import kotlinx.coroutines.launch

/** A thin accent outline and tick drawn over picked artwork or a picked row. */
@Composable
fun Modifier.selectionMark(item: MediaItem, radius: Dp = 20.dp, row: Boolean = false): Modifier {
    if (item.key() !in ItemActions.selected) return this
    val fill = MaterialTheme.colorScheme.primary
    val tick = MaterialTheme.colorScheme.onPrimary
    return drawWithContent {
        drawContent()
        val corner = radius.toPx()
        val inner = if (row) 3.dp.toPx() else 0f
        drawRoundRect(
            fill.copy(alpha = 0.08f),
            topLeft = Offset(0f, inner),
            size = Size(size.width, size.height - inner * 2),
            cornerRadius = CornerRadius(corner),
        )
        val line = 1.5.dp.toPx()
        // List rows keep a gap, so neighbouring frames don't touch.
        val gap = if (row) 3.dp.toPx() else 0f
        drawRoundRect(
            fill,
            topLeft = Offset(line / 2, gap + line / 2),
            size = Size(size.width - line, size.height - gap * 2 - line),
            cornerRadius = CornerRadius(corner - line / 2),
            style = Stroke(line),
        )
        val r = 12.dp.toPx()
        // Rows put the tick where the play button was; cards keep it in the corner.
        val c = Offset(
            size.width - r - if (row) 12.dp.toPx() else 8.dp.toPx(),
            if (row) size.height / 2 else r + 8.dp.toPx(),
        )
        drawCircle(fill, r, c)
        val mid = c + Offset(-r * 0.12f, r * 0.34f)
        drawLine(tick, c + Offset(-r * 0.48f, 0f), mid, 2.dp.toPx(), StrokeCap.Round)
        drawLine(tick, mid, c + Offset(r * 0.48f, -r * 0.32f), 2.dp.toPx(), StrokeCap.Round)
    }
}

private class Act(val label: String, val icon: ImageVector?, val run: () -> Unit)

/** Replaces the library header while items are picked. Only actions that apply are shown. */
@Composable
fun SelectionHeader(viewModel: LumenViewModel, playing: Boolean) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val items = ItemActions.selected.values.toList()
    val one = items.singleOrNull()
    val progress = rememberWatchProgress()
    val started = items.all { it is VideoItem && continueWatching(listOf(it), progress).isNotEmpty() }
    var menu by remember { mutableStateOf(false) }
    val files = { ItemActions.files }

    BackHandler { ItemActions.clear() }

    fun done(block: () -> Unit) {
        block()
        ItemActions.clear()
    }

    val queue = if (!playing) emptyList() else listOf(
        Act("Play next", Ph.Queue) {
            done { items.asReversed().forEach { viewModel.enqueue(it, next = true) } }
        },
        Act("Add to queue", Ph.ListPlus) {
            done { items.forEach { viewModel.enqueue(it, next = false) } }
        },
    )
    val main = buildList {
        add(Act("Add to playlist", Ph.Playlist) { ItemActions.pickingPlaylist = true })
        add(Act("Share", Ph.ShareNetwork) { done { files()?.share?.invoke(items) } })
        if (files()?.canEdit != false) {
            add(Act("Delete", Ph.Trash) { files()?.delete?.invoke(items) { ItemActions.clear() } })
        }
    }
    val together = if (one !is VideoItem || !com.example.together.Together.available) null else Act("Watch together", Ph.UsersThree) {
        done {
            com.example.together.Together.leave()
            com.example.together.Together.startFor = one.id.toString()
            viewModel.playMedia(one, listOf(one), "together")
        }
    }
    val extra = buildList {
        if (com.example.share.ShareActivity.supported) {
            add(Act("Share nearby", null) {
                done { com.example.share.ShareActivity.prepare(context, items.map { it.contentUri })
                    com.example.ui.screens.HomeRoute.module = com.example.ui.screens.HomeModule.SHARE }
            })
        }
        if (one != null) {
            if (files()?.canEdit != false) add(Act("Rename", null) { done { files()?.rename?.invoke(one) } })
            add(Act("File info", null) { done { files()?.info?.invoke(one) } })
        }
        if (items.map { it.bucketId }.distinct().size == 1) {
            add(Act("Hide this folder", null) {
                done {
                    Companions.hide(context, items.first().bucketId, items.first().bucketName)
                    viewModel.rescanLibrary()
                }
            })
        }
    }
    val resume = if (!started) emptyList() else listOf(
        Act("Remove from Continue Watching", Ph.MinusCircle) {
            val ids = items.map { it.id }
            scope.launch {
                val store = PlaybackPositionStore(context)
                ids.forEach { store.clearPosition(it) }
                ItemActions.clear()
            }
        },
    )

    BoxWithConstraints(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .padding(top = 10.dp, bottom = 6.dp),
    ) {
        // Narrow screens keep three icons and move the rest into the menu.
        val wide = maxWidth >= 600.dp
        val icons = if (wide) listOfNotNull(together) + queue + main + resume else main
        val listed = if (wide) extra else listOfNotNull(together) + queue + resume + extra
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton({ ItemActions.clear() }) { Icon(Ph.X, "Cancel selection") }
            Text(
                "${items.size} selected", Modifier.weight(1f).padding(start = 4.dp),
                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            icons.forEach { act -> IconButton(act.run) { Icon(act.icon!!, act.label) } }
            if (listed.isNotEmpty()) Box {
                IconButton({ menu = true }) { Icon(Ph.DotsThreeVertical, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listed.forEach { act ->
                        DropdownMenuItem(text = { Text(act.label) }, onClick = { menu = false; act.run() })
                    }
                }
            }
        }
    }
}
