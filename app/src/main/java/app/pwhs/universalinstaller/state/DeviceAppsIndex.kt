package app.pwhs.universalinstaller.state

import android.util.AtomicFile
import androidx.compose.ui.graphics.ImageBitmap
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import app.pwhs.universalinstaller.presentation.product.InstalledPermission
import app.pwhs.universalinstaller.presentation.product.ProductFile
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

@Serializable
internal data class InstalledAppPreview(
    val label: String?,
    @Transient val icon: ImageBitmap? = null,
    val canOpenApp: Boolean,
    val systemApp: Boolean = false,
    val details: InstalledAppDetails? = null,
    val installSource: AppInstallSource? = null,
) {
    /** Merge facts for the same installed package when Android returns incomplete metadata. */
    fun withKnownDetails(known: InstalledAppPreview?): InstalledAppPreview {
        if (known == null) return this
        val cached = known.details
        return copy(
            label = label ?: known.label,
            icon = icon ?: known.icon,
            details = details?.copy(
                minSdk = details.minSdk ?: cached?.minSdk,
                firstInstalledAtMillis = details.firstInstalledAtMillis ?: cached?.firstInstalledAtMillis,
            ) ?: cached,
        )
    }
}

@Serializable
internal data class InstalledAppDetails(
    val version: String,
    val minSdk: Int?,
    val firstInstalledAtMillis: Long?,
    val permissions: List<InstalledPermission>,
    val baseApkPath: String? = null,
    val versionCode: Long? = null,
    val lastUpdatedAtMillis: Long? = null,
    val signerFingerprints: List<String> = emptyList(),
    val signerHistory: List<String> = emptyList(),
) {
    fun matchesArchiveSigners(archiveSigners: List<String>): Boolean {
        val current = signerFingerprints.toSet()
        val archive = archiveSigners.toSet()
        if (current.isEmpty() || archive.isEmpty()) return false
        return current == archive ||
            (current.size == 1 && archive.size == 1 && archive.single() in signerHistory)
    }
}

@Serializable
internal data class DeviceAppsSnapshot(
    val archives: List<ProductFile>,
    val launchers: List<ProductFile>,
    val installed: Map<String, InstalledAppPreview>,
    val archiveSplitRequirementsIndexed: Boolean = false,
    val launcherLocales: String? = null,
)

/** A disposable copy of the last completed scan. Android and the file scan remain authoritative. */
internal class DeviceAppsIndex(file: File) {
    private val file = AtomicFile(file)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    // Deduplicate writes without retaining up to 4 MiB of serialized inventory.
    private var lastDigest: ByteArray? = null

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

    suspend fun read(): DeviceAppsSnapshot? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val bytes = file.openRead().use { input ->
                    if (input.channel.size() > MAX_BYTES) return@withLock null
                    input.readBytes()
                }
                json.decodeFromString(DeviceAppsSnapshot.serializer(), bytes.decodeToString()).also { lastDigest = digest(bytes) }
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }
    }

    suspend fun save(snapshot: DeviceAppsSnapshot) = withContext(Dispatchers.IO) {
        val archives = if (snapshot.archives.size <= MAX_ARCHIVES) snapshot.archives
            else snapshot.archives.sortedByDescending { it.storageDateMillis }.take(MAX_ARCHIVES)
        val bytes = json.encodeToString(DeviceAppsSnapshot.serializer(), snapshot.copy(archives = archives)).encodeToByteArray()
        if (bytes.size > MAX_BYTES) return@withContext
        mutex.withLock {
            val fingerprint = digest(bytes)
            if (lastDigest?.contentEquals(fingerprint) == true) return@withLock
            try {
                val stream = file.startWrite()
                try {
                    stream.write(bytes)
                    file.finishWrite(stream)
                    lastDigest = fingerprint
                } catch (failure: Exception) {
                    file.failWrite(stream)
                    throw failure
                }
            } catch (_: IOException) {
                // A stale or missing index is safe. The live scan still publishes its results.
            } catch (_: SecurityException) {
                // The private index is optional.
            }
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { file.delete() }
            lastDigest = null
        }
    }

    private companion object {
        const val MAX_BYTES = 4 * 1024 * 1024
        const val MAX_ARCHIVES = 5_000
    }
}
