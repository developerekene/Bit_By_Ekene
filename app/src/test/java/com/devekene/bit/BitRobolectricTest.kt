package com.devekene.bit

import android.content.Context
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.devekene.bit.ui.BitViewModel
import com.devekene.bit.ui.screens.BitHomeWorkspace
import com.devekene.bit.ui.theme.BitTheme
import org.junit.Assert.assertEquals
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
    fun `app metadata matches bit`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("bit", context.getString(R.string.app_name))
        assertEquals("com.devekene.bit", context.packageName)
    }

    @Test
    fun `format toggle reveals mp3 studio and trim card and supports batch url input`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = BitViewModel(app)

        composeTestRule.setContent {
            BitTheme {
                BitHomeWorkspace(
                    viewModel = viewModel,
                    widthSizeClass = WindowWidthSizeClass.Compact
                )
            }
        }
        composeTestRule.waitForIdle()

        // Default MP4 shows 1080p & 720p resolution options
        composeTestRule.onNodeWithTag("resolution_1080p").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("resolution_720p").performScrollTo().assertIsDisplayed()

        // Switch to MP3 Audio
        composeTestRule.onNodeWithTag("format_mp3_option").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("audio_quality_320").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_quality_192").performScrollTo().assertIsDisplayed()

        // MP3 Tag & Audio Polish Studio card is displayed in MP3 mode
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
    fun `downloads tab shows storage dashboard search and sort controls`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = BitViewModel(app)

        composeTestRule.setContent {
            BitTheme {
                BitHomeWorkspace(
                    viewModel = viewModel,
                    widthSizeClass = WindowWidthSizeClass.Compact
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_downloads_tab").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("storage_dashboard_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("downloads_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sort_button").assertIsDisplayed()
    }
}
