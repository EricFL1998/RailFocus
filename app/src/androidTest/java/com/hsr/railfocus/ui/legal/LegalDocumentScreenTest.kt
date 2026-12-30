package com.hsr.railfocus.ui.legal

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.RailFocusTheme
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
