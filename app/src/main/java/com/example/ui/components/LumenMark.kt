package com.example.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CreamOutlineSubtle
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import com.example.ui.theme.LumenMatteOrange
import com.example.ui.theme.SyneFontFamily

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
 * Crisp geometric L-shaped Lumen emblem with its triangular inner cut-out element.
 * Preserves the exact proportions of the 108x108 source vector paths (bounds 28..80.1 x 34..74)
 * with flat solid colour fills and zero decorative blur or glow.
 */
@Composable
fun LumenEmblem(
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    color: Color = LumenMatteOrange,
    contentDescription: String? = null,
) {
    val emblemPath = remember { Path() }
    val semanticModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .height(height)
            .aspectRatio(50f / 40f)
            .then(semanticModifier)
            .testTag("lumen_emblem"),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Source emblem bounds: x in [29.0, 79.0] (span 50.0), y in [34.0, 74.0] (span 40.0)
        fun mx(vx: Float): Float = ((vx - 29f) / 50f) * w
        fun my(vy: Float): Float = ((vy - 34f) / 40f) * h

        emblemPath.reset()
        // Outer chamfered L silhouette: M45 34 L45 64 L70 64 L79 74 L29 74 L29 47 Z
        emblemPath.moveTo(mx(45f), my(34f))
        emblemPath.lineTo(mx(45f), my(64f))
        emblemPath.lineTo(mx(70f), my(64f))
        emblemPath.lineTo(mx(79f), my(74f))
        emblemPath.lineTo(mx(29f), my(74f))
        emblemPath.lineTo(mx(29f), my(47f))
        emblemPath.close()

        // Inner right-triangle element: M51 43 L68 59.5 L51 59.5 Z
        emblemPath.moveTo(mx(51f), my(43f))
        emblemPath.lineTo(mx(68f), my(59.5f))
        emblemPath.lineTo(mx(51f), my(59.5f))
        emblemPath.close()

        drawPath(
            path = emblemPath,
            color = color,
        )
    }
}

/**
 * Standalone Lumen app/icon mark: flat matte square with clean geometric corner radius
 * and the crisp L-shaped emblem centered inside. Static by default without glows or gradients.
 */
@Composable
fun LumenMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    variant: LumenLogoVariant = LumenLogoVariant.OrangeAndCreamOnCharcoal,
    contentDescription: String? = null,
    @Suppress("UNUSED_PARAMETER") animationsEnabledOverride: Boolean? = null,
) {
    val tileColors = resolveMarkTileColors(variant)
    val shape = RoundedCornerShape(percent = 20)
    val emblemPath = remember { Path() }

    val semanticModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .size(size)
            .then(semanticModifier)
            .testTag("lumen_mark"),
        shape = shape,
        color = tileColors.container,
        border = tileColors.borderColor?.let { BorderStroke(1.dp, it) },
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val s = this.size.minDimension
                if (s <= 0f) return@Canvas

                // Centered within visible 72x72 safe tile (viewBox 18..90, 18..90)
                fun mapX(vx: Float): Float = ((vx - 18f) / 72f) * s
                fun mapY(vy: Float): Float = ((vy - 18f) / 72f) * s

                emblemPath.reset()
                emblemPath.moveTo(mapX(45f), mapY(34f))
                emblemPath.lineTo(mapX(45f), mapY(64f))
                emblemPath.lineTo(mapX(70f), mapY(64f))
                emblemPath.lineTo(mapX(79f), mapY(74f))
                emblemPath.lineTo(mapX(29f), mapY(74f))
                emblemPath.lineTo(mapX(29f), mapY(47f))
                emblemPath.close()

                emblemPath.moveTo(mapX(51f), mapY(43f))
                emblemPath.lineTo(mapX(68f), mapY(59.5f))
                emblemPath.lineTo(mapX(51f), mapY(59.5f))
                emblemPath.close()

                drawPath(
                    path = emblemPath,
                    color = tileColors.emblem,
                )
            }
        }
    }
}

/**
 * Primary horizontal LUMEN brand lockup: geometric L emblem on the left, deliberate gap,
 * and uppercase LUMEN wordmark set in Syne ExtraBold (800).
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
) {
    val colors = resolveLockupColors(variant)
    val clearSpace = if (applyMinimumClearSpace) emblemHeight * 0.55f else 0.dp
    val wordmarkSizeSp = (emblemHeight.value * 0.92f).sp
    val wordmarkTrackingSp = (emblemHeight.value * 0.045f).sp
    val gap = emblemHeight * 0.36f

    val contentModifier = modifier
        .then(
            if (includeContainerSurface) {
                Modifier
                    .background(colors.background, RoundedCornerShape(12.dp))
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
        LumenEmblem(
            height = emblemHeight,
            color = colors.emblem,
            contentDescription = if (showWordmark) null else contentDescription,
        )
        if (showWordmark) {
            Spacer(modifier = Modifier.width(gap))
            Text(
                text = "LUMEN",
                fontFamily = SyneFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = wordmarkSizeSp,
                lineHeight = wordmarkSizeSp,
                letterSpacing = wordmarkTrackingSp,
                color = colors.wordmark,
                maxLines = 1,
            )
        }
    }
}

private data class MarkTilePalette(
    val container: Color,
    val emblem: Color,
    val borderColor: Color? = null,
)

private data class LockupPalette(
    val emblem: Color,
    val wordmark: Color,
    val background: Color,
)

private fun resolveMarkTileColors(variant: LumenLogoVariant): MarkTilePalette = when (variant) {
    LumenLogoVariant.PrimaryOrangeOnCream,
    LumenLogoVariant.MonochromeCharcoal,
    -> MarkTilePalette(
        container = LumenCream,
        emblem = LumenCharcoal,
        borderColor = CreamOutlineSubtle,
    )

    LumenLogoVariant.CreamOnCharcoal -> MarkTilePalette(
        container = LumenCharcoal,
        emblem = LumenCream,
    )

    LumenLogoVariant.OrangeAndCreamOnCharcoal -> MarkTilePalette(
        container = LumenCharcoal,
        emblem = LumenMatteOrange,
    )

    LumenLogoVariant.CreamOnOrange,
    LumenLogoVariant.MonochromeCream,
    -> MarkTilePalette(
        container = LumenMatteOrange,
        emblem = LumenCream,
    )
}

private fun resolveLockupColors(variant: LumenLogoVariant): LockupPalette = when (variant) {
    LumenLogoVariant.PrimaryOrangeOnCream -> LockupPalette(
        emblem = LumenMatteOrange,
        wordmark = LumenCharcoal,
        background = LumenCream,
    )

    LumenLogoVariant.OrangeAndCreamOnCharcoal -> LockupPalette(
        emblem = LumenMatteOrange,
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
        background = LumenMatteOrange,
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
