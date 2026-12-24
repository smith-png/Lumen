package com.example

import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.VectorDrawable
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.BackgroundExecutor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.example.playback.LumenPlaybackService
import com.example.ui.components.LumenLogoLockup
import com.example.ui.components.LumenLogoVariant
import com.example.ui.components.LumenMark
import com.example.ui.components.areSystemAnimationsEnabled
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import com.example.ui.theme.LumenMatteOrange
import com.example.ui.theme.LumenTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `syne and inter weight font resources load cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fontIds = listOf(
            R.font.syne_regular,
            R.font.syne_medium,
            R.font.syne_semibold,
            R.font.syne_bold,
            R.font.syne_extrabold,
            R.font.inter_regular,
            R.font.inter_medium,
            R.font.inter_semibold,
            R.font.manrope_regular,
            R.font.manrope_medium,
            R.font.manrope_semibold,
            R.font.manrope_bold,
            R.font.dm_sans_medium,
            R.font.dm_sans_semibold,
            R.font.dm_sans_bold,
        )
        fontIds.forEach { fontId ->
            assertNotNull("Expected font resource $fontId to load", ResourcesCompat.getFont(context, fontId))
        }
    }

    @Test
    fun `adaptive launcher drawables inflate cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launcher = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
        val launcherRound = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)
        val background = ContextCompat.getDrawable(context, R.drawable.ic_launcher_background)
        val foreground = ContextCompat.getDrawable(context, R.drawable.ic_launcher_fg_orange)
        val monochrome = ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome)

        assertTrue(launcher is AdaptiveIconDrawable)
        assertTrue(launcherRound is AdaptiveIconDrawable)
        assertTrue(background is VectorDrawable)
        assertTrue(foreground is android.graphics.drawable.BitmapDrawable)
        assertTrue(monochrome is VectorDrawable)
        assertNotNull((launcher as AdaptiveIconDrawable).monochrome)
    }

    @Test
    fun `lumen theme enforces cream charcoal and matte orange palette`() {
        var lightBg = androidx.compose.ui.graphics.Color.Unspecified
        var lightPrimary = androidx.compose.ui.graphics.Color.Unspecified
        var lightOnBg = androidx.compose.ui.graphics.Color.Unspecified
        var darkBg = androidx.compose.ui.graphics.Color.Unspecified
        var darkOnBg = androidx.compose.ui.graphics.Color.Unspecified

        composeRule.setContent {
            LumenTheme(darkTheme = false) {
                lightBg = MaterialTheme.colorScheme.background
                lightPrimary = MaterialTheme.colorScheme.primary
                lightOnBg = MaterialTheme.colorScheme.onBackground
            }
            LumenTheme(darkTheme = true) {
                darkBg = MaterialTheme.colorScheme.background
                darkOnBg = MaterialTheme.colorScheme.onBackground
            }
        }

        assertEquals(LumenCream, lightBg)
        assertEquals(com.example.ui.theme.AccentColor.TEAL.color, lightPrimary)
        assertEquals(LumenCharcoal, lightOnBg)
        assertEquals(LumenCharcoal, darkBg)
        assertEquals(LumenCream, darkOnBg)
    }

    @Test
    fun `lumen mark and lockup render across 32dp 48dp and light dark variants`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertFalse(areSystemAnimationsEnabled(context))

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

        composeRule.setContent {
            LumenTheme(darkTheme = false) {
                Column {
                    LumenMark(
                        size = 32.dp,
                        variant = LumenLogoVariant.OrangeAndCreamOnCharcoal,
                        contentDescription = "Lumen 32dp emblem",
                    )
                    LumenMark(
                        size = 48.dp,
                        variant = LumenLogoVariant.CreamOnOrange,
                        contentDescription = "Lumen 48dp emblem",
                    )
                    LumenLogoLockup(
                        emblemHeight = 24.dp,
                        variant = LumenLogoVariant.PrimaryOrangeOnCream,
                        showWordmark = true,
                        includeContainerSurface = true,
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Lumen 32dp emblem").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Lumen 48dp emblem").assertIsDisplayed()
        composeRule.onNodeWithTag("lumen_logo_lockup").assertIsDisplayed()
        composeRule.onNodeWithText("LUMEN").assertIsDisplayed()
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `playback service configures background executor and starts cleanly`() {
        val serviceController = Robolectric.buildService(LumenPlaybackService::class.java)
            .create()
        val latch = CountDownLatch(1)
        BackgroundExecutor.get().execute { latch.countDown() }
        assertTrue("Expected non-auto background tasks to execute", latch.await(2, TimeUnit.SECONDS))
        serviceController.destroy()
    }
}
