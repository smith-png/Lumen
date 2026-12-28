package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.icons.Ph

/** Extra space inside the tablet panel, so module titles line up with the library titles. */
val LocalHeaderInset = staticCompositionLocalOf { PaddingValues(0.dp) }

/** 28sp on tablets and 22sp on phones. */
@Composable
fun pageTitleStyle(): TextStyle =
    if (LocalConfiguration.current.smallestScreenWidthDp >= 600) MaterialTheme.typography.headlineMedium
    else MaterialTheme.typography.headlineSmall

/**
 * The one page header. It adds its own side padding, so place it outside any padded column.
 * [back] shows an arrow; otherwise the menu button shows where there is one.
 */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    back: (() -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val leading = back != null || LocalOpenMenu.current != null
    Row(
        modifier
            .fillMaxWidth()
            .padding(LocalHeaderInset.current)
            .padding(top = 10.dp, bottom = 6.dp)
            .height(56.dp)
            .padding(start = if (leading) 4.dp else 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (back != null) IconButton(back) { Icon(Ph.ArrowLeft, "Back") } else AppMenuButton()
        Box(Modifier.weight(1f).padding(start = if (leading) 8.dp else 0.dp)) {
            if (titleContent != null) titleContent() else PageTitle(title)
        }
        actions()
    }
}

@Composable
fun PageTitle(title: String) {
    Text(title, style = pageTitleStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
}
