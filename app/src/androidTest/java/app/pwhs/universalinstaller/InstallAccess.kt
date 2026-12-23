package app.pwhs.universalinstaller

import android.content.Context
import android.os.Build
import android.provider.Settings

/** Query the device without changing its install permission for a test. */
@Suppress("DEPRECATION")
internal fun Context.hasInstallAccessForTest(): Boolean =
    if (Build.VERSION.SDK_INT >= 26) packageManager.canRequestPackageInstalls()
    else Settings.Secure.getInt(contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 1) != 0
