package app.pwhs.universalinstaller.presentation.product

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream

private const val HISTORY_ICON_PIXELS = 48
private const val MAX_HISTORY_ICON_LENGTH = 16 * 1024

internal fun encodeHistoryIcon(icon: ImageBitmap?): String? {
    if (icon == null) return null
    return runCatching {
        val bitmap = icon.asAndroidBitmap().scale(HISTORY_ICON_PIXELS, HISTORY_ICON_PIXELS)
        val output = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) return null
        Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP).takeIf { it.length <= MAX_HISTORY_ICON_LENGTH }
    }.getOrNull()
}

internal fun loadHistoryIcon(context: Context, iconPng: String?, packageName: String?): ImageBitmap? {
    if (iconPng != null && iconPng.length <= MAX_HISTORY_ICON_LENGTH) {
        decodeHistoryIcon(iconPng)?.let { return it }
    }
    return packageName?.let {
        runCatching {
            context.packageManager.getApplicationIcon(it).toBitmap(HISTORY_ICON_PIXELS, HISTORY_ICON_PIXELS).asImageBitmap()
        }.getOrNull()
    }
}

private fun decodeHistoryIcon(iconPng: String): ImageBitmap? = runCatching {
    val bytes = Base64.decode(iconPng, Base64.NO_WRAP)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..HISTORY_ICON_PIXELS || bounds.outHeight !in 1..HISTORY_ICON_PIXELS) return null
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()
