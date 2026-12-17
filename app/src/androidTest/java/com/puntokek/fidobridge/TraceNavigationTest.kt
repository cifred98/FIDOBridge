package com.puntokek.fidobridge

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class TraceNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun protocolFilterIsStillSelectedAfterLeavingAnExample() {
        compose.onNodeWithText("Inspector").performClick()
        selectWebAuthn()
        openAuthenticatorData()

        compose.onNodeWithText("Back to examples").performClick()
        compose.onNodeWithTag("traceExamplesList").performScrollToNode(hasText("WebAuthn only"))
        compose.onNodeWithText("WebAuthn only").assertIsSelected()
    }

    @Test fun switchingToTheStatusPaneDoesNotDropAnOpenExampleOrItsSearch() {
        assumeTrue(BuildConfig.DEBUG)
        compose.onNodeWithText("Inspector").performClick()
        selectWebAuthn()
        openAuthenticatorData()
        compose.onNodeWithTag("traceFieldList").performScrollToNode(hasText("Search decoded fields"))
        compose.onNodeWithText("Search decoded fields").performTextInput("rpIdHash")

        compose.onNodeWithText("Session status").performClick()
        compose.onNodeWithText("Examples").performClick()

        compose.onNodeWithText("Back to examples").assertIsDisplayed()
        compose.onNodeWithTag("traceFieldList").performScrollToNode(hasText("1 matching field"))
        compose.onNodeWithText("1 matching field").assertIsDisplayed()
    }

    private fun selectWebAuthn() {
        compose.onNodeWithTag("traceExamplesList").performScrollToNode(hasText("WebAuthn only"))
        compose.onNodeWithText("WebAuthn only").performClick()
    }

    private fun openAuthenticatorData() {
        val title = "Understand authenticator data"
        compose.onNodeWithTag("traceExamplesList").performScrollToNode(hasText(title))
        compose.onNodeWithText(title).performClick()
    }
}
