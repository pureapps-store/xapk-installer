package app.pwhs.universalinstaller.updates

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException

internal enum class UpdateCheck { Current, Available, Incompatible, Unavailable, InvalidRelease, Skipped }

internal data class UpdateNotice(val version: String, val decision: UpdateDecision, val manifest: UpdateManifest? = null) {
    constructor(manifest: UpdateManifest, decision: UpdateDecision) : this(manifest.version, decision, manifest)

    val required = decision == UpdateDecision.Required || decision == UpdateDecision.Unsupported
}

internal data class UpdateState(val notice: UpdateNotice? = null, val checking: Boolean = false)

@Serializable
internal data class UpdateSnapshot(
    val body: String,
    val etag: String?,
    val checkedAt: Long,
    val dismissedBuild: Long? = null,
)

internal interface UpdateStorage {
    suspend fun read(): UpdateSnapshot?
    suspend fun write(value: UpdateSnapshot): Boolean
}

internal sealed interface FeedResponse {
    data class Manifest(val body: String, val etag: String?) : FeedResponse
    data object NotModified : FeedResponse
    data object Invalid : FeedResponse
}

internal class UpdateCoordinator(
    private val appId: String,
    private val installedBuild: Long,
    private val sdk: Int,
    private val storage: UpdateStorage,
    private val now: () -> Long,
    private val fetch: suspend (etag: String?) -> FeedResponse,
) {
    private val policyLock = Mutex()
    private val requestLock = Mutex()
    private val mutableState = MutableStateFlow(UpdateState())
    val state = mutableState.asStateFlow()
    private var restored = false
    private var snapshot: UpdateSnapshot? = null
    private var release: UpdateManifest? = null
    private var manualVersion: String? = null
    private var lastCheck: Pair<Long, UpdateCheck>? = null
    private var nextAutomaticDelay = 0L
    private var retryDelay = 60_000L

    suspend fun restore() = policyLock.withLock { restoreLocked() }

    suspend fun blocksInstall(): Boolean = policyLock.withLock {
        restoreLocked()
        mutableState.value.notice?.required == true
    }

    suspend fun dismissSuggested() = policyLock.withLock {
        val notice = mutableState.value.notice ?: return@withLock
        if (notice.decision == UpdateDecision.Suggested) {
            manualVersion = null
            val current = snapshot
            val dismissedBuild = notice.manifest?.build ?: release?.takeIf {
                it.decision(installedBuild, sdk) == UpdateDecision.Suggested
            }?.build
            if (current != null && dismissedBuild != null) {
                // Dismiss for this process even if the device could not persist the preference.
                val dismissed = current.copy(dismissedBuild = dismissedBuild)
                withContext(NonCancellable) {
                    storage.write(dismissed)
                    snapshot = dismissed
                    publish()
                }
            } else publish()
        }
    }

    /** A manual Google Play version check does not need website APK download metadata. */
    suspend fun checkVersion(installedVersion: String): UpdateCheck = requestLock.withLock {
        restore()
        mutableState.update { it.copy(checking = true) }
        try {
            val response = fetch(null).let { if (it == FeedResponse.NotModified) fetch(null) else it }
            val body = (response as? FeedResponse.Manifest)?.body ?: return@withLock UpdateCheck.InvalidRelease
            val version = parsePublishedVersion(body, appId) ?: return@withLock UpdateCheck.InvalidRelease
            policyLock.withLock {
                manualVersion = version.takeIf { it != installedVersion }
                publish()
            }
            if (version == installedVersion) UpdateCheck.Current else UpdateCheck.Available
        } catch (_: IOException) {
            UpdateCheck.Unavailable
        } finally {
            mutableState.update { it.copy(checking = false) }
        }
    }

    suspend fun check(manual: Boolean): UpdateCheck = requestLock.withLock {
        restore()
        val time = now()
        lastCheck?.let { (finishedAt, result) ->
            if (time - finishedAt in 0 until MANUAL_COOLDOWN_MS) {
                if (manual && result == UpdateCheck.Available) policyLock.withLock { publish(showDismissed = true) }
                return result
            }
            if (!manual && time - finishedAt in 0 until nextAutomaticDelay) return UpdateCheck.Skipped
        }
        val cached = policyLock.withLock {
            val interval = if (mutableState.value.notice?.required == true) REQUIRED_REFRESH_MS else DAILY_MS
            if (!manual && snapshot?.let { time - it.checkedAt in 0 until interval } == true) return UpdateCheck.Skipped
            mutableState.update { it.copy(checking = true) }
            snapshot
        }
        try {
            val response = fetch(cached?.etag).let {
                if (it == FeedResponse.NotModified && cached?.etag == null) fetch(null) else it
            }
            val result = policyLock.withLock {
                when (response) {
                    is FeedResponse.Manifest -> accept(response, manual)
                    FeedResponse.NotModified -> if (cached?.etag == null) UpdateCheck.InvalidRelease
                        else applySnapshot(requireNotNull(snapshot).copy(checkedAt = now()), requireNotNull(release), manual)
                    FeedResponse.Invalid -> UpdateCheck.InvalidRelease
                }
            }
            finishCheck(result, transient = false)
        } catch (_: IOException) {
            finishCheck(UpdateCheck.Unavailable, transient = true)
        } finally {
            mutableState.update { it.copy(checking = false) }
        }
    }

    private suspend fun restoreLocked() {
        if (restored) return
        storage.read()?.let { stored ->
            parseUpdateManifest(stored.body, appId)?.let {
                snapshot = stored.copy(etag = validUpdateEtag(stored.etag))
                release = it
            }
        }
        restored = true
        publish()
    }

    private suspend fun accept(response: FeedResponse.Manifest, manual: Boolean): UpdateCheck {
        val parsed = parseUpdateManifest(response.body, appId) ?: return UpdateCheck.InvalidRelease
        if (release?.let { !parsed.supersedes(it) } == true) return UpdateCheck.InvalidRelease
        val next = UpdateSnapshot(response.body, validUpdateEtag(response.etag), now(), snapshot?.dismissedBuild)
        return applySnapshot(next, parsed, manual)
    }

    private suspend fun applySnapshot(next: UpdateSnapshot, parsed: UpdateManifest, manual: Boolean): UpdateCheck =
        withContext(NonCancellable) {
            if (!storage.write(next)) return@withContext UpdateCheck.Unavailable
            snapshot = next
            release = parsed
            publish(showDismissed = manual)
            when (parsed.decision(installedBuild, sdk)) {
                UpdateDecision.Current -> UpdateCheck.Current
                UpdateDecision.Incompatible -> UpdateCheck.Incompatible
                else -> UpdateCheck.Available
            }
        }

    private fun publish(showDismissed: Boolean = false) {
        val releaseNotice = release?.let {
            when (val decision = it.decision(installedBuild, sdk)) {
                UpdateDecision.Required, UpdateDecision.Unsupported -> UpdateNotice(it, decision)
                UpdateDecision.Suggested -> if (snapshot?.dismissedBuild == it.build && !showDismissed) null
                    else UpdateNotice(it, decision)
                else -> null
            }
        }
        // Only a validated release policy can require an update or block installs.
        val notice = if (releaseNotice?.required == true) releaseNotice else
            manualVersion?.let { UpdateNotice(it, UpdateDecision.Suggested) } ?: releaseNotice
        mutableState.update { it.copy(notice = notice) }
    }

    private fun finishCheck(result: UpdateCheck, transient: Boolean): UpdateCheck {
        lastCheck = now() to result
        nextAutomaticDelay = when {
            transient -> retryDelay
            result == UpdateCheck.Unavailable || result == UpdateCheck.InvalidRelease -> DAILY_MS
            else -> 0L
        }
        retryDelay = if (transient) (retryDelay * 2).coerceAtMost(30 * 60_000L) else 60_000L
        return result
    }

    private companion object {
        const val DAILY_MS = 24 * 60 * 60_000L
        const val REQUIRED_REFRESH_MS = 5 * 60_000L
        const val MANUAL_COOLDOWN_MS = 3_000L
    }
}

private val etagPattern = Regex("""(?:W/)?"[!#-~]*"""")

internal fun validUpdateEtag(value: String?): String? =
    value?.takeIf { it.length <= 512 && etagPattern.matches(it) }
