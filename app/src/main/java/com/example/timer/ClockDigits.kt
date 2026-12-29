package com.example.timer

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R

private val ClockFont = FontFamily(Font(R.font.big_shoulders_extrabold, FontWeight.ExtraBold))
private val ClockStyle = TextStyle(fontFamily = ClockFont, fontWeight = FontWeight.ExtraBold)

/** Width of [text] in ems, with every digit in an equal slot. */
@Composable
internal fun clockEms(text: String): Float {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text.length, density) {
        val style = ClockStyle.copy(fontSize = 100.sp)
        fun width(c: Char) = measurer.measure(c.toString(), style).size.width
        val digit = ('0'..'9').maxOf { width(it) }
        val total = text.sumOf { if (it.isDigit()) digit else width(it) }
        total / with(density) { 100.sp.toPx() }
    }
}

/** The one clock face used by the dials and the immersive view. Digits never jiggle. */
@Composable
internal fun ClockDigits(text: String, fontSize: TextUnit, scene: Scene, modifier: Modifier = Modifier) {
    // Without a scene the digits follow the accent, darker on light backgrounds.
    val accent = MaterialTheme.colorScheme.primary
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val (topColor, bottomColor) = when (scene) {
        Scene.OFF -> if (light) accent to lerp(accent, Color.Black, 0.4f)
            else lerp(accent, Color.White, 0.85f) to lerp(accent, Color.White, 0.3f)
        Scene.DAWN -> Color(0xFF2F5247) to Color(0xFF13201B)
        Scene.DUSK -> Color(0xFF452784) to Color(0xFF381E72)
        Scene.MOUNTAIN -> Color(0xFF4A3F72) to Color(0xFF211C38)
        Scene.NIGHT -> Color.White to Color(0xFFB9C2FF)
        Scene.CITY -> Color(0xFFFFF7EE) to Color(0xFFFFCF7A)
        Scene.OCEAN -> Color(0xFFFFF7EE) to Color(0xFFFFD58A)
        Scene.AURORA ->
            if (natureDay) Color(0xFF3D2A55) to Color(0xFF241736) else Color(0xFFFFF7EE) to Color(0xFFFFE6C4)
    }
    val top = androidx.compose.animation.animateColorAsState(topColor, androidx.compose.animation.core.tween(300), label = "top").value
    val bottom = androidx.compose.animation.animateColorAsState(bottomColor, androidx.compose.animation.core.tween(300), label = "bottom").value
    val glow = when (scene) {
        Scene.OFF -> Color.Transparent
        Scene.DAWN -> Color(0x88FFFFFF)
        Scene.DUSK -> Color(0xCCFFE3B0)
        Scene.MOUNTAIN -> Color(0x99FFFFFF)
        Scene.NIGHT -> Color(0x668C9CFF)
        Scene.CITY -> Color(0x66FFB866)
        Scene.OCEAN -> Color(0x992A1638)
        Scene.AURORA -> if (natureDay) Color(0x99FFFFFF) else Color(0x99161230)
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = ClockStyle.copy(fontSize = fontSize)
    val slot = remember(fontSize, density) {
        with(density) { ('0'..'9').maxOf { measurer.measure(it.toString(), style).size.width }.toDp() }
    }
    val painted = style.copy(
        brush = Brush.verticalGradient(listOf(top, bottom)),
        shadow = Shadow(glow, blurRadius = with(density) { fontSize.toPx() } * 0.07f),
        textAlign = TextAlign.Center,
    )
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEach { c ->
            Text(
                c.toString(),
                if (c.isDigit()) Modifier.width(slot) else Modifier,
                style = painted,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
