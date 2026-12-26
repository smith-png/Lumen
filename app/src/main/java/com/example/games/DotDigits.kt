package com.example.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp

/** Each glyph is seven rows of dots, top first. */
private val glyphs = mapOf(
    '0' to "01110 10001 10011 10101 11001 10001 01110",
    '1' to "00100 01100 00100 00100 00100 00100 01110",
    '2' to "01110 10001 00001 00010 00100 01000 11111",
    '3' to "11111 00010 00100 00010 00001 10001 01110",
    '4' to "00010 00110 01010 10010 11111 00010 00010",
    '5' to "11111 10000 11110 00001 00001 10001 01110",
    '6' to "00110 01000 10000 11110 10001 10001 01110",
    '7' to "11111 00001 00010 00100 01000 01000 01000",
    '8' to "01110 10001 10001 01110 10001 10001 01110",
    '9' to "01110 10001 10001 01111 00001 00010 01100",
    ':' to "0 0 1 0 1 0 0",
    '.' to "0 0 0 0 0 0 1",
).mapValues { it.value.split(" ") }

/** A time in dot-matrix digits, [height] tall. */
@Composable
internal fun DotDigits(text: String, height: Dp, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onBackground
    val columns = text.sumOf { (glyphs[it]?.get(0)?.length ?: 0) + 1 } - 1
    val pitch = height / 7
    Canvas(modifier.width(pitch * columns).height(height).clearAndSetSemantics { contentDescription = text }) {
        val step = size.height / 7
        var column = 0
        text.forEach { char ->
            val rows = glyphs[char] ?: return@forEach
            rows.forEachIndexed { y, row ->
                row.forEachIndexed { x, on ->
                    drawCircle(
                        if (on == '1') color else color.copy(alpha = 0.1f),
                        step * 0.4f,
                        Offset((column + x + 0.5f) * step, (y + 0.5f) * step),
                    )
                }
            }
            column += rows[0].length + 1
        }
    }
}
