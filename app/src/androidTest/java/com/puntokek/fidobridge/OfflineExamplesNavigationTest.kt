package com.puntokek.fidobridge

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    private fun openExamplesFromConnect() {
        compose.onNodeWithText("View protocol examples").performScrollTo().performClick()
    }
}
