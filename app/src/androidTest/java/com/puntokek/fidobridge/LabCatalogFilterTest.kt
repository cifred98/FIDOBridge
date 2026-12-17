package com.puntokek.fidobridge

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

    @Test fun narrowLargeTextOffersAdvancedCategoriesWithoutSidewaysScrolling() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.8f)) {
                FIDOBridgeTheme(dynamicColor = false) {
                    Box(Modifier.width(250.dp).fillMaxHeight()) { LabScreen() }
                }
            }
        }

        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Verification methods")
        compose.onNodeWithText("Category: All").performScrollTo().performClick()
        compose.onNodeWithText("Device info").performScrollTo().performClick()
        compose.onNodeWithText("Category: Device info").performScrollTo().assertIsDisplayed()
        chooseStatus(current = "All", choice = "Preview only (1)")
        showResult("uvModality")

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Clear all filters").performScrollTo().performClick()
        compose.onNodeWithText("Category: All").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Status: All").performScrollTo().assertIsDisplayed()
    }

    @Test fun legendAndFieldShowSpecificationSupportAndOfflineSampleSeparately() {
        compose.setContent {
            FIDOBridgeTheme(dynamicColor = false) { LabScreen() }
        }

        compose.onNodeWithText("Show catalog legend").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            .performClick()
        showResult("Catalog legend")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Hide catalog legend").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
            .performClick()

        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Discoverable credentials")
        showResult("rk")
        compose.onNodeWithText("rk").performClick()
        compose.onNodeWithText("Support status: Provider.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Open CTAP 2.3 §6.4", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Offline base sample: true").performScrollTo().assertIsDisplayed()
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
