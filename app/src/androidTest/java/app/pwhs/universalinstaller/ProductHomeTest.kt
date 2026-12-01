package app.pwhs.universalinstaller

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class ProductHomeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun welcomeOffersIndependentFileAndFolderChoices() {
        resetWelcome()
        compose.onNodeWithText("Install from a file").assertIsDisplayed()
        compose.onNodeWithText("Choose a file").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("Browse a folder").assertIsDisplayed().assertHasClickAction()
    }

    @Test
    fun openingTheLibraryCompletesWelcomeAndKeepsDestinationsAvailable() {
        resetWelcome()
        compose.onNodeWithText("Files").performClick()
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithText("Installation history").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Recent files").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Install from a file").assertDoesNotExist()
        compose.onNodeWithText("Recent files").assertIsDisplayed()
    }

    @Test
    fun firstRunHelpDisclosesOneAnswerAndReturnsToWelcome() {
        resetWelcome()
        text(R.string.product_help).assertIsDisplayed().performClick()
        text(R.string.help_quick_title).assertIsDisplayed()
        val expanded = disclosureState(R.string.flow_expanded)
        val collapsed = disclosureState(R.string.flow_collapsed)
        compose.onAllNodes(expanded).assertCountEquals(0)
        val formats = text(R.string.product_help_formats_title)
        val splits = text(R.string.help_splits_title)
        formats.performScrollTo().assert(collapsed).performClick()
        text(R.string.product_help_formats).performScrollTo().assertIsDisplayed()
        splits.performScrollTo().performClick()
        formats.assert(collapsed)
        text(R.string.product_help_formats).assertDoesNotExist()
        splits.assert(expanded)
        text(R.string.help_splits).performScrollTo().assertIsDisplayed()

        compose.activityRule.scenario.recreate()
        splits.performScrollTo().assert(expanded)
        text(R.string.help_splits).performScrollTo().assertIsDisplayed()
        splits.performScrollTo().performClick()
        splits.assert(collapsed)
        text(R.string.help_splits).assertDoesNotExist()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        text(R.string.refined_welcome).assertIsDisplayed()
        text(R.string.product_choose_file).assertHasClickAction()
    }

    @Test
    fun helpReturnsToItsEntryPointOnHomeAndInSettings() {
        resetWelcome()
        text(R.string.product_files).performClick()
        text(R.string.family_tab_home).performClick()
        text(R.string.product_help).assertIsDisplayed().performClick()
        text(R.string.help_quick_title).assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.product_back)).performClick()
        text(R.string.product_recents).assertIsDisplayed()

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.product_settings)).performClick()
        text(R.string.product_help).performScrollTo().performClick()
        text(R.string.help_quick_title).assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        text(R.string.product_settings_appearance).assertIsDisplayed()
    }

    private fun text(@StringRes label: Int) = compose.onNodeWithText(compose.activity.getString(label))

    private fun disclosureState(@StringRes label: Int) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, compose.activity.getString(label))

    private fun resetWelcome() {
        compose.activity.getPreferences(Context.MODE_PRIVATE).edit().clear().commit()
        compose.activityRule.scenario.recreate()
    }
}
