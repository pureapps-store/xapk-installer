package app.pwhs.core.install

import android.content.Context
import android.content.res.Configuration

/** Fire TV devices may report a normal UI mode even though they use a remote. */
fun Context.isTelevisionDevice(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature("amazon.hardware.fire_tv")
