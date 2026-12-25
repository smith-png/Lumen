package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.icons.Ph

enum class LibraryLayout(val label: String) { GRID("Grid"), LIST("List"), CARD("Card") }

/** Each page remembers its own layout. */
object Layouts {
    private val chosen = mutableStateMapOf<String, LibraryLayout>()

    private fun prefs(context: Context) = context.getSharedPreferences("library_layouts", Context.MODE_PRIVATE)

    fun of(context: Context, page: String): LibraryLayout = chosen[page]
        ?: LibraryLayout.entries.firstOrNull { it.name == prefs(context).getString(page, null) }
        ?: if (page == "music" || page == "folder") LibraryLayout.LIST else LibraryLayout.GRID

    fun next(context: Context, page: String) {
        val value = LibraryLayout.entries[(of(context, page).ordinal + 1) % LibraryLayout.entries.size]
        chosen[page] = value
        prefs(context).edit().putString(page, value.name).apply()
    }
}

@Composable
fun rememberLayout(page: String): LibraryLayout = Layouts.of(LocalContext.current, page)

fun LibraryLayout.cells(isTablet: Boolean): GridCells = GridCells.Adaptive(
    minSize = when (this) {
        LibraryLayout.GRID -> if (isTablet) 196.dp else 148.dp
        LibraryLayout.LIST -> 310.dp
        LibraryLayout.CARD -> if (isTablet) 340.dp else 320.dp
    },
)

/** Shows the current layout; tap for the next one. */
@Composable
fun LayoutButton(page: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val layout = rememberLayout(page)
    val haptics = rememberLumenHaptics()
    IconButton(
        onClick = {
            haptics.tick()
            Layouts.next(context, page)
        },
        modifier = modifier.testTag("layout_button_$page"),
    ) {
        Icon(
            imageVector = when (layout) {
                LibraryLayout.GRID -> Ph.SquaresFour
                LibraryLayout.LIST -> Ph.Rows
                LibraryLayout.CARD -> Ph.Card
            },
            contentDescription = "${layout.label} layout, tap to change",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
