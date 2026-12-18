package app.pwhs.core.install

import android.net.Uri
import java.io.File
import java.util.UUID

const val MAX_SELECTED_APKS = 128

enum class PackageFormat { APK, XAPK, APKS, APKM, APK_SET }

val packageFileFormats: Set<String> = setOf("APK", "XAPK", "APKM", "APK+", "APKS")
val packageBundleFormats: Set<String> = packageFileFormats - "APK"

/** The filename extension is a hint. Inspection still determines the actual contents. */
fun packageFileFormat(fileName: String): String? =
    fileName.substringAfterLast('.', "").uppercase().takeIf { it in packageFileFormats }

enum class InstalledRelation { UNKNOWN, UPDATE, REINSTALL, DOWNGRADE, SIGNATURE_CONFLICT }

class PackagePlan internal constructor(
    val operationId: UUID,
    val sources: List<Uri>,
    val filename: String,
    val format: PackageFormat,
    val sourceBytes: Long,
    val label: String,
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
    val minSdk: Int?,
    val targetSdk: Int?,
    val apkFiles: List<File>,
    val signerFingerprints: List<String>,
    val signerHistory: Set<String>,
    val installedRelation: InstalledRelation,
    val obbCount: Int,
    internal val fileDigests: Map<String, ByteArray>,
    internal val stagedApkStamps: Map<String, StagedApkStamp>,
    internal val sourceStamp: PackageSourceStamp? = null,
    val launchActivity: String? = null,
    val nativeAbis: List<String> = emptyList(),
) {
    val source: Uri get() = sources.first()

    /** Identifies the same unchanged source for local display caching. */
    val sourceRevision: String? get() = sourceStamp?.revision
}

internal data class StagedApkStamp(
    val device: Long,
    val inode: Long,
    val size: Long,
    val changeSeconds: Long,
    val changeNanos: Long,
)

internal data class PackageSourceStamp(
    val device: Long,
    val inode: Long,
    val size: Long,
    val changeSeconds: Long,
    val changeNanos: Long,
    val modifiedSeconds: Long,
    val modifiedNanos: Long,
) {
    val revision: String
        get() = "$device:$inode:$size:$changeSeconds:$changeNanos:$modifiedSeconds:$modifiedNanos"
}
