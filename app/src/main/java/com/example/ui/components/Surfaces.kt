package com.example.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** A hairline under a flat row, starting where its text starts. */
@Composable
fun Modifier.rowDivider(start: Dp = 0.dp): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val inset = start.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        val y = size.height - 0.5.dp.toPx()
        drawLine(
            color,
            Offset(if (rtl) 0f else inset, y),
            Offset(if (rtl) size.width - inset else size.width, y),
            1.dp.toPx(),
        )
    }
}

/** Soft accent fill for covers without artwork, so they stay visible on black. */
@Composable
fun coverTint(): Color =
    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.background)
