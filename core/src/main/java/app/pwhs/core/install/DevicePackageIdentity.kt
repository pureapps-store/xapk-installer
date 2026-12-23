package app.pwhs.core.install

import android.os.Build
import com.android.apksig.ApkVerifier
import com.android.apksig.apk.ApkUtils
import com.android.apksig.apk.ApkSigningBlockNotFoundException
import com.android.apksig.internal.zip.LocalFileRecord
import com.android.apksig.internal.zip.ZipUtils
import com.android.apksig.util.DataSource
import com.android.apksig.util.DataSources
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry

private const val MAX_IDENTITY_SCAN_BYTES = 16 * MIB
private const val MAX_IDENTITY_APK_ENTRIES = 32_768
private const val MAX_IDENTITY_BUNDLE_ENTRIES = 512

data class DevicePackagePreview(
    val packageName: String?,
    val version: String?,
    val minSdk: Int?,
    val signerFingerprints: List<String> = emptyList(),
    val versionCode: Long? = null,
    val requiresAdditionalApks: Boolean = false,
)

/** Bounded display hints. Installation and removal re-inspect the selected file. */
fun readDevicePackagePreview(file: File, checkActive: () -> Unit): DevicePackagePreview? =
    readDevicePackagePreview(file, null, checkActive)

fun readDevicePackagePreview(file: File, scratchDirectory: File?, checkActive: () -> Unit): DevicePackagePreview? = try {
    val format = packageFileFormat(file.name)
    if (format != null && format != "APK") {
        PackageArchive.open(file, MAX_IDENTITY_BUNDLE_ENTRIES, checkActive).use { archive ->
            val manifest = archive.entries.firstOrNull { it.name == APK_MANIFEST && !it.isDirectory }
            if (manifest != null) {
                readStandaloneApkPreview(file, archive.read(manifest, MANIFEST_BYTES, checkActive), scratchDirectory, checkActive)
            } else readBundlePackagePreview(file, archive, scratchDirectory, checkActive)
        }
    } else {
        val manifest = PackageArchive.readApkPreviewManifest(file, MAX_IDENTITY_APK_ENTRIES, checkActive)
        if (manifest != null) {
            readStandaloneApkPreview(file, manifest, scratchDirectory, checkActive)
        } else PackageArchive.open(file, MAX_IDENTITY_BUNDLE_ENTRIES, checkActive).use { archive ->
            readBundlePackagePreview(file, archive, scratchDirectory, checkActive)
        }
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

private fun readStandaloneApkPreview(
    file: File, manifest: ByteArray, scratchDirectory: File?, checkActive: () -> Unit,
): DevicePackagePreview? {
    val metadata = readApkManifestPreview(manifest, checkActive) ?: return null
    val preview = metadata.identity.copy(
        requiresAdditionalApks = metadata.splitName != null || missingRequiredSplits(metadata, listOf(metadata)),
    )
    return if (scratchDirectory == null || metadata.splitName != null) preview else preview.withSignerFingerprints {
        RandomAccessFile(file, "r").use { readSignerFingerprints(DataSources.asDataSource(it), checkActive) }
    }
}

private fun readBundlePackagePreview(
    file: File, archive: PackageArchive, scratchDirectory: File?, checkActive: () -> Unit,
): DevicePackagePreview? {
    val candidates = archive.entries.filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
    if (candidates.isEmpty()) return DevicePackagePreview(null, null, null, requiresAdditionalApks = true)
    if (candidates.size > MAX_SELECTED_APKS) return null
    val ordered = candidates.sortedBy { entry ->
        val name = entry.name.substringAfterLast('/').lowercase()
        when {
            name == "base.apk" -> 0
            name.startsWith("config.") || name.startsWith("split") -> 2
            else -> 1
        }
    }
    val parts = mutableListOf<ApkManifestPreview>()
    var base: ApkManifestPreview? = null
    // Probe other split manifests when they can be read without expanding large extra APKs.
    var remainingSplitBytes = MAX_IDENTITY_SCAN_BYTES
    for (candidate in ordered) {
        checkActive()
        val findingBase = base == null
        val includeSigners = findingBase && scratchDirectory != null
        val preview = try {
            when {
                candidate.method == ZipEntry.STORED -> RandomAccessFile(file, "r").use {
                    val data = DataSources.asDataSource(it).slice(candidate.dataOffset, candidate.size)
                    readNestedApkPreview(data, includeSigners, checkActive)
                }
                candidate.size <= (if (findingBase) MAX_IDENTITY_SCAN_BYTES else remainingSplitBytes) -> {
                    if (!findingBase) remainingSplitBytes -= candidate.size
                    val bytes = archive.read(candidate, MAX_IDENTITY_SCAN_BYTES.toInt(), checkActive)
                    val data = DataSources.asDataSource(ByteBuffer.wrap(bytes))
                    readNestedApkPreview(data, includeSigners, checkActive)
                }
                findingBase && scratchDirectory != null && candidate.size < scratchDirectory.usableSpace / 2 -> {
                    val temporary = File.createTempFile("package-details-", ".apk", scratchDirectory)
                    try {
                        archive.copy(candidate, temporary, checkActive)
                        RandomAccessFile(temporary, "r").use {
                            readNestedApkPreview(DataSources.asDataSource(it), includeSigners, checkActive)
                        }
                    } finally {
                        temporary.delete()
                    }
                }
                else -> null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (preview != null) {
            parts += preview
            if (preview.splitName == null && base == null) base = preview
        }
    }
    val allPartsRead = parts.size == candidates.size
    val basePart = base ?: return parts.firstOrNull()?.identity?.takeIf { allPartsRead }
        ?.copy(requiresAdditionalApks = true)
    val samePackage = parts.filter {
        it.identity.packageName == basePart.identity.packageName && it.identity.versionCode == basePart.identity.versionCode
    }
    return basePart.identity.copy(requiresAdditionalApks = allPartsRead && missingRequiredSplits(basePart, samePackage))
}

private fun missingRequiredSplits(base: ApkManifestPreview, parts: List<ApkManifestPreview>): Boolean {
    val types = parts.flatMapTo(mutableSetOf(), ApkManifestPreview::splitTypes)
    val features = parts.filter { it.featureSplit }.mapNotNullTo(mutableSetOf(), ApkManifestPreview::splitName)
    return (base.splitRequired && parts.size <= 1) || parts.any { part ->
        !types.containsAll(part.requiredSplitTypes) || !features.containsAll(part.dependencies) ||
            (part.configForSplit != null && part.configForSplit !in features)
    }
}

/** Reads only the ZIP directory and manifest. The caller must still verify a private snapshot. */
internal fun readSeekableApkPreview(apk: DataSource, checkActive: () -> Unit): DevicePackagePreview? {
    val manifest = readNestedApkPreview(apk, includeSigners = false, checkActive) ?: return null
    return manifest.identity.copy(
        requiresAdditionalApks = manifest.splitName != null || missingRequiredSplits(manifest, listOf(manifest)),
    )
}

private fun readNestedApkPreview(apk: DataSource, includeSigners: Boolean, checkActive: () -> Unit): ApkManifestPreview? {
    val zip = ApkUtils.findZipSections(apk)
    if (zip.zipCentralDirectorySizeBytes > MAX_DIRECTORY_BYTES || zip.zipCentralDirectoryRecordCount > MAX_IDENTITY_APK_ENTRIES) {
        return null
    }
    val manifest = ZipUtils.parseZipCentralDirectory(apk, zip).singleOrNull { it.name.equals(APK_MANIFEST, ignoreCase = true) }
        ?.takeIf { it.name == APK_MANIFEST && it.uncompressedSize in 1..MANIFEST_BYTES.toLong() } ?: return null
    checkActive()
    val bytes = LocalFileRecord.getUncompressedData(apk, manifest, zip.zipCentralDirectoryOffset)
    if (CRC32().apply { update(bytes) }.value != manifest.crc32) return null
    val preview = readApkManifestPreview(bytes, checkActive) ?: return null
    if (!includeSigners || preview.splitName != null) return preview
    return preview.copy(identity = preview.identity.withSignerFingerprints { readSignerFingerprints(apk, checkActive) })
}

private inline fun DevicePackagePreview.withSignerFingerprints(read: () -> List<String>): DevicePackagePreview = try {
    copy(signerFingerprints = read())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    this
}

/** Reads declared certificates for display. Actions use the full signature verification in PackageInspector. */
private fun readSignerFingerprints(apk: DataSource, checkActive: () -> Unit): List<String> {
    checkActive()
    val sdk = Build.VERSION.SDK_INT
    fun verifiedV1Fingerprints(): List<String> {
        if (apk.size() > MAX_IDENTITY_SCAN_BYTES) return emptyList()
        val verified = ApkVerifier.Builder(apk).setMinCheckedPlatformVersion(sdk)
            .setMaxCheckedPlatformVersion(sdk).build().verify()
        return if (verified.isVerified) verified.signerCertificates.map { sha256(it.encoded).hex() }.distinct().sorted()
        else emptyList()
    }
    // Before Nougat the platform uses v1 signatures even if the APK also has a
    // newer signing block. Avoid a full hash of large packages during discovery.
    if (sdk < 24) return verifiedV1Fingerprints()
    val block = try {
        ApkUtils.findApkSigningBlock(apk).contents
    } catch (_: ApkSigningBlockNotFoundException) {
        return verifiedV1Fingerprints()
    }
    if (block.size() !in 32..MAX_SIGNATURE_BYTES) return emptyList()
    val data = block.getByteBuffer(8, (block.size() - 32).toInt()).order(ByteOrder.LITTLE_ENDIAN)
    val schemes = mutableMapOf<Int, ByteBuffer>()
    while (data.hasRemaining()) {
        checkActive()
        val length = data.long
        require(length in 4..data.remaining().toLong())
        val end = data.position() + length.toInt()
        val id = data.int
        if (id == APK_SIGNATURE_V2 || id == APK_SIGNATURE_V3 || id == APK_SIGNATURE_V31) {
            val value = data.slice().order(ByteOrder.LITTLE_ENDIAN)
            value.limit(end - data.position())
            require(schemes.put(id, value) == null)
        }
        data.position(end)
    }
    for (id in listOf(APK_SIGNATURE_V31, APK_SIGNATURE_V3, APK_SIGNATURE_V2)) {
        if ((id == APK_SIGNATURE_V31 && sdk < 33) || (id == APK_SIGNATURE_V3 && sdk < 28) || sdk < 24) continue
        val signers = schemes[id]?.readLengthPrefixed() ?: continue
        val fingerprints = buildList {
            while (signers.hasRemaining()) {
                checkActive()
                val signer = signers.readLengthPrefixed()
                val signedData = signer.readLengthPrefixed()
                if (id != APK_SIGNATURE_V2 && sdk !in signer.int..signer.int) continue
                signedData.readLengthPrefixed() // APK content digests
                val certificate = signedData.readLengthPrefixed().readLengthPrefixed()
                require(certificate.hasRemaining())
                val bytes = ByteArray(certificate.remaining()).also(certificate::get)
                add(sha256(bytes).hex())
            }
        }
        if (fingerprints.isNotEmpty()) return fingerprints.distinct().sorted()
    }
    return emptyList()
}

private fun ByteBuffer.readLengthPrefixed(): ByteBuffer {
    val length = int
    require(length in 0..remaining())
    val child = slice().order(ByteOrder.LITTLE_ENDIAN)
    child.limit(length)
    position(position() + length)
    return child
}

private const val APK_SIGNATURE_V2 = 0x7109871a
private const val APK_SIGNATURE_V3 = 0xf05368c0.toInt()
private const val APK_SIGNATURE_V31 = 0x1b93ad61
