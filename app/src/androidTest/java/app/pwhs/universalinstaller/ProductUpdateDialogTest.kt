package app.pwhs.universalinstaller

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.universalinstaller.presentation.product.ProductUpdateDialog
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import app.pwhs.universalinstaller.updates.UpdateArtifact
import app.pwhs.universalinstaller.updates.UpdateDecision
import app.pwhs.universalinstaller.updates.UpdateManifest
import app.pwhs.universalinstaller.updates.UpdateNotice
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProductUpdateDialogTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val manifest = UpdateManifest(
        build = 135, version = "1.3.5", minSupportedBuild = 120, publishedAt = "2026-12-15T06:00:00Z",
        notes = "Release notes for the test.", requiredReason = "Install the 1.3.5 test APK to continue.",
        artifact = UpdateArtifact(26, URI("https://downloads.pureapps.com/android/installer.apk"), 1000, ""),
    )

    @Test fun requiredBlocksBackAndOffersUpdateAndRecovery() {
        val actions = show(UpdateDecision.Required)
        compose.onNodeWithText("Update required").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Update required").assertIsDisplayed()
        compose.onNodeWithText(
            "We’ve fixed a few bugs to make PureApps APK Installer run more smoothly. " +
                "Please update to keep using the app. Thanks for using PureApps APK Installer!",
        ).assertIsDisplayed()
        compose.onNodeWithText("1.3.5", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Release notes for the test.").assertDoesNotExist()
        compose.onNodeWithText("Check again").assertDoesNotExist()
        compose.onNodeWithText("Later").assertDoesNotExist()
        val support = compose.onNodeWithText("Contact support")
        val exit = compose.onNodeWithText("Exit")
        val supportBounds = support.fetchSemanticsNode().boundsInRoot
        val exitBounds = exit.fetchSemanticsNode().boundsInRoot
        assertEquals(supportBounds.center.y, exitBounds.center.y, 1f)
        assertTrue(supportBounds.right < exitBounds.left)
        assertTrue(supportBounds.width > exitBounds.width)
        compose.onNodeWithText("Update on Google Play").performClick()
        support.performClick()
        exit.performClick()
        compose.runOnIdle { assertEquals(listOf("play", "help", "exit"), actions) }
    }

    @Test fun suggestedCanBeDismissedAndUnsupportedHasNoInstallAction() {
        val actions = show(UpdateDecision.Suggested)
        compose.onNodeWithText("Update available").assertIsDisplayed()
        compose.onNodeWithText("1.3.5", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Update on Google Play to get the latest improvements.").assertIsDisplayed()
        compose.onNodeWithText("Download size:", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Later").performClick()
        compose.onNodeWithText("Update available").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("later"), actions) }

        show(UpdateDecision.Unsupported)
        compose.onNodeWithText("Update on Google Play").assertDoesNotExist()
        compose.onNodeWithText("Check again").assertDoesNotExist()
        compose.onNodeWithText("Contact support").assertIsDisplayed()
        compose.onNodeWithText("Exit").assertIsDisplayed()
    }

    @Test fun manualVersionPromptUsesGooglePlayWithoutAnArtifact() {
        val actions = mutableListOf<String>()
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme(darkTheme = false) {
                    ProductUpdateDialog(UpdateNotice("1.3.6", UpdateDecision.Suggested),
                        onPlayStore = { actions += "play" }, onHelp = {}, onLater = {}, onExit = {})
                }
            }
        }
        compose.onNodeWithText("Update available").assertIsDisplayed()
        compose.onNodeWithText("Update on Google Play to get the latest improvements.").assertIsDisplayed()
        compose.onNodeWithText("1.3.6", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Update on Google Play").performClick()
        compose.runOnIdle { assertEquals(listOf("play"), actions) }
    }

    @Test fun playUpdatePromptUsesGooglePlayAndOmitsWebsiteApkSize() {
        val actions = show(UpdateDecision.Suggested, showArtifactSize = false)
        compose.onNodeWithText("Update available").assertIsDisplayed()
        compose.onNodeWithText("1.3.5", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Download size:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Update on Google Play").performClick()
        compose.runOnIdle { assertEquals(listOf("play"), actions) }
    }

    private fun show(decision: UpdateDecision, showArtifactSize: Boolean = true): List<String> {
        val actions = mutableListOf<String>()
        val visible = mutableStateOf(true)
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme(darkTheme = false) {
                    if (visible.value) ProductUpdateDialog(
                        UpdateNotice(manifest, decision),
                        onPlayStore = { actions += "play" },
                        onHelp = { actions += "help" },
                        onLater = {
                            actions += "later"
                            visible.value = false
                        },
                        onExit = { actions += "exit" },
                        showArtifactSize = showArtifactSize,
                    )
                }
            }
        }
        return actions
    }
}
