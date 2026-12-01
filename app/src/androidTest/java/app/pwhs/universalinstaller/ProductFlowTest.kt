package app.pwhs.universalinstaller

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductAssets
import app.pwhs.universalinstaller.presentation.product.ProductOutcome
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductPhase
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import app.pwhs.universalinstaller.presentation.product.ProductRelation
import app.pwhs.universalinstaller.presentation.product.ProductResult
import app.pwhs.universalinstaller.presentation.product.ProductReview
import app.pwhs.universalinstaller.presentation.product.ProductScreen
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProductFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val actions = mutableListOf<ProductAction>()
    private val review = ProductReview(
        appLabel = "Pocket Notes",
        fileName = "Pocket Notes.xapk",
        packageName = "com.example.installer.fixture",
        format = "XAPK",
        sizeBytes = 128_000,
    )

    @Test
    fun appOnlyInstallRequiresExplicitConsent() {
        display(ProductPage.Review(review.copy(assets = ProductAssets.Unsupported)))
        compose.onNodeWithText("Continue without extra data").assertIsNotEnabled()
        compose.onNodeWithText("I want to install without the extra app data").performScrollTo().performClick()
        compose.onNodeWithText("Continue without extra data").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.InstallWithoutData), actions) }
    }

    @Test
    fun permissionInstructionsLinkDirectlyToAndroidSettings() {
        display(ProductPage.Review(review, permissionNeeded = true))
        compose.onNodeWithText("Allow installation requests").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Allow from this source", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open Android settings").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenInstallSettings), actions) }
    }

    @Test
    fun permissionAndMissingDataRequireSeparateDecisions() {
        val withAssets = review.copy(assets = ProductAssets.Unsupported)
        display(ProductPage.Review(withAssets, permissionNeeded = true))
        compose.onNodeWithText("Extra app data will be left out").assertIsDisplayed()
        compose.onNodeWithText("I want to install without the extra app data").assertDoesNotExist()
        compose.onNodeWithText("Open Android settings").assertIsEnabled().performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.OpenInstallSettings), actions) }
        display(ProductPage.Review(withAssets, permissionJustGranted = true, settingsReturnCount = 1))
        compose.onNodeWithText("Continue without extra data").assertIsNotEnabled()
    }

    @Test
    fun partialInstallDoesNotOfferToOpenTheApp() {
        display(ProductPage.Result(ProductResult(ProductOutcome.Partial, "Pocket Notes", canOpenApp = true)))
        compose.onNodeWithText("App installed without extra data").assertIsDisplayed()
        compose.onNodeWithText("Open app").assertDoesNotExist()
        compose.onNodeWithText("Done").assertHasClickAction()
    }

    @Test
    fun unresolvedSessionOnlyOffersStatusRecheck() {
        display(ProductPage.Progress("Pocket Notes", ProductPhase.StatusUnavailable, canResume = true))
        compose.onNodeWithText("Installation status unavailable").assertIsDisplayed()
        compose.onNodeWithText("Confirm installation in Android").assertDoesNotExist()
        compose.onNodeWithText("Check status").performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ResumeConfirmation), actions) }
    }

    @Test
    fun unknownRelationLeavesTheInstallOrUpdateDecisionToAndroid() {
        display(ProductPage.Review(review))
        compose.onNodeWithText("Install app").assertDoesNotExist()
        compose.onNodeWithText("Update app").assertDoesNotExist()
        compose.onNodeWithText("Continue in Android").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }
    }

    @Test
    fun terminalUnknownOffersDoneAndDoesNotRecheckAClosedSession() {
        display(ProductPage.Result(ProductResult(ProductOutcome.Unknown, "Pocket Notes")))
        compose.onNodeWithText("Check status").assertDoesNotExist()
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Done), actions) }
    }

    @Test
    fun unreadableFileGoesDirectlyToThePicker() {
        display(ProductPage.Result(ProductResult(
            ProductOutcome.Failed, problem = ProductProblem.Unreadable, fileName = "Pocket Notes.xapk",
        )))
        compose.onNodeWithText("Pocket Notes.xapk").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        compose.onNodeWithText("Find file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun downgradeOffersAReplacementFile() {
        display(ProductPage.Result(ProductResult(ProductOutcome.Failed, problem = ProductProblem.Downgrade)))
        compose.onNodeWithText("This version is older").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        compose.onNodeWithText("Choose another file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun androidRejectionOffersAReplacementAndKeepsTheDiagnosticCopyable() {
        val diagnostic = "INSTALL_FAILED_INVALID_APK"
        display(ProductPage.Result(ProductResult(
            ProductOutcome.Failed, appLabel = "Pocket Notes", problem = ProductProblem.AndroidRejected,
            diagnostic = diagnostic, fileName = "Pocket Notes.xapk",
        )))
        compose.onNodeWithText("Android rejected this package").assertIsDisplayed()
        compose.onNodeWithText("Package check failed").assertDoesNotExist()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        compose.onNodeWithText(diagnostic).assertDoesNotExist()
        compose.onNodeWithText("Technical details").performScrollTo().performClick()
        compose.onNodeWithText(diagnostic).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Copy technical details").performScrollTo().performClick()
        compose.onNodeWithText("Choose another file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.CopyDiagnostic, ProductAction.ChooseFile), actions) }
    }

    @Test
    fun looseSetReviewShowsFileCountAndRequiresAnExplicitInstallAction() {
        display(ProductPage.Review(review.copy(fileName = "3 APK files selected", format = "APK SET", splitCount = 1)))
        compose.onNodeWithText("3 APK files selected").assertIsDisplayed()
        compose.onNodeWithText("APK set", substring = true).assertIsDisplayed()
        val details = compose.onNodeWithText("Technical details")
        val collapsed = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed")
        val expanded = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded")
        details.performScrollTo().assert(collapsed).performClick()
        details.assert(expanded)
        compose.onNodeWithText("2 APKs").performScrollTo().assertIsDisplayed()
        details.performScrollTo().performClick().assert(collapsed)
        compose.onNodeWithText("2 APKs").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<ProductAction>(), actions) }
        compose.onNodeWithText("Continue in Android").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Install), actions) }
    }

    @Test
    fun handoffOnlyOffersAConfirmationActionWhenTheSessionCanResume() {
        display(ProductPage.Progress("Pocket Notes", ProductPhase.Installing))
        compose.onNodeWithText("Waiting for Android").assertIsDisplayed()
        compose.onNodeWithText("Open Android confirmation").assertDoesNotExist()
        display(ProductPage.Progress("Pocket Notes", ProductPhase.AwaitingConfirmation, canResume = true))
        compose.onNodeWithText("Open Android confirmation").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ResumeConfirmation), actions) }
    }

    @Test
    fun canceledResultOffersDoneAndReviewWithoutInstalling() {
        display(ProductPage.Result(ProductResult(ProductOutcome.Canceled, canRetry = true)))
        compose.onNodeWithText("Done").assertHasClickAction()
        compose.onNodeWithText("Review again").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.Retry()), actions) }
    }

    @Test
    fun updateWithMissingDataOffersBothAReplacementAndExplicitConsent() {
        display(ProductPage.Review(review.copy(assets = ProductAssets.Unsupported, relation = ProductRelation.Update)))
        compose.onNodeWithText("Update without extra data").assertIsNotEnabled()
        compose.onNodeWithText("Choose another file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun backWhilePreparingShowsTheSameCancelDecision() {
        display(ProductPage.Progress("Pocket Notes", ProductPhase.Preparing, canCancel = true))
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Keep installing").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(emptyList<ProductAction>(), actions) }
        compose.onNodeWithText("Cancel installation").performScrollTo().performClick()
        compose.onNodeWithText("Cancel this installation?").assertIsDisplayed()
        compose.onNodeWithText("Keep installing").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(emptyList<ProductAction>(), actions) }
    }

    private fun display(page: ProductPage) {
        compose.runOnUiThread {
            compose.activity.setContent {
                PureAppsTheme { ProductScreen(page = page, onAction = { actions.add(it) }) }
            }
        }
    }
}
