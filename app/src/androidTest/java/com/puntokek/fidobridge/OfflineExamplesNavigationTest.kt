package com.puntokek.fidobridge

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test

class OfflineExamplesNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun connectShortcutOpensExampleIndexAndKeepsNavigation() {
        openExamplesFromConnect()
        compose.onNodeWithText("Inspector").assertIsSelected()
        compose.onNodeWithText("Protocol inspector").assertIsDisplayed()

        // In debug, the normal Inspector tab also remembers its diagnostic view.
        if (BuildConfig.DEBUG) {
            compose.onNodeWithText("Session status").performClick()
        }
        compose.onNodeWithText("Connect").performClick()

        openExamplesFromConnect()
        compose.onNodeWithText("Protocol inspector").assertIsDisplayed()
    }

    @Test fun normalTabRestoresExampleButConnectShortcutStartsFresh() {
        openExamplesFromConnect()
        val title = "Understand authenticator data"
        compose.onNodeWithTag("traceExamplesList").performScrollToNode(hasText(title))
        compose.onNodeWithText(title).performClick()
        compose.onNodeWithText("Back to examples").assertIsDisplayed()

        compose.onNodeWithText("Connect").performClick()
        compose.onNodeWithText("Inspector").performClick()
        compose.onNodeWithText("Back to examples").assertIsDisplayed()

        compose.onNodeWithText("Connect").performClick()
        openExamplesFromConnect()
        compose.onNodeWithText("Protocol inspector").assertIsDisplayed()
        compose.onNodeWithText("Back to examples").assertDoesNotExist()
    }

    private fun openExamplesFromConnect() {
        compose.onNodeWithText("View protocol examples").performScrollTo().performClick()
    }
}
