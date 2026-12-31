package com.example.ui.player

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle

/** Text whose characters morph one by one. Fixed-width digits keep it from shifting. */
@Composable
fun MorphText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { index, char ->
            // Keyed from the right, so a new leading digit does not disturb the rest.
            key(text.length - index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        (slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(180)) + scaleIn(tween(180), 0.6f))
                            .togetherWith(slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(140)) + scaleOut(tween(180), 0.6f))
                            .using(SizeTransform(clip = false))
                    },
                    label = "morph",
                ) { c -> Text(c.toString(), style = style.copy(fontFeatureSettings = "tnum"), color = color) }
            }
        }
    }
}
