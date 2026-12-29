package com.hsr.railfocus.ui.legal

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LegalDocumentScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun termsExplainPricingAndAccountDeletion() {
        checkDocument(LegalDocument.TERMS, R.string.legal_terms, R.string.terms_pricing, R.string.terms_exit)
    }

    @Test
    fun privacyExplainsSharingRetentionAndWithdrawal() {
        checkDocument(
            LegalDocument.PRIVACY,
            R.string.settings_privacy,
            R.string.privacy_companions,
            R.string.privacy_retention,
            R.string.privacy_rights
        )
    }

    @Test
    fun privacyOpensWeatherSourceEvenBeforeWeatherLoads() {
        val source = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.privacy_weather_source)
        val opened = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                RailFocusTheme { LegalDocumentScreen(LegalDocument.PRIVACY) {} }
            }
        }
        compose.onNodeWithText(source).performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("https://developer.qweather.com/attribution.html"), opened) }
    }

    @Test
    fun privacyDeduplicatesDefaultAndKeepsAdditionalSources() {
        val urls = listOf("https://developer.qweather.com/attribution.html", "https://example.org/provider")
        compose.setContent {
            RailFocusTheme { LegalDocumentScreen(LegalDocument.PRIVACY, urls + "气象数据声明") {} }
        }
        compose.onNodeWithText("和风天气数据来源").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(urls.first()).assertDoesNotExist()
        compose.onNodeWithText(urls.last()).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("气象数据声明").performScrollTo().assertIsDisplayed()
    }

    private fun checkDocument(document: LegalDocument, title: Int, vararg paragraphs: Int) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var returned = false
        compose.setContent {
            RailFocusTheme {
                LegalDocumentScreen(document) { returned = true }
            }
        }
        compose.onNodeWithText(context.getString(title)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.legal_copy)).assertHasClickAction()
        for (paragraph in paragraphs) {
            compose.onNodeWithText(context.getString(paragraph)).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText(context.getString(R.string.legal_contact_email), substring = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.legal_contact_action))
            .performScrollTo().assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithContentDescription(context.getString(R.string.selection_back)).performClick()
        compose.runOnIdle { assertTrue(returned) }
    }
}
