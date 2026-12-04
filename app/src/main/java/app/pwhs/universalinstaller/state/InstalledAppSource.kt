package app.pwhs.universalinstaller.state

import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import app.pwhs.core.install.PackageFormat
import app.pwhs.core.install.packageFileFormat
import app.pwhs.universalinstaller.presentation.product.AppInstallSource

@Suppress("DEPRECATION")
internal fun PackageManager.readInstallSource(
    packageName: String, installerApp: String, systemApp: Boolean, recordedSource: () -> AppInstallSource?,
): AppInstallSource = runCatching {
    val reported = if (Build.VERSION.SDK_INT >= 30) {
        val source = getInstallSourceInfo(packageName)
        val initiatingApp = source.initiatingPackageName
        val installer = source.installingPackageName ?: initiatingApp
        val packageSource = if (Build.VERSION.SDK_INT >= 33) source.packageSource else null
        val installingSource = classifyInstallSource(installer, packageSource, installerApp, systemApp, initiatingApp)
        if (installingSource == AppInstallSource.Unknown && initiatingApp != installer && initiatingApp != null) {
            classifyInstallSource(initiatingApp, packageSource, installerApp, systemApp)
        } else installingSource
    } else {
        classifyInstallSource(getInstallerPackageName(packageName), null, installerApp, systemApp)
    }
    if (reported == AppInstallSource.PureApps) {
        recordedSource()?.takeUnless { it == AppInstallSource.PackageFile } ?: reported
    } else reported
}.getOrElse { classifyInstallSource(null, null, installerApp, systemApp) }

internal fun classifyInstallSource(
    installer: String?, packageSource: Int?, installerApp: String, systemApp: Boolean, initiatingApp: String? = null,
): AppInstallSource = when {
    installer == "com.android.vending" -> AppInstallSource.GooglePlay
    installer == installerApp || initiatingApp == installerApp -> AppInstallSource.PureApps
    packageSource == PackageInstaller.PACKAGE_SOURCE_STORE -> AppInstallSource.OtherStore
    packageSource == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
        packageSource == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE -> AppInstallSource.PackageFile
    installer == "com.android.packageinstaller" || installer == "com.google.android.packageinstaller" -> AppInstallSource.PackageFile
    systemApp -> AppInstallSource.System
    else -> AppInstallSource.Unknown
}

internal fun PackageFormat.toFileInstallSource(fileName: String): AppInstallSource = when (this) {
    PackageFormat.APK -> AppInstallSource.Apk
    PackageFormat.XAPK -> AppInstallSource.Xapk
    PackageFormat.APKM -> AppInstallSource.Apkm
    PackageFormat.APKS -> if (packageFileFormat(fileName) == "APK+") AppInstallSource.ApkPlus else AppInstallSource.Apks
    PackageFormat.APK_SET -> AppInstallSource.ApkSet
}

internal fun Operation.recordedFileInstallSource(): AppInstallSource? =
    fileInstallSource ?: when (fileName?.let(::packageFileFormat)) {
        "APK" -> AppInstallSource.Apk.takeIf { selectedSplits.size == 1 }
        "XAPK" -> AppInstallSource.Xapk
        "APKM" -> AppInstallSource.Apkm
        "APKS" -> AppInstallSource.Apks
        "APK+" -> AppInstallSource.ApkPlus
        else -> null
    }

internal fun JournalState.recordedFileInstallSource(packageName: String, lastUpdatedAt: Long): AppInstallSource? =
    completedInstall(packageName, lastUpdatedAt)?.operation?.recordedFileInstallSource()
