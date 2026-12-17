package com.puntokek.fidobridge

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.puntokek.fidobridge.ui.theme.FIDOBridgeTheme
import org.junit.Rule
import org.junit.Test

class LabCatalogFilterTest {
    @get:Rule val compose = createComposeRule()

    @Test fun changingStatusKeepsSearchAndRestoresMatchingRow() {
        compose.setContent {
            FIDOBridgeTheme(dynamicColor = false) { LabScreen() }
        }

        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Cross-device QR")
        chooseStatus(current = "All", choice = "Provider (0)")
        showResult("No matching fields.")

        chooseStatus(current = "Provider", choice = "In bridge (1)")
        showResult("hybrid")

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNode(hasSetTextAction()).assertTextContains("Cross-device QR")
    }

    private fun chooseStatus(current: String, choice: String) {
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Status: $current").performScrollTo().performClick()
        compose.onNodeWithText(choice).performScrollTo().performClick()
    }

    private fun showResult(text: String) {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).assertIsDisplayed()
    }
}
