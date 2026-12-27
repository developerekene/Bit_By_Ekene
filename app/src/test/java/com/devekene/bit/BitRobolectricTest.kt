package com.devekene.bit

import android.content.Context
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.devekene.bit.model.AppThemeMode
import com.devekene.bit.ui.BitViewModel
import com.devekene.bit.ui.components.OnboardingOverlay
import com.devekene.bit.ui.screens.BitHomeWorkspace
import com.devekene.bit.ui.theme.BitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BitRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app metadata and version 2_0 match bit`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("bit", context.getString(R.string.app_name))
        assertEquals("com.devekene.bit", context.packageName)
        assertEquals(2, BuildConfig.VERSION_CODE)
        assertEquals("2.0", BuildConfig.VERSION_NAME)
    }

    @Test
    fun `pure kotlin gif encoder produces valid GIF89a header and trailer`() {
        val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.MAGENTA)
        val out = java.io.ByteArrayOutputStream()
        val encoder = com.devekene.bit.media.PureKotlinGifEncoder(out, 16, 16)
        encoder.writeHeader()
        encoder.addFrame(bmp, delayCentis = 10)
        encoder.finish()
        bmp.recycle()

        val bytes = out.toByteArray()
        assertTrue(bytes.size > 800)
        assertEquals("GIF89a", String(bytes, 0, 6, java.nio.charset.StandardCharsets.US_ASCII))
        assertEquals(0x3B.toByte(), bytes.last())
    }

    @Test
    fun `presets voice recorder and batch url input work on convert tab`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = BitViewModel(app)

        composeTestRule.setContent {
            BitTheme(themeMode = AppThemeMode.LIGHT) {
                BitHomeWorkspace(
                    viewModel = viewModel,
                    widthSizeClass = WindowWidthSizeClass.Compact
                )
            }
        }
        composeTestRule.waitForIdle()

        // Built-in Voice Recorder entry point is visible on Convert card
        composeTestRule.onNodeWithTag("open_recorder_button").performScrollTo().assertIsDisplayed()

        // One-tap preset section is visible; tapping Podcast Voice switches to MP3 & reveals MP3 Studio
        composeTestRule.onNodeWithTag("presets_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("preset_preset_podcast_voice").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("audio_quality_128").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("mp3_studio_card").performScrollTo().assertIsDisplayed()

        // Multi-line batch paste switches convert CTA to batch mode
        composeTestRule.onNodeWithTag("url_input")
            .performScrollTo()
            .performTextInput("https://example.com/song1.mp3\nhttps://example.com/song2.mp3")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("convert_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Queue 2 Items", substring = true)
    }

    @Test
    fun `downloads tab shows playlists merger vault and settings shows v2 accent and backup`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = BitViewModel(app)

        composeTestRule.setContent {
            BitTheme(themeMode = AppThemeMode.DARK) {
                BitHomeWorkspace(
                    viewModel = viewModel,
                    widthSizeClass = WindowWidthSizeClass.Compact
                )
            }
        }
        composeTestRule.waitForIdle()

        // Open Settings sheet from header and verify Theme, Accent Palette, Filename Template & Local Backup
        composeTestRule.onNodeWithTag("settings_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_amoled").assertIsDisplayed()
        composeTestRule.onNodeWithTag("accent_emerald").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_export_backup_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_import_backup_button").performScrollTo().assertIsDisplayed()
        viewModel.closeSettings()
        composeTestRule.waitForIdle()

        // Switch to Downloads tab and verify Storage Dashboard, Audio Merger, Playlists strip & Vault filter
        composeTestRule.onNodeWithTag("nav_downloads_tab").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("open_merger_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("storage_dashboard_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clean_cache_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("downloads_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sort_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("downloads_list")
            .performScrollToNode(hasTestTag("playlists_strip"))
        composeTestRule.onNodeWithTag("create_playlist_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("downloads_list")
            .performScrollToNode(hasTestTag("filter_vault"))
        composeTestRule.onNodeWithTag("filter_vault").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `onboarding walkthrough completes on skip`() {
        var finished = false
        composeTestRule.setContent {
            BitTheme(themeMode = AppThemeMode.AMOLED) {
                OnboardingOverlay(onFinish = { finished = true })
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_skip_button").performClick()
        assertTrue(finished)
    }
}
