package com.example.ui.player

import com.example.ui.components.LineSlider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlayerPrefs
import com.example.data.SubtitleBackground
import com.example.data.SubtitleColor
import com.example.ui.theme.LumenCharcoal
import kotlin.math.roundToInt

/** One subtitle line, drawn with the saved size, colour and background. */
@Composable
fun SubtitleOverlayBox(
    cues: List<String>,
    modifier: Modifier = Modifier,
) {
    val background = PlayerPrefs.subtitleBackground
    val scale = PlayerPrefs.subtitleScale
    Surface(
        modifier = modifier.widthIn(max = 720.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (background == SubtitleBackground.NONE) {
            Color.Transparent
        } else {
            LumenCharcoal.copy(alpha = background.alpha)
        },
    ) {
        Text(
            text = cues.joinToString("\n"),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = Color(PlayerPrefs.subtitleColor.argb),
                fontSize = (16f * scale).sp,
                lineHeight = (22f * scale).sp,
                fontWeight = if (PlayerPrefs.captionBold) FontWeight.Bold else FontWeight.Normal,
                // Without a box, a shadow keeps the text readable over bright scenes.
                shadow = if (background == SubtitleBackground.NONE || PlayerPrefs.captionShadow) {
                    Shadow(color = Color.Black, blurRadius = 8f)
                } else {
                    null
                },
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

/** Position, size, colour and background, used by the player sheet and by Settings. */
@Composable
fun SubtitleStyleControls(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF3A3A3A), RoundedCornerShape(20.dp))
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            SubtitleOverlayBox(cues = listOf("Subtitle preview"))
        }
        Text(
            "Height from the bottom: ${PlayerPrefs.subtitlePosition}%",
            style = MaterialTheme.typography.labelLarge,
        )
        LineSlider(
            value = PlayerPrefs.subtitlePosition.toFloat(),
            onValueChange = { PlayerPrefs.updateSubtitlePosition(it.roundToInt()) },
            valueRange = 0f..45f,
            modifier = Modifier.testTag("subtitle_position_slider"),
        )
        Text(
            "Size: ${(PlayerPrefs.subtitleScale * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
        )
        LineSlider(
            value = PlayerPrefs.subtitleScale,
            onValueChange = { PlayerPrefs.updateSubtitleScale((it * 10).roundToInt() / 10f) },
            valueRange = 0.7f..2.2f,
            modifier = Modifier.testTag("subtitle_size_slider"),
        )
        Text("Colour", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SubtitleColor.entries.forEach { color ->
                FilterChip(
                    selected = color == PlayerPrefs.subtitleColor,
                    onClick = { PlayerPrefs.updateSubtitleColor(color) },
                    label = { Text(color.label) },
                )
            }
        }
        Text("Background", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubtitleBackground.entries.forEach { background ->
                FilterChip(
                    selected = background == PlayerPrefs.subtitleBackground,
                    onClick = { PlayerPrefs.updateSubtitleBackground(background) },
                    label = { Text(background.label) },
                )
            }
        }
    }
}
