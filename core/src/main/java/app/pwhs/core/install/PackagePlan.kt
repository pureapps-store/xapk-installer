package app.pwhs.core.install

import android.net.Uri
import java.io.File
import java.util.UUID

const val MAX_SELECTED_APKS = 128

enum class PackageFormat { APK, XAPK, APKS, APKM, APK_SET }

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
    val installedRelation: InstalledRelation,
    val obbCount: Int,
    internal val fileDigests: Map<String, ByteArray>,
    val launchActivity: String? = null,
) {
    val source: Uri get() = sources.first()
}
