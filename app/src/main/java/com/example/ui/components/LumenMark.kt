package com.example.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import com.example.ui.theme.DmSansFontFamily

/**
 * Brand surface & colorway variants defined in the LUMEN Brand & Interface Design Reference.
 */
enum class LumenLogoVariant {
    /** Matte orange emblem + deep charcoal LUMEN wordmark on warm cream (light default). */
    PrimaryOrangeOnCream,

    /** Matte orange emblem + warm cream LUMEN wordmark on deep charcoal (dark surface). */
    OrangeAndCreamOnCharcoal,

    /** Warm cream emblem + warm cream LUMEN wordmark on deep charcoal. */
    CreamOnCharcoal,

    /** Warm cream emblem + warm cream LUMEN wordmark on matte orange. */
    CreamOnOrange,

    /** Single-colour deep charcoal logo for monochrome light contexts. */
    MonochromeCharcoal,

    /** Single-colour warm cream logo for monochrome dark contexts. */
    MonochromeCream,
}

/**
 * Checks whether system-wide animations are enabled.
 */
fun areSystemAnimationsEnabled(context: Context): Boolean {
    val animatorEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ValueAnimator.areAnimatorsEnabled()
    } else {
        true
    }
    val durationScale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }.getOrDefault(1f)
    return animatorEnabled && durationScale > 0f
}

/**
 * The "Rising panels" emblem. With no [color] it shows the full artwork in the current
 * accent; with a [color] it draws a flat single-colour silhouette.
 */
@Composable
fun LumenEmblem(
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    color: Color? = null,
    contentDescription: String? = null,
) {
    Image(
        painter = painterResource(
            if (color == null) AccentStore.current.emblem else R.drawable.lumen_emblem_mono,
        ),
        contentDescription = contentDescription,
        colorFilter = color?.let { ColorFilter.tint(it) },
        modifier = modifier
            .size(height)
            .testTag("lumen_emblem"),
    )
}

/**
 * Primary horizontal LUMEN brand lockup: geometric L emblem on the left, deliberate gap,
 * and lowercase wordmark set in DM Sans Medium, matching the splash.
 *
 * Clear space around the lockup defaults to the height of the emblem's inner triangle
 * (22 / 40 = 0.55x of emblem height) when [applyMinimumClearSpace] is enabled.
 */
@Composable
fun LumenLogoLockup(
    modifier: Modifier = Modifier,
    emblemHeight: Dp = 26.dp,
    variant: LumenLogoVariant = if (isThemeDark()) {
        LumenLogoVariant.OrangeAndCreamOnCharcoal
    } else {
        LumenLogoVariant.PrimaryOrangeOnCream
    },
    showWordmark: Boolean = true,
    includeContainerSurface: Boolean = false,
    applyMinimumClearSpace: Boolean = false,
    contentDescription: String? = null,
    showEmblem: Boolean = true,
    wordmarkWeight: FontWeight = FontWeight.Medium,
) {
    val colors = resolveLockupColors(variant, AccentStore.current.color)
    val clearSpace = if (applyMinimumClearSpace) emblemHeight * 0.55f else 0.dp
    // Sized from dp so the system font scale can't push the logo out of the header.
    val wordmarkSizeSp = with(LocalDensity.current) { (emblemHeight * 0.92f).toSp() }
    val wordmarkTrackingSp = with(LocalDensity.current) { (emblemHeight * 0.045f).toSp() }
    val gap = emblemHeight * 0.36f

    val contentModifier = modifier
        .then(
            if (includeContainerSurface) {
                Modifier
                    .background(colors.background, RoundedCornerShape(24.dp))
                    .padding(horizontal = emblemHeight * 0.65f, vertical = emblemHeight * 0.42f)
            } else {
                Modifier
            },
        )
        .padding(clearSpace)
        .testTag(if (showWordmark) "lumen_logo_lockup" else "lumen_logo_compact")

    Row(
        modifier = contentModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (showEmblem) {
            LumenEmblem(
                height = emblemHeight * 1.25f,
                color = colors.emblem,
                contentDescription = if (showWordmark) null else contentDescription,
            )
        }
        if (showWordmark) {
            if (showEmblem) Spacer(modifier = Modifier.width(gap))
            Text(
                text = "lumen",
                fontFamily = DmSansFontFamily,
                fontWeight = wordmarkWeight,
                fontSize = wordmarkSizeSp,
                lineHeight = wordmarkSizeSp,
                letterSpacing = wordmarkTrackingSp,
                color = colors.wordmark,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private data class LockupPalette(
    val emblem: Color?,
    val wordmark: Color,
    val background: Color,
)

private fun resolveLockupColors(variant: LumenLogoVariant, accent: Color): LockupPalette = when (variant) {
    LumenLogoVariant.PrimaryOrangeOnCream -> LockupPalette(
        emblem = null,
        wordmark = LumenCharcoal,
        background = LumenCream,
    )

    LumenLogoVariant.OrangeAndCreamOnCharcoal -> LockupPalette(
        emblem = null,
        wordmark = LumenCream,
        background = LumenCharcoal,
    )

    LumenLogoVariant.CreamOnCharcoal -> LockupPalette(
        emblem = LumenCream,
        wordmark = LumenCream,
        background = LumenCharcoal,
    )

    LumenLogoVariant.CreamOnOrange -> LockupPalette(
        emblem = LumenCream,
        wordmark = LumenCream,
        background = accent,
    )

    LumenLogoVariant.MonochromeCharcoal -> LockupPalette(
        emblem = LumenCharcoal,
        wordmark = LumenCharcoal,
        background = LumenCream,
    )

    LumenLogoVariant.MonochromeCream -> LockupPalette(
        emblem = LumenCream,
        wordmark = LumenCream,
        background = LumenCharcoal,
    )
}

@Composable
private fun isThemeDark(): Boolean {
    val bg = MaterialTheme.colorScheme.background
    return (bg.red + bg.green + bg.blue) < 1.5f
}
