package com.example.feinelsora.ui.main

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
    composeTestRule.onNodeWithContentDescription("Start voice search").assertExists()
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
  fun search_swapsHomeForResultsViewAndShowsStatusBox() {
    composeTestRule.onNode(hasSetTextAction()).performTextInput("fishing trip")
    composeTestRule.onNodeWithContentDescription("Search").performClick()

    // The results view replaces the home view: the offline message is gone
    // while the grid (title "Fein El Sora" stays) is showing.
    composeTestRule.onNodeWithText("Your photos stay on your phone.").assertDoesNotExist()

    // The text query goes through Gemma and the MobileCLIP text encoder, which can
    // take a while on the first run because both models are loaded. While the
    // pipeline runs, the single status box shows "Searching your memories…"
    composeTestRule.onNodeWithText("Searching your memories…").assertExists()
    composeTestRule.waitUntil(timeoutMillis = 180_000) {
      composeTestRule.onAllNodesWithText("Searching your memories…").fetchSemanticsNodes().isEmpty()
    }
    // The pipeline must always end in a terminal, non-crashing state: matches in
    // the grid, a "no matches" / "no index" empty message, or a failed search.
    val finished =
      composeTestRule.onAllNodesWithText("No photos are indexed yet", substring = true).fetchSemanticsNodes().isNotEmpty() ||
        composeTestRule
          .onAllNodesWithText("No photos match this search", substring = true)
          .fetchSemanticsNodes()
          .isNotEmpty() ||
        composeTestRule.onAllNodesWithText("The search failed", substring = true).fetchSemanticsNodes().isNotEmpty()
    check(finished) { "Search finished without leaving a terminal state" }
  }

  @Test
  fun clearSearch_returnsToHomeView() {
    composeTestRule.onNode(hasSetTextAction()).performTextInput("fishing trip")
    composeTestRule.onNodeWithContentDescription("Search").performClick()
    composeTestRule.onNodeWithText("Your photos stay on your phone.").assertDoesNotExist()

    composeTestRule.onNodeWithContentDescription("Clear search").performClick()
    composeTestRule.onNodeWithText("Your photos stay on your phone.").assertExists()
  }

  @Test
  fun emptyQuery_doesNothing() {
    composeTestRule.onNodeWithContentDescription("Search").performClick()
    composeTestRule.onNodeWithText("Your photos stay on your phone.").assertExists()
  }
}
