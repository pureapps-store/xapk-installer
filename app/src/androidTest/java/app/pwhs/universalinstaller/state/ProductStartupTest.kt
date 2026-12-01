package app.pwhs.universalinstaller.state

import android.app.Application
import android.content.pm.PackageInstaller
import android.net.Uri
import app.pwhs.core.install.MAX_SELECTED_APKS
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductTab
import app.pwhs.universalinstaller.presentation.product.ProductPhase
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ProductStartupTest {
    @Test
    fun oversizedPickerSelectionStopsBeforeReadingAnyMember() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.documents((0..MAX_SELECTED_APKS).map { Uri.parse("content://fixture.local/$it") }, 0, true)
        }
        try {
            val page = runBlocking { withTimeout(5_000) { model.page.first { it is ProductPage.Result } } }
            val result = (page as ProductPage.Result).result
            assertEquals(ProductProblem.PackageTooLarge, result.problem)
            assertEquals("inspect_too_many_apks", result.diagnostic)
            assertTrue(result.reviewFailure)
            assertFalse(result.canRetry)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun aPickerResponseWithoutAReadGrantCannotStartInspection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.documents(listOf(Uri.parse("content://fixture.local/base"), Uri.parse("content://fixture.local/en")), 0, true)
        }
        try {
            val page = runBlocking { withTimeout(5_000) { model.page.first { it is ProductPage.Result } } }
            val result = (page as ProductPage.Result).result
            assertEquals(ProductProblem.Unreadable, result.problem)
            assertEquals("picker_read_grant_unavailable", result.diagnostic)
            assertTrue(result.reviewFailure)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }
    @Test
    fun topLevelTabsReturnHomeAndContextualLinksReturnToTheirSource() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        lateinit var model: ProductViewModel
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.action(ProductAction.ChooseFile)
        }
        try {
            assertEquals(ProductEffect.ChooseDocument, runBlocking { withTimeout(5_000) { model.effects.first() } })
            instrumentation.runOnMainSync {
                model.action(ProductAction.SelectTab(ProductTab.Files))
                assertTrue(model.page.value is ProductPage.Files)
                model.action(ProductAction.SelectTab(ProductTab.History))
                assertTrue(model.page.value is ProductPage.History)
                model.action(ProductAction.SelectTab(ProductTab.Files))
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Home)
                model.action(ProductAction.ShowSettings)
                model.action(ProductAction.ShowHistory)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Settings)
            }
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun primaryChoiceDuringStartupOpensOnlyTheSingleDocumentPicker() {
        lateinit var model: ProductViewModel
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.action(ProductAction.ChooseFile)
        }
        try {
            val effect = runBlocking { withTimeoutOrNull(5_000) { model.effects.first() } }
            assertEquals(ProductEffect.ChooseDocument, effect)
            assertEquals(null, model.pickerPage.value)
            instrumentation.runOnMainSync { model.action(ProductAction.ChooseFolder) }
            assertEquals(ProductEffect.ChooseFolder, runBlocking { withTimeout(5_000) { model.effects.first() } })
            instrumentation.runOnMainSync { model.folderSelected(null, 0) }
            assertEquals(null, model.pickerPage.value)
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun settingsBackReturnsToEntryAndMissingShareOffersPicker() {
        lateinit var model: ProductViewModel
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        instrumentation.runOnMainSync {
            model = ProductViewModel(application, SavedStateHandle())
            model.action(ProductAction.ChooseFile)
        }
        try {
            assertEquals(ProductEffect.ChooseDocument, runBlocking { withTimeout(5_000) { model.effects.first() } })
            instrumentation.runOnMainSync {
                model.action(ProductAction.ShowSettings)
                model.action(ProductAction.ShowFiles)
                model.action(ProductAction.ShowHistory)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Files)
                model.action(ProductAction.Back)
                assertTrue(model.page.value is ProductPage.Settings)
                model.inaccessibleHandoff()
            }
            val page = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Result } } }
            val result = (page as ProductPage.Result).result
            assertEquals(ProductProblem.SharedFileUnavailable, result.problem)
            assertFalse(result.canRetry)
            assertTrue(result.reviewFailure)
            instrumentation.runOnMainSync { model.action(ProductAction.ChooseFile) }
            assertEquals(ProductEffect.ChooseDocument, runBlocking { withTimeoutOrNull(5_000) { model.effects.first() } })
        } finally {
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }

    @Test
    fun unresolvedNativeSessionRechecksWithoutStartingAnotherInstall() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val application = ApplicationProvider.getApplicationContext<Application>()
        val installer = application.packageManager.packageInstaller
        assumeTrue("The fixture requires an idle package installer", installer.mySessions.isEmpty())
        // An empty app-owned platform session without an Ackpine handle exercises reconciliation.
        // No APK is written or committed. Only this test's session is ever abandoned.
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        lateinit var model: ProductViewModel
        try {
            instrumentation.runOnMainSync { model = ProductViewModel(application, SavedStateHandle()) }
            val initial = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Progress } } }
            assertEquals(ProductPhase.StatusUnavailable, (initial as ProductPage.Progress).phase)
            instrumentation.runOnMainSync { model.action(ProductAction.ResumeConfirmation) }
            val checked = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Progress && it.recheckComplete } } }
            assertTrue(checked is ProductPage.Progress)
            assertEquals(listOf(id), installer.mySessions.map { it.sessionId })
            installer.abandonSession(id)
            runBlocking { withTimeout(5_000) { while (installer.mySessions.any { it.sessionId == id }) delay(50) } }
            instrumentation.runOnMainSync { model.action(ProductAction.ResumeConfirmation) }
            val home = runBlocking { withTimeoutOrNull(5_000) { model.page.first { it is ProductPage.Home && it.feedback != null } } }
            assertTrue(home is ProductPage.Home)
            assertTrue(installer.mySessions.isEmpty())
        } finally {
            if (installer.mySessions.any { it.sessionId == id }) installer.abandonSession(id)
            instrumentation.runOnMainSync { model.viewModelScope.cancel() }
        }
    }
}
