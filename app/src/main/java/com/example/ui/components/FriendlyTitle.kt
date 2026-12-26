package com.example.ui.components

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val recording = Regex("""^Record_(\d{4})-(\d\d)-(\d\d)-(\d\d)-(\d\d)-(\d\d)_.*""")

/** A readable name for screen recordings; other titles are shown as they are. Display only. */
fun friendlyTitle(title: String): String {
    val parts = recording.matchEntire(title)?.destructured ?: return title
    val (year, month, day, hour, minute, second) = parts
    val time = runCatching {
        LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt(), second.toInt())
    }.getOrNull() ?: return title
    val pattern = if (time.year == LocalDateTime.now().year) "d MMM, h:mm a" else "d MMM yyyy, h:mm a"
    return "Screen recording · " + time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}
