package app.pwhs.core.install

import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

private const val MAX_IDENTITY_SCAN_BYTES = 16 * MIB
private const val MAX_IDENTITY_APK_ENTRIES = 32_768
private const val MAX_IDENTITY_BUNDLE_ENTRIES = 512

/** A bounded hint for the Files list. Installation and removal re-inspect the selected file. */
fun readDevicePackageName(file: File, checkActive: () -> Unit): String? = try {
    val bundle = file.extension.equals("xapk", ignoreCase = true)
    PackageArchive.open(file, if (bundle) MAX_IDENTITY_BUNDLE_ENTRIES else MAX_IDENTITY_APK_ENTRIES, checkActive).use { archive ->
        if (!bundle) {
            archive.entries.firstOrNull { it.name == APK_MANIFEST && !it.isDirectory }
                ?.let { readBaseApkPackageName(archive.read(it, MANIFEST_BYTES)) }
        } else {
            readBundlePackageName(archive, checkActive)
        }
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

private fun readBundlePackageName(archive: PackageArchive, checkActive: () -> Unit): String? {
    val candidates = archive.entries.filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
    if (candidates.size !in 1..MAX_SELECTED_APKS) return null
    val ordered = candidates.sortedBy { entry ->
        val name = entry.name.substringAfterLast('/').lowercase()
        when {
            name == "base.apk" -> 0
            name.startsWith("config.") || name.startsWith("split") -> 2
            else -> 1
        }
    }
    var bytesLeft = MAX_IDENTITY_SCAN_BYTES
    val buffer = ByteArray(16 * 1024)
    for (candidate in ordered) {
        checkActive()
        ZipInputStream(archive.openEntry(candidate)).use { apk ->
            repeat(MAX_IDENTITY_APK_ENTRIES) {
                checkActive()
                val entry = apk.nextEntry ?: return@use
                val manifest = if (entry.name == APK_MANIFEST && !entry.isDirectory) ByteArrayOutputStream() else null
                while (true) {
                    checkActive()
                    if (bytesLeft <= 0) return null
                    val count = apk.read(buffer, 0, minOf(buffer.size.toLong(), bytesLeft).toInt())
                    if (count < 0) break
                    bytesLeft -= count
                    if (manifest != null) {
                        if (manifest.size() + count > MANIFEST_BYTES) reject(PackageProblem.TOO_LARGE)
                        manifest.write(buffer, 0, count)
                    }
                }
                if (manifest != null) {
                    readBaseApkPackageName(manifest.toByteArray())?.let { return it }
                    return@use
                }
            }
        }
    }
    return null
}
