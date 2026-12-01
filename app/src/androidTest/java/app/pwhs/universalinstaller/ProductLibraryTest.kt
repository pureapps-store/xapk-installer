package app.pwhs.universalinstaller

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.pwhs.universalinstaller.presentation.product.PickerFolderFile
import app.pwhs.universalinstaller.presentation.product.PickerFolderState
import app.pwhs.universalinstaller.presentation.product.ProductAction
import app.pwhs.universalinstaller.presentation.product.ProductFile
import app.pwhs.universalinstaller.presentation.product.ProductPage
import app.pwhs.universalinstaller.presentation.product.ProductScreen
import app.pwhs.universalinstaller.presentation.product.PureAppsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProductLibraryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val app = PickerFolderFile("a", "Notes.apk", "APK", 100)
    private val bundle = PickerFolderFile("b", "Notes.xapk", "XAPK", 200)
    private val actions = mutableListOf<ProductAction>()

    @Test
    fun scopedEmptySearchKeepsSingleDocumentFallback() {
        display(ProductPage.Picker(PickerFolderState("Packages", listOf(app, bundle), incomplete = true)))
        compose.onNodeWithContentDescription("Search by name or format").performTextReplacement("missing")
        compose.onNodeWithText("No match in the files shown.", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Choose a file").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(ProductAction.ChooseFile), actions) }
    }

    @Test
    fun exactFormatSearchMatchesTheSameSingleFileInFolderAndLibrary() {
        display(ProductPage.Picker(PickerFolderState("Packages", listOf(app, bundle))))
        compose.onNodeWithContentDescription("Search by name or format").performTextReplacement(".apk")
        compose.onNodeWithText("1 matching file").assertIsDisplayed()
        compose.onNodeWithText("Notes.xapk").assertDoesNotExist()
        display(ProductPage.Files(listOf(app, bundle).map { ProductFile(it.id, it.name, it.format, it.sizeBytes, 1L) }))
        compose.onNodeWithContentDescription("Search by name or format").performTextReplacement("APK")
        compose.onNodeWithText("1 matching file").assertIsDisplayed()
        compose.onNodeWithText("Notes.xapk").assertDoesNotExist()
    }

    private fun display(page: ProductPage) {
        compose.runOnUiThread {
            compose.activity.setContent { PureAppsTheme { ProductScreen(page, { actions.add(it) }) } }
        }
    }
}
