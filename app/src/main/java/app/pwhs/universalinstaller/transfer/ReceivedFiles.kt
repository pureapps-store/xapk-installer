package app.pwhs.universalinstaller.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import app.pwhs.core.install.packageFileFormat
import app.pwhs.universalinstaller.state.packageMimeType
import java.io.File
import java.io.OutputStream

/** Only expose a completed download after size and SHA-256 have been checked. */
internal fun saveReceived(context: Context, offer: Offer, write: (OutputStream) -> Unit): Uri {
    require(validOffer(offer.name, offer.size))
    if (Build.VERSION.SDK_INT < 29) {
        val folder = File(context.filesDir, "received").apply { mkdirs() }
        // Legacy Android lacks pending Downloads. Retain only the latest private transfer.
        folder.listFiles()?.filter { it.name.endsWith(".part") && it.lastModified() < System.currentTimeMillis() - 86_400_000L }
            ?.forEach { it.delete() }
        val temp = File.createTempFile("incoming", ".part", folder)
        try {
            temp.outputStream().use(write)
            val file = File(folder, "${java.util.UUID.randomUUID()}/${offer.name}")
            check(file.parentFile!!.mkdirs() && temp.renameTo(file))
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.received", file)
            folder.listFiles()?.filter { it.isDirectory && it != file.parentFile }?.forEach { it.deleteRecursively() }
            rememberDownload(context, uri)
            return uri
        } finally {
            temp.delete()
        }
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, offer.name)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/PureApps")
        val format = requireNotNull(packageFileFormat(offer.name))
        put(MediaStore.MediaColumns.MIME_TYPE, if (format == "APK+") "application/octet-stream" else packageMimeType(format))
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
    var published = false
    try {
        checkNotNull(resolver.openOutputStream(uri)).use(write)
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) == 1)
        published = true
        rememberDownload(context, uri)
        return uri
    } finally {
        if (!published) resolver.delete(uri, null, null)
    }
}

private fun rememberDownload(context: Context, uri: Uri) {
    val prefs = context.getSharedPreferences("tv-downloads", Context.MODE_PRIVATE)
    val recent = prefs.getString("recent", null).orEmpty().lines().filter { it.isNotEmpty() }
    val limit = if (Build.VERSION.SDK_INT >= 29) 100 else 1
    prefs.edit().putString("recent", (listOf(uri.toString()) + recent).distinct().take(limit).joinToString("\n")).apply()
}

internal fun receivedUris(context: Context): Set<String> =
    context.getSharedPreferences("tv-downloads", Context.MODE_PRIVATE)
        .getString("recent", null).orEmpty().lines().filter(String::isNotEmpty).toSet()
