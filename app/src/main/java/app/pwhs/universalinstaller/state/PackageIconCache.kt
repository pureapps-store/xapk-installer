package app.pwhs.universalinstaller.state

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.pwhs.universalinstaller.presentation.product.ProductFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/** Disposable, bounded icon cache keyed by file or installed-package revision. */
internal class PackageIconCache(
    private val directory: File,
    private val maxPixels: Int = 64,
    private val maxEntries: Int = 512,
) {
    private val maxIconBytes = maxPixels * maxPixels * 4 + 8_192
    private var entryCount: Int? = null
    fun load(row: ProductFile, readIcon: () -> ImageBitmap?): ImageBitmap? {
        val size = row.sizeBytes ?: return readIcon()
        val modified = row.modifiedAtMillis ?: return readIcon()
        return loadRevision("${row.id}\n$size\n$modified", readIcon)
    }

    fun loadInstalled(row: ProductFile, sourceDir: String?, configuration: String, readIcon: () -> ImageBitmap?): ImageBitmap? {
        val first = row.addedAtMillis ?: return readIcon()
        val modified = row.modifiedAtMillis ?: return readIcon()
        val version = row.versionCode ?: return readIcon()
        if (sourceDir.isNullOrBlank()) return readIcon()
        return loadRevision("${row.id}\n$first\n$modified\n$version\n$sourceDir\n$configuration", readIcon, cacheMissing = false)
    }

    private fun loadRevision(revision: String, readIcon: () -> ImageBitmap?, cacheMissing: Boolean = true): ImageBitmap? {
        val key = MessageDigest.getInstance("SHA-256").digest(revision.toByteArray()).toHexString()
        val file = File(directory, "$key.icon")
        val bytes = runCatching {
            if (file.isFile && file.length() <= maxIconBytes) file.readBytes() else null
        }.getOrNull()
        if (bytes != null) {
            // An empty entry records a completed extraction with no usable icon.
            if (bytes.isEmpty() && cacheMissing) return null
            val icon = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth !in 1..maxPixels || bounds.outHeight !in 1..maxPixels) null
                else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
            if (icon != null) return icon
        }
        val icon = readIcon()
        val encoded = if (icon == null) {
            if (cacheMissing) ByteArray(0) else null
        } else runCatching {
            ByteArrayOutputStream().use { stream ->
                if (icon.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream)) stream.toByteArray()
                else null
            }
        }.getOrNull()
        if (encoded != null && encoded.size <= maxIconBytes) {
            runCatching { store(file, encoded) }
        }
        return icon
    }

    @Synchronized
    private fun store(file: File, bytes: ByteArray) {
        if (!directory.isDirectory && !directory.mkdirs()) return
        if (entryCount == null) {
            entryCount = directory.listFiles { entry -> entry.name.endsWith(".icon") }?.size ?: 0
            // Interrupted writes are disposable and never used as icons.
            directory.listFiles { entry ->
                entry.name.endsWith(".part") && entry.lastModified() < System.currentTimeMillis() - 86_400_000L
            }?.forEach(File::delete)
        }
        val existed = file.isFile
        val temporary = File.createTempFile("icon-", ".part", directory)
        try {
            temporary.writeBytes(bytes)
            if (!temporary.renameTo(file)) return
        } finally {
            temporary.delete()
        }
        if (!existed) entryCount = (entryCount ?: 0) + 1
        if ((entryCount ?: 0) > maxEntries) {
            val entries = directory.listFiles { entry -> entry.name.endsWith(".icon") }.orEmpty()
            val removed = entries.sortedBy(File::lastModified).take((entries.size - (maxEntries * 3 / 4)).coerceAtLeast(0))
                .count(File::delete)
            entryCount = entries.size - removed
        }
    }

}
