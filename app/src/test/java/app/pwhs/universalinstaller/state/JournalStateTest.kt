package app.pwhs.universalinstaller.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import kotlinx.serialization.json.Json

class JournalStateTest {
    private val operation = Operation(
        id = "review-id", fileId = "file-id", label = "Fixture", packageName = "test.fixture",
        selectedSplits = listOf("base.apk", "split_en.apk"), expansionRequired = false, startedAt = 42,
    )

    @Test
    fun firstInstallDateSurvivesFreshInstallAndJournalReloadForTheSameSigner() {
        val original = KnownAppInstall("test.fixture", listOf("cert-a", "cert-b"), minSdk = 24, firstInstalledAtMillis = 100L)
        val afterUninstall = JournalState().rememberAppInstall(original)
        val restored = Json.decodeFromString(JournalState.serializer(), Json.encodeToString(JournalState.serializer(), afterUninstall))
        val updated = restored.rememberAppInstall(original.copy(
            signerFingerprints = listOf("cert-b", "cert-a"), minSdk = 28, firstInstalledAtMillis = 200L,
        ))
        val remembered = updated.knownAppInstall("test.fixture", listOf("cert-a", "cert-b"))
        assertEquals(original.copy(minSdk = 28), remembered)
        assertNull(updated.knownAppInstall("test.fixture", listOf("different-cert")))
        assertNull(updated.knownAppInstall("test.other", original.signerFingerprints))
        assertNull(updated.knownAppInstall("test.fixture", emptyList()))
    }

    @Test
    fun cannotBeginSecondOperationBeforeFirstCompletes() {
        val started = JournalState().begin(operation)
        assertThrows(IllegalStateException::class.java) { started.begin(operation.copy(id = "another")) }
    }

    @Test
    fun staleAndDuplicateResultsCannotOverwriteTheOwnedOutcome() {
        val bound = JournalState().begin(operation).bind(operation.id, "session-id")
        val stale = HistoryRecord(operation.copy(sessionId = "other-session"), 43, Outcome.Failed)
        assertEquals(bound, bound.complete(stale))
        val success = HistoryRecord(operation.copy(sessionId = "session-id"), 44, Outcome.Installed)
        val result = bound.complete(success)
        assertNull(result.active)
        assertEquals(listOf(success), result.history)
        assertEquals(result, result.complete(success.copy(outcome = Outcome.Canceled)))
    }

    @Test
    fun uninstallHistoryPersistsWithInstallHistoryAndDeduplicatesResults() {
        val installed = HistoryRecord(operation, 44, Outcome.Installed)
        val uninstall = HistoryRecord(
            operation.copy(id = "uninstall-id", fileId = null, selectedSplits = emptyList(), startedAt = 50),
            51, Outcome.Uninstalled, iconPng = "aWNvbg==",
        )
        val active = operation.copy(id = "other-session", reinstall = true)
        val combined = JournalState(history = listOf(installed), active = active).appendHistory(uninstall)

        assertEquals(listOf(uninstall, installed), combined.history)
        assertEquals(active, combined.active)
        assertEquals(combined, combined.appendHistory(uninstall))
        val saved = Json.encodeToString(JournalState.serializer(), combined)
        assertEquals(combined, Json.decodeFromString(JournalState.serializer(), saved))
    }

    @Test
    fun confirmationCannotBeJournaledForTheWrongSession() {
        val bound = JournalState().begin(operation).bind(operation.id, "session-id")
        assertThrows(IllegalStateException::class.java) { bound.confirming(operation.id, "other-session") }
        assertTrue(bound.confirming(operation.id, "session-id").active!!.confirmationStarted)
    }

    @Test
    fun olderRecordsRemainReadableWithoutPresentationMetadata() {
        val json = """{"files":[{"id":"a","uri":"content://fixture/a","filename":"a.apk","format":"APK","bytes":1,"selectedAt":2}],"history":[{"operation":{"id":"b","fileId":"a","label":"Notes","packageName":"demo.notes","selectedSplits":[],"expansionRequired":false,"startedAt":3},"endedAt":4,"outcome":"Installed"}]}"""
        val old = Json.decodeFromString(JournalState.serializer(), json)
        assertFalse(old.hideInstalledApps)
        assertFalse(old.showSystemApps)
        assertFalse(old.homeInstructionsDismissed)
        assertFalse(old.files.single().needsReselection)
        assertNull(old.history.single().operation.fileName)
        assertNull(old.history.single().operation.version)
        assertFalse(old.history.single().operation.reinstall)
        assertNull(old.history.single().iconPng)
        assertNull(old.history.single().failureProblem)
    }

    @Test
    fun dismissedHomeInstructionsSurviveJournalSerialization() {
        val hidden = JournalState(homeInstructionsDismissed = true)
        assertTrue(Json.decodeFromString(JournalState.serializer(),
            Json.encodeToString(JournalState.serializer(), hidden)).homeInstructionsDismissed)
    }

    @Test
    fun oldDocumentAliasesKeepTheDurableGrantAndRemapHistoricalAndActiveReferences() {
        val tree = SelectedFile("recent", "tree-alias", "Notes.apk", "APK", 12, 10, needsReselection = true)
        val direct = tree.copy(id = "durable", uri = "document", selectedAt = 8, needsReselection = false)
        val other = direct.copy(id = "other", uri = "other-document", selectedAt = 5)
        val op = operation.copy(fileId = direct.id)
        val state = JournalState(listOf(tree, direct, other), listOf(HistoryRecord(op, 10, Outcome.Canceled)), op)
        val merged = state.consolidateFiles({ if (it == tree.uri) direct.uri else it }, setOf(direct.uri))
        assertEquals(listOf(tree.copy(uri = direct.uri, needsReselection = false), other), merged.files)
        assertEquals(tree.id, merged.active?.fileId)
        assertEquals(tree.id, merged.history.single().operation.fileId)
        assertEquals(merged, merged.consolidateFiles({ it }, setOf(direct.uri)))
    }

    @Test
    fun retryOnlyRepeatsInputsForRecoverableConditions() {
        val conditions = ProductProblem.entries.filter { it.canRetry }.toSet()
        assertEquals(setOf(ProductProblem.Storage, ProductProblem.TemporaryRead, ProductProblem.LegacyBlocked, ProductProblem.InstallTimeout, ProductProblem.Unknown), conditions)
    }
}
