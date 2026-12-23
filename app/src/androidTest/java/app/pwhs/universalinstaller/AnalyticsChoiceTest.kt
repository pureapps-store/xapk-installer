package app.pwhs.universalinstaller

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pwhs.universalinstaller.presentation.product.AnalyticsConsentDialog
import app.pwhs.universalinstaller.presentation.product.AnalyticsWithdrawal
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AnalyticsChoiceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun firstLaunchChoiceIsExplicitAndWithdrawalIsAvailableOnlyWhileEnabled() {
        val decisions = mutableListOf<Boolean>()
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    var showPrompt by remember { mutableStateOf(true) }
                    var enabled by remember { mutableStateOf(false) }
                    if (showPrompt) {
                        AnalyticsConsentDialog(
                            onKeepOff = { decisions.add(false); showPrompt = false },
                            onAllow = { decisions.add(true); enabled = true; showPrompt = false },
                        )
                    } else {
                        AnalyticsWithdrawal(enabled) { decisions.add(false); enabled = false }
                    }
                }
            }
        }
        text(R.string.analytics_disclosure).assertIsDisplayed()
        text(R.string.analytics_allow).performScrollTo().performClick()
        text(R.string.analytics_turn_off).assertIsDisplayed().performClick()
        text(R.string.analytics_turn_off).assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(true, false), decisions) }
    }

    @Test
    fun decliningFirstLaunchKeepsAnalyticsOff() {
        val decisions = mutableListOf<Boolean>()
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    var showPrompt by remember { mutableStateOf(true) }
                    if (showPrompt) AnalyticsConsentDialog(
                        onKeepOff = { decisions.add(false); showPrompt = false },
                        onAllow = { decisions.add(true); showPrompt = false },
                    ) else AnalyticsWithdrawal(false) { decisions.add(false) }
                }
            }
        }
        text(R.string.analytics_decline).performScrollTo().performClick()
        text(R.string.analytics_turn_off).assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(false), decisions) }
    }

    private fun text(@StringRes id: Int) = compose.onNodeWithText(compose.activity.getString(id))
}
