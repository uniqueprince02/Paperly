package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassAccessibilityPrefs
import com.example.ui.screens.SettingsGlassTopBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsHeaderTouchBlockerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsTopHeader_blocksTouchesToScrolledButtonsWhileKeepingBackButtonClickable() {
        var backClicks = 0
        var scrolledButtonClicks = 0
        var visibleButtonClicks = 0
        var measuredHeaderHeightPx by mutableIntStateOf(0)

        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Simulates a setting button scrolled directly underneath the pinned header
                        Button(
                            onClick = { scrolledButtonClicks++ },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                                .testTag("scrolled_hidden_button")
                        ) {
                            Text("Hidden behind header")
                        }
                        Spacer(modifier = Modifier.height(80.dp))
                        Button(
                            onClick = { visibleButtonClicks++ },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("visible_below_button")
                        ) {
                            Text("Below header")
                        }
                    }

                    SettingsGlassTopBar(
                        isDark = true,
                        a11y = GlassAccessibilityPrefs(reduceMotion = true, reduceTransparency = false),
                        backdropLayer = null,
                        fadeEdgeHeightDp = 30.dp,
                        topSafeInsets = WindowInsets(top = 24.dp),
                        topGapDp = 4.dp,
                        isScrolled = true,
                        onHeaderBodyHeightMeasured = { measuredHeaderHeightPx = it },
                        onNavigateBack = { backClicks++ },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Tap inside the top padding area & empty header area right over the hidden button
        composeRule.onNodeWithTag("settings_header_touch_blocker").performTouchInput {
            click(Offset(x = width * 0.5f, y = 12f))
            click(Offset(x = width * 0.5f, y = height * 0.5f))
            click(Offset(x = width * 0.85f, y = height - 6f))
        }
        assertEquals(0, scrolledButtonClicks)
        assertEquals(0, backClicks)

        // Back button inside the header still receives clicks normally
        composeRule.onNodeWithTag("settings_back_button").performClick()
        assertEquals(1, backClicks)
        assertEquals(0, scrolledButtonClicks)

        // Controls below the header remain clickable
        composeRule.onNodeWithTag("visible_below_button").performClick()
        assertEquals(1, visibleButtonClicks)
    }
}
