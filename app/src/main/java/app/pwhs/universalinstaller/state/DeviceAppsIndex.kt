package app.pwhs.universalinstaller.state

import android.util.AtomicFile
import androidx.compose.ui.graphics.ImageBitmap
import app.pwhs.universalinstaller.presentation.product.AppInstallSource
import app.pwhs.universalinstaller.presentation.product.InstalledPermission
import app.pwhs.universalinstaller.presentation.product.ProductFile
import java.io.File
import java.io.IOException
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
)

@Serializable
internal data class DeviceAppsSnapshot(
    val archives: List<ProductFile>,
    val launchers: List<ProductFile>,
    val installed: Map<String, InstalledAppPreview>,
    val archiveSplitRequirementsIndexed: Boolean = false,
)

/** A disposable copy of the last completed scan. Android and the file scan remain authoritative. */
internal class DeviceAppsIndex(file: File) {
    private val file = AtomicFile(file)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private var lastBytes: ByteArray? = null

    suspend fun read(): DeviceAppsSnapshot? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val bytes = file.openRead().use { input ->
                    if (input.channel.size() > MAX_BYTES) return@withLock null
                    input.readBytes()
                }
                json.decodeFromString(DeviceAppsSnapshot.serializer(), bytes.decodeToString()).also { lastBytes = bytes }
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
            if (lastBytes?.contentEquals(bytes) == true) return@withLock
            try {
                val stream = file.startWrite()
                try {
                    stream.write(bytes)
                    file.finishWrite(stream)
                    lastBytes = bytes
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
            lastBytes = null
        }
    }

    private companion object {
        const val MAX_BYTES = 4 * 1024 * 1024
        const val MAX_ARCHIVES = 5_000
    }
}
