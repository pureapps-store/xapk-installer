package app.pwhs.core.install

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ru.solrudev.ackpine.installer.InstallFailure
import ru.solrudev.ackpine.installer.PackageInstaller
import ru.solrudev.ackpine.installer.createSession
import ru.solrudev.ackpine.installer.getSession
import ru.solrudev.ackpine.installer.getSessions
import ru.solrudev.ackpine.installer.parameters.InstallerType
import ru.solrudev.ackpine.installer.parameters.PackageSource
import ru.solrudev.ackpine.session.ProgressSession
import ru.solrudev.ackpine.session.Session
import ru.solrudev.ackpine.session.parameters.Confirmation
import ru.solrudev.ackpine.session.progress
import ru.solrudev.ackpine.session.state
import java.io.File
import java.io.InvalidClassException
import java.util.UUID

enum class InstallStatus { Pending, Preparing, ReadyForConfirmation, Committed, Installed, Canceled, Failed }
enum class InstallProblem {
    Blocked, Conflict, SignatureConflict, Downgrade, MissingSplits, AndroidVersion, AbiMismatch,
    Incompatible, MissingSystemLibrary, TestOnly, Invalid, Storage, Timeout, Other,
}

data class InstallUpdate(val status: InstallStatus, val problem: InstallProblem? = null, val diagnostic: String? = null)

class SystemInstallGateway(context: Context) {
    private val app = context.applicationContext
    private val installer by lazy { PackageInstaller.getInstance(app) }

    /** Adapted from Universal Installer's phone DefaultInstallController (GPL-3.0-only). */
    fun create(apks: List<File>, label: String): InstallHandle {
        require(apks.isNotEmpty())
        return InstallHandle(installer.createSession(apks.map(Uri::fromFile)) {
            installerType = InstallerType.SESSION_BASED
            confirmation = Confirmation.IMMEDIATE
            packageSource = PackageSource.LocalFile
            name = label
            // Ackpine 0.25.4 defaults to requireUserAction = true.
        })
    }

    suspend fun find(id: UUID): InstallHandle? = try {
        installer.getSession(id)?.let(::InstallHandle)
    } catch (failure: InvalidClassException) {
        if (legacySessionsEnded(failure)) null else throw failure
    }

    /**
     * The journal is written before creation and bound before launch. An unbound Pending
     * session was never launched. Any other unresolved session blocks a second install.
     */
    suspend fun clearUnstartedAndCheck(): Boolean {
        val sessions = try {
            installer.getSessions()
        } catch (incompatible: InvalidClassException) {
            // Ackpine 0.25.4 deserializes historical failures even when querying active sessions.
            return legacySessionsEnded(incompatible)
        }
        for (session in sessions) {
            // Terminal sessions cannot become active again. Subscribing to each one's
            // state waits for a main-thread callback per historical install on slow TVs.
            if (session.isCompleted || session.isCancelled) continue
            val state = session.state.first()
            if (state == Session.State.Pending) session.cancel()
            else if (!state.isTerminal) return false
        }
        return app.packageManager.packageInstaller.mySessions.isEmpty()
    }

    private suspend fun legacySessionsEnded(failure: InvalidClassException): Boolean =
        failure.classname == InstallFailure::class.java.name &&
            onlyTerminalAckpineSessions(File(app.noBackupFilesDir, "ackpine.sessiondb")) &&
            app.packageManager.packageInstaller.mySessions.isEmpty()
}

/** Read Ackpine 0.25.4 state metadata without decoding or changing the historical failure. */
internal suspend fun onlyTerminalAckpineSessions(file: File): Boolean = withContext(Dispatchers.IO) {
    try {
        val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        SQLiteDatabase.openDatabase(file.path, null, flags).use { db ->
            db.rawQuery("SELECT DISTINCT state FROM sessions", null).use { cursor ->
                // Unknown/missing states or an unexpectedly empty store cannot establish completion.
                if (!cursor.moveToFirst()) return@withContext false
                do {
                    when (cursor.getString(0)) {
                        "CANCELLED", "FAILED", "SUCCEEDED" -> Unit
                        else -> return@withContext false
                    }
                } while (cursor.moveToNext())
                true
            }
        }
    } catch (_: SQLiteException) {
        false
    }
}

class InstallHandle internal constructor(private val session: ProgressSession<InstallFailure>) {
    val id: UUID get() = session.id

    val updates: Flow<InstallUpdate> = session.state.map { state ->
        when (state) {
            Session.State.Pending -> InstallUpdate(InstallStatus.Pending)
            Session.State.Active -> InstallUpdate(InstallStatus.Preparing)
            Session.State.Awaiting -> InstallUpdate(InstallStatus.ReadyForConfirmation)
            Session.State.Committed -> InstallUpdate(InstallStatus.Committed)
            Session.State.Succeeded -> InstallUpdate(InstallStatus.Installed)
            Session.State.Cancelled -> InstallUpdate(InstallStatus.Canceled)
            is Session.State.Failed -> state.failure.asInstallUpdate()
        }
    }

    val progress: Flow<Float> = session.progress.map { estimate ->
        if (estimate.max > 0) (estimate.progress.toFloat() / estimate.max).coerceIn(0f, 1f) else 0f
    }

    fun prepare() { session.launch() }
    fun confirm() { session.commit() }
    fun cancelPreparation() { session.cancel() }
}

/** Android prefixes EXTRA_STATUS_MESSAGE with its legacy reason on AOSP. The rest can contain private data. */
internal fun InstallFailure.asInstallUpdate(): InstallUpdate {
    val code = message?.take(80)?.substringBefore(':')
    val reason = platformInstallReasons[code]
    if (reason != null) return InstallUpdate(InstallStatus.Failed, reason, code)
    // STATUS_FAILURE_ABORTED is also used for verifier errors. Handle those explicit reasons above.
    if (this is InstallFailure.Aborted) return InstallUpdate(InstallStatus.Canceled)
    // Ackpine 0.25.4 uses this fallback when a dismissed confirmation leaves the session waiting.
    if (this is InstallFailure.Generic && message?.matches(stalledConfirmationMessage) == true) {
        return InstallUpdate(InstallStatus.Canceled)
    }
    val fallback = when (this) {
        is InstallFailure.Blocked -> InstallProblem.Blocked
        is InstallFailure.Conflict -> InstallProblem.Conflict
        is InstallFailure.Incompatible -> InstallProblem.Incompatible
        is InstallFailure.Invalid -> InstallProblem.Invalid
        is InstallFailure.Storage -> InstallProblem.Storage
        is InstallFailure.Timeout -> InstallProblem.Timeout
        else -> InstallProblem.Other
    }
    return InstallUpdate(InstallStatus.Failed, fallback)
}

private val stalledConfirmationMessage = Regex("""Session [0-9]+ is dead\.""")

// Only fixed platform identifiers from PackageManager.installStatusToString may leave the gateway.
private val platformInstallReasons = mapOf(
    "INSTALL_FAILED_MISSING_SPLIT" to InstallProblem.MissingSplits,
    "INSTALL_FAILED_OLDER_SDK" to InstallProblem.AndroidVersion,
    "INSTALL_FAILED_NEWER_SDK" to InstallProblem.AndroidVersion,
    "INSTALL_FAILED_DEPRECATED_SDK_VERSION" to InstallProblem.AndroidVersion,
    "INSTALL_FAILED_NO_MATCHING_ABIS" to InstallProblem.AbiMismatch,
    "INSTALL_FAILED_CPU_ABI_INCOMPATIBLE" to InstallProblem.AbiMismatch,
    "INSTALL_FAILED_MULTI_ARCH_NOT_MATCH_ALL_NATIVE_ABIS" to InstallProblem.AbiMismatch,
    "INSTALL_FAILED_MISSING_FEATURE" to InstallProblem.Incompatible,
    "INSTALL_FAILED_MISSING_SHARED_LIBRARY" to InstallProblem.MissingSystemLibrary,
    "INSTALL_FAILED_UPDATE_INCOMPATIBLE" to InstallProblem.SignatureConflict,
    "INSTALL_FAILED_VERSION_DOWNGRADE" to InstallProblem.Downgrade,
    "INSTALL_FAILED_CONFLICTING_PROVIDER" to InstallProblem.Conflict,
    "INSTALL_FAILED_DUPLICATE_PERMISSION" to InstallProblem.Conflict,
    "INSTALL_FAILED_INSUFFICIENT_STORAGE" to InstallProblem.Storage,
    "INSTALL_FAILED_USER_RESTRICTED" to InstallProblem.Blocked,
    "INSTALL_FAILED_VERIFICATION_TIMEOUT" to InstallProblem.Timeout,
    "INSTALL_FAILED_VERIFICATION_FAILURE" to InstallProblem.Invalid,
    "INSTALL_FAILED_TEST_ONLY" to InstallProblem.TestOnly,
    "INSTALL_FAILED_INVALID_APK" to InstallProblem.Invalid,
    "INSTALL_FAILED_BAD_SIGNATURE" to InstallProblem.Invalid,
    "INSTALL_PARSE_FAILED_NO_CERTIFICATES" to InstallProblem.Invalid,
    "INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES" to InstallProblem.Invalid,
    "INSTALL_PARSE_FAILED_MANIFEST_MALFORMED" to InstallProblem.Invalid,
)
