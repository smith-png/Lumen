package com.example.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** The colour around the content panel, as on the Videos screen. */
@Composable
fun frameColor(): Color =
  if (MaterialTheme.colorScheme.background.luminance() < 0.5f) MaterialTheme.colorScheme.surfaceContainerLowest
  else MaterialTheme.colorScheme.surfaceContainerLow

/** Lumen's tablet layout: an icon rail beside a rounded, outlined panel. */
@Composable
fun NotesFrame(modifier: Modifier, rail: @Composable () -> Unit, content: @Composable BoxScope.() -> Unit) {
  val shape = RoundedCornerShape(24.dp)
  CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    // Phones get a bottom bar, like the media library; there is no room for a side rail.
    if (androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600) Column(
      modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
      Box(Modifier.weight(1f).fillMaxWidth(), content = content)
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Row(
        Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) { rail() }
    } else Row(modifier.fillMaxSize()) {
      Column(
        Modifier.width(80.dp).fillMaxHeight().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) { rail() }
      Box(
        Modifier.weight(1f).fillMaxHeight().padding(top = 4.dp, end = 8.dp, bottom = 8.dp)
          .clip(shape).background(MaterialTheme.colorScheme.background)
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        content = content,
      )
    }
  }
}

@Composable
fun RailIcon(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
  Box(
    Modifier.size(56.dp, 46.dp).clip(RoundedCornerShape(50))
      .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
      .selectable(selected, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icon, label, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
  }
}
