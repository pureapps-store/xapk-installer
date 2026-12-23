package app.pwhs.universalinstaller.state

import android.content.Context
import android.util.AtomicFile
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import app.pwhs.universalinstaller.presentation.product.ArchiveDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

@Serializable
internal data class SelectedFile(
    val id: String,
    val uri: String,
    val filename: String,
    val format: String,
    val bytes: Long,
    val selectedAt: Long,
    val needsReselection: Boolean = false,
    val sourceLabel: String? = null,
    val addedAtMillis: Long? = null,
    val modifiedAtMillis: Long? = null,
    val packageName: String? = null,
    val version: String? = null,
    val minSdk: Int? = null,
    val archiveDetails: ArchiveDetails? = null,
    val versionCode: Long? = null,
    val xapkReview: SavedXapkReview? = null,
    val sharedFileUri: String? = null,
)

@Serializable
internal data class SavedXapkReview(
    val sourceRevision: String,
    val configuration: String,
    val label: String,
    val hasExpansion: Boolean,
    val signerHistory: Set<String>,
)

@Serializable
internal enum class Outcome { Installed, Partial, Failed, Canceled, Unknown, Uninstalled }

@Serializable
internal data class TvInstallCheck(val versionCode: Long, val signers: List<String>, val previousUpdate: Long?) {
    fun matches(start: Long, updated: Long, version: Long, installedSigners: List<String>): Boolean =
        updated >= start && (previousUpdate == null || updated > previousUpdate) &&
            version == versionCode && signers.isNotEmpty() && signers == installedSigners
}

@Serializable
internal data class Operation(
    val id: String,
    val fileId: String?,
    val label: String,
    val packageName: String,
    val selectedSplits: List<String>,
    val expansionRequired: Boolean,
    val startedAt: Long,
    val launchable: Boolean = false, // Older journals stored only the launcher hint.
    val sessionId: String? = null,
    val confirmationStarted: Boolean = false,
    val launchActivity: String? = null,
    val fileName: String? = null,
    val version: String? = null,
    // Local consent boundary for the in-flight session, removed from completed history.
    val usageEpoch: Long? = null,
    val usageSource: String? = null,
    val usageFormat: String? = null,
    val firstUsageVisit: Boolean = false,
    val stagingId: String? = null,
    val reinstall: Boolean = false,
    val fileInstallSource: AppInstallSource? = null,
    val tvCheck: TvInstallCheck? = null,
) {
    val stageId get() = stagingId ?: id
}

@Serializable
internal data class HistoryRecord(
    val operation: Operation,
    val endedAt: Long,
    val outcome: Outcome,
    val resultCode: String? = null,
    val failureProblem: String? = null,
    val iconPng: String? = null,
)

@Serializable
internal data class KnownAppInstall(
    val packageName: String,
    val signerFingerprints: List<String>,
    val minSdk: Int?,
    val firstInstalledAtMillis: Long?,
)

@Serializable
internal data class JournalState(
    val files: List<SelectedFile> = emptyList(),
    val history: List<HistoryRecord> = emptyList(),
    val active: Operation? = null,
    val theme: String = "System",
    val hideInstalledApps: Boolean = false,
    val showSystemApps: Boolean = false,
    val appsFormatFilter: String? = null,
    val appsPermissionSetupComplete: Boolean = false,
    val resumeTvInstallPermissionSetup: Boolean = false,
    val knownAppInstalls: List<KnownAppInstall> = emptyList(),
    val homeInstructionsDismissed: Boolean = false,
) {
    /** Collapse only records which identify the same provider document. Preserve historical retries. */
    fun consolidateFiles(key: (String) -> String, persisted: Set<String>): JournalState {
        val groups = files.groupBy { key(it.uri) }
        if (groups.size == files.size) return this
        val aliases = mutableMapOf<String, String>()
        val kept = groups.values.map { group ->
            val latest = group.first()
            val durable = group.firstOrNull { it.uri in persisted }
            for (file in group.drop(1)) aliases[file.id] = latest.id
            latest.copy(uri = durable?.uri ?: latest.uri,
                needsReselection = group.all { it.needsReselection },
                sourceLabel = group.firstNotNullOfOrNull { it.sourceLabel })
        }
        fun Operation.remap() = aliases[fileId]?.let { copy(fileId = it) } ?: this
        return copy(files = kept, active = active?.remap(), history = history.map { it.copy(operation = it.operation.remap()) })
    }

    fun begin(operation: Operation): JournalState {
        check(active == null)
        return copy(active = operation)
    }

    fun bind(id: String, sessionId: String): JournalState {
        val current = checkNotNull(active)
        check(current.id == id && (current.sessionId == null || current.sessionId == sessionId))
        return copy(active = current.copy(sessionId = sessionId))
    }

    fun confirming(id: String, sessionId: String): JournalState {
        val current = checkNotNull(active)
        check(current.id == id && current.sessionId == sessionId)
        return copy(active = current.copy(confirmationStarted = true))
    }

    fun complete(record: HistoryRecord): JournalState {
        val current = active ?: return this
        if (current.id != record.operation.id || current.sessionId != record.operation.sessionId) return this
        return copy(active = null).appendHistory(record)
    }

    fun appendHistory(record: HistoryRecord): JournalState {
        if (history.any { it.operation.id == record.operation.id }) return this
        return copy(history = (listOf(record) + history).take(MAX_HISTORY))
    }

    fun completedInstall(packageName: String, lastUpdatedAt: Long): HistoryRecord? = history.firstOrNull { record ->
        record.operation.packageName == packageName &&
            (record.outcome == Outcome.Installed || record.outcome == Outcome.Partial) &&
            lastUpdatedAt in record.operation.startedAt..record.endedAt
    }

    fun knownAppInstall(packageName: String, signerFingerprints: List<String>): KnownAppInstall? {
        if (signerFingerprints.isEmpty()) return null
        val signers = signerFingerprints.distinct().sorted()
        return knownAppInstalls.firstOrNull { it.packageName == packageName && it.signerFingerprints == signers }
    }

    fun rememberAppInstall(install: KnownAppInstall): JournalState {
        if (install.signerFingerprints.isEmpty() || (install.minSdk == null && install.firstInstalledAtMillis == null)) return this
        val existing = knownAppInstall(install.packageName, install.signerFingerprints)
        val merged = install.copy(
            signerFingerprints = install.signerFingerprints.distinct().sorted(),
            minSdk = install.minSdk ?: existing?.minSdk,
            firstInstalledAtMillis = listOfNotNull(existing?.firstInstalledAtMillis, install.firstInstalledAtMillis).minOrNull(),
        )
        if (merged == existing) return this
        return copy(knownAppInstalls = (listOf(merged) + knownAppInstalls.filterNot { it == existing }).take(MAX_HISTORY))
    }

    companion object {
        const val MAX_FILES = 150
        const val MAX_HISTORY = 200
    }
}

/** Sole writer lives in the launcher ViewModel. Each lifecycle boundary is persisted before advancing. */
internal class InstallerJournal(context: Context) {
    private val atomicFile = AtomicFile(File(context.noBackupFilesDir, "installer-journal.json"))
    private val mutex = Mutex()
    private val codec = Json { ignoreUnknownKeys = true }
    private var cached: JournalState? = null

    suspend fun read(): JournalState = withContext(Dispatchers.IO) {
        mutex.withLock { readLocked() }
    }

    suspend fun edit(transform: (JournalState) -> JournalState): JournalState = withContext(Dispatchers.IO) {
        mutex.withLock {
            val old = readLocked()
            val new = transform(old)
            if (new != old) {
                val bytes = codec.encodeToString(JournalState.serializer(), new).encodeToByteArray()
                val stream = atomicFile.startWrite()
                try {
                    stream.write(bytes)
                    stream.fd.sync()
                } catch (failure: Exception) {
                    atomicFile.failWrite(stream)
                    throw failure
                }
                atomicFile.finishWrite(stream)
                if (!atomicFile.readFully().contentEquals(bytes)) throw IOException("Could not persist installer state")
                cached = new
            }
            new
        }
    }

    private fun readLocked(): JournalState = cached ?: try {
        codec.decodeFromString(JournalState.serializer(), atomicFile.readFully().decodeToString())
    } catch (_: FileNotFoundException) {
        JournalState()
    }.also { cached = it }
}
