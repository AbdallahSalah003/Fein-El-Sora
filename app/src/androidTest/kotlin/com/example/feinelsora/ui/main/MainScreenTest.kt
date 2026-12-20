package com.example.feinelsora.ui.main

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.example.feinelsora.ui.theme.FeinElSoraTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.example.feinelsora.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
      instrumentation.targetContext.packageName,
      Manifest.permission.RECORD_AUDIO,
    )
    composeTestRule.setContent { FeinElSoraTheme { MainScreen() } }
  }

  @Test
  fun header_andOfflineMessage_areDisplayed() {
    composeTestRule.onNodeWithText("Fein El Sora").assertIsDisplayed()
    composeTestRule.onNodeWithText("Your photos stay on your phone.").assertExists()
    composeTestRule.onNodeWithText("Works Offline").assertDoesNotExist()
    composeTestRule.onNodeWithText("100% ON-DEVICE").assertDoesNotExist()
    composeTestRule.onNodeWithText("Your Memories").assertDoesNotExist()
    composeTestRule.onNodeWithText("Indexed", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithContentDescription("Sunset fishing at the lake").assertDoesNotExist()
  }

  @Test
  fun microphone_togglesRecordingState() {
    composeTestRule.onNodeWithContentDescription("Start voice search").performClick()
    composeTestRule.onNodeWithContentDescription("Stop voice search").assertExists()
    composeTestRule.onNodeWithText("Listening", substring = true).assertExists()

    composeTestRule.onNodeWithContentDescription("Stop voice search").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithContentDescription("Stop voice search")
        .fetchSemanticsNodes()
        .isEmpty()
    }
    composeTestRule.onNodeWithContentDescription("Start voice search").assertExists()
  }

  @Test
  fun search_showsResultsAndRemovableFilters() {
    composeTestRule.onNode(hasSetTextAction()).performTextInput("fishing trip")
    composeTestRule.onNodeWithContentDescription("Search").performClick()

    composeTestRule.onNodeWithText("Search Results").assertExists()
    composeTestRule.onNodeWithText("Results for “fishing trip”").assertExists()

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Fishing trip").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Fishing trip").assertExists()
    composeTestRule.onNodeWithText("2025").assertExists()

    composeTestRule.onNodeWithText("Fishing trip").performClick()
    composeTestRule.onNodeWithText("Fishing trip").assertDoesNotExist()
  }

  @Test
  fun clearSearch_returnsToOfflineMessage() {
    composeTestRule.onNode(hasSetTextAction()).performTextInput("fishing trip")
    composeTestRule.onNodeWithContentDescription("Search").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Fishing trip").fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNodeWithContentDescription("Clear search").performClick()
    composeTestRule.onNodeWithText("Your photos stay on your phone.").assertExists()
    composeTestRule.onNodeWithText("Search Results").assertDoesNotExist()
  }

  @Test
  fun photoPreview_opensAndCloses() {
    composeTestRule.onNode(hasSetTextAction()).performTextInput("fishing trip")
    composeTestRule.onNodeWithContentDescription("Search").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Fishing trip").fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule
      .onNode(hasScrollAction())
      .performScrollToNode(hasContentDescription("Sunset fishing at the lake"))
    composeTestRule.onNodeWithContentDescription("Sunset fishing at the lake").performClick()

    composeTestRule.onNodeWithContentDescription("Close preview").assertExists()
    composeTestRule.onNodeWithContentDescription("Close preview").performClick()
    composeTestRule.onNodeWithContentDescription("Close preview").assertDoesNotExist()
  }
}
