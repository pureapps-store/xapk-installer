# PureApps Installer

Install an APK or XAPK you've downloaded on Android 5.1 (API 22) or later, including Android-based Fire OS 5 and later. PureApps Installer shows which app the file contains, lets you review the version and source, then opens Android’s own installation prompt. The installer works offline and keeps your original files.

<p>
  <img src="release/store-listing/screenshots/phone/00-welcome.png" width="210" alt="Welcome screen with Choose a file and Browse a folder actions">
  <img src="release/store-listing/screenshots/phone/02-package-review.png" width="210" alt="Package review showing the Pocket Notes app, its version and source file">
  <img src="release/store-listing/screenshots/phone/04-installation-result.png" width="210" alt="Successful installation with actions to open Pocket Notes or finish">
</p>

*Welcome, package review and a completed installation on an Android 16 emulator. Pocket Notes is a test app.* [Phone screenshots](release/store-listing/screenshots/phone/) · [Tablet screenshots](release/store-listing/screenshots/tablet/)

## Install an app file

1. Open PureApps Installer and tap **Choose a file**. Pick a package from a source you trust. To find an app in a folder, tap **Browse a folder** and select its location.
2. Check the app name, version and source on the review screen. If Android asks you to allow installation, use the settings button, review the permission and return to PureApps Installer.
3. Continue from the review screen, then tap **Install** or **Update** in Android’s prompt. PureApps Installer shows the result and, if installation fails, explains what you can try next.

For a split release supplied as separate APKs, touch and hold the base APK in Android’s file picker, select its matching parts from the same release, and open them together. For step-by-step guidance in English or Arabic, open **Settings** and tap **Help**.

## Supported packages

| What you have | How to use it |
| --- | --- |
| APK | Choose the signed APK directly. |
| XAPK, APKS or APKM | Choose the archive. PureApps Installer can install a compatible, unencrypted set containing one app and its matching parts. |
| XAPK with OBB expansion files | You can choose to install just the app. The expansion files still need to come from the publisher, and the app may need them to run. |
| Android App Bundle (AAB) | Ask the publisher for a signed APK or a compatible split package for your device. |

Android checks device compatibility, update signatures and device policy before it installs an app. A cloud file provider may use the network to retrieve a file you select. [Package compatibility](docs/COMPATIBILITY.md)

## Build and install PureApps Installer

The current source is version **1.6.0**. You can build a development APK with JDK 17 and the Android SDK command-line tools. Set `ANDROID_HOME` to your SDK directory and put its `cmdline-tools/latest/bin` and `platform-tools` directories on your `PATH`.

```sh
git clone https://github.com/pureapps-store/xapk-installer.git
cd xapk-installer
sdkmanager 'platforms;android-37.0' 'build-tools;36.0.0' 'platform-tools'
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Start an emulator or connect a phone and authorize USB debugging. Then install the APK.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Launch **PureApps Installer (Dev)**. The development build uses the Android debug key. The minified internal QA build is available through `./gradlew :app:assembleQa`. Production distribution requires an owner-signed build. [Release handoff](docs/RELEASE_HANDOFF.md)

The direct-download APK offers file access on the welcome screen. After you grant access, PureApps Installer scans shared storage for APKs and XAPKs each time you open or return to the app. The results appear in **Apps**. You can also choose files manually. Use `./gradlew :app:assembleDirect` with the owner signing configuration for the direct-download APK. The Google Play release uses the system file picker.

In **Apps**, **Install** starts installation and **Uninstall** opens Android’s removal prompt for a matching installed app. Tap the file itself to review its package details. All builds use Android’s limited package visibility to recognize launcher apps and other installed packages visible to PureApps Installer.

## Optional usage analytics

Release builds offer opt-in usage analytics for app opens, screen visits and installation outcomes. The release sends consented events to the shared `pureapps.com` Plausible dashboard with `xapk-installer-app=true`. Users can change their choice in Settings. Direct-download, Debug and QA builds need a separate test destination to offer analytics. The in-app Terms of Service needs an Internet connection. [Event catalog and dashboard setup](docs/ANALYTICS.md)

## Run the checks

```sh
./gradlew :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug
# With an emulator or test device connected
./gradlew :app:connectedDebugAndroidTest :core:connectedDebugAndroidTest
```

For the 1.5.2 candidate, all 26 JVM tests passed, and 34 instrumentation tests passed on each of the Android 7 and Android 16 emulators. The Android 16 QA run also installed and updated a signed synthetic XAPK through native confirmation. Physical-device qualification remains open. [Test report](docs/TEST_REPORT.md) · [Architecture](docs/ARCHITECTURE.md)

## License and credits

PureApps Installer is a GPL-3.0-only derivative of Universal Installer v2.0.2 by Nguyen Quang Minh and contributors. It uses Ackpine for Android installation sessions and split APK handling. [License](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) 
