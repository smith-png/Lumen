package com.example.timer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import com.example.ui.icons.Ph
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** A month grid with today marked. Tap the month name to come back to this month. */
@Composable
internal fun CalendarCard(today: LocalDate, modifier: Modifier = Modifier) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    val firstDay = WeekFields.of(locale).firstDayOfWeek

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                YearMonth.from(today).plusMonths(offset.toLong()).format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)),
                Modifier.weight(1f).clickable { offset = 0 }.padding(8.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton({ offset-- }) { Icon(Ph.CaretRight, "Previous month", Modifier.rotate(180f)) }
            IconButton({ offset++ }) { Icon(Ph.CaretRight, "Next month") }
        }
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { i ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        firstDay.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        AnimatedContent(
            offset,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                slideInHorizontally { it * dir } togetherWith slideOutHorizontally { -it * dir }
            },
            label = "month",
        ) { shown ->
            val month = YearMonth.from(today).plusMonths(shown.toLong())
            val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
            Column {
                repeat(6) { week -> // always six rows, so the card never jumps
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { d ->
                            val day = week * 7 + d - lead + 1
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                                if (day in 1..month.lengthOfMonth()) {
                                    val isToday = month.atDay(day) == today
                                    Box(
                                        Modifier.fillMaxSize().clip(CircleShape)
                                            .background(if (isToday) colors.primary else colors.surface.copy(alpha = 0f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("$day", color = if (isToday) colors.onPrimary else colors.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
