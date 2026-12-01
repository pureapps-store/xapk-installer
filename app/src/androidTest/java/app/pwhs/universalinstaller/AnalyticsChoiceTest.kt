package app.pwhs.universalinstaller

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pwhs.universalinstaller.presentation.product.AnalyticsChoice
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AnalyticsChoiceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun requiresExplicitConsentAndTurnsOffInOneTap() {
        val decisions = mutableListOf<Boolean>()
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme {
                    var enabled by remember { mutableStateOf(false) }
                    AnalyticsChoice(enabled) {
                        decisions.add(it)
                        enabled = it
                    }
                }
            }
        }
        val preference = text(R.string.analytics_label)
        preference.assertIsOff().performClick()
        text(R.string.analytics_disclosure).assertIsDisplayed()
        text(R.string.analytics_decline).performScrollTo().performClick()
        preference.assertIsOff().performClick()
        compose.runOnIdle { assertEquals(emptyList<Boolean>(), decisions) }
        text(R.string.analytics_allow).performScrollTo().performClick()
        preference.assertIsOn().performClick()
        preference.assertIsOff()
        compose.runOnIdle { assertEquals(listOf(true, false), decisions) }
    }

    private fun text(@StringRes id: Int) = compose.onNodeWithText(compose.activity.getString(id))
}
