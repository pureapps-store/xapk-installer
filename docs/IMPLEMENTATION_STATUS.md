# PureApps Installer implementation status and resumption handoff

## Phone and TV QA test APK · 23 December 2026

Built from c8c56a76 with `./gradlew --offline :app:assembleQa :app:testDebugUnitTest :core:testDebugUnitTest` and the isolated Gradle output directory. All 56 app and 32 core tests passed. The merged manifest allowlist, AAPT phone and Leanback entries, APK v1/v2 signature, zipalign and archive integrity checks passed. Exported `../output/PureApps-1.3.6-Phone-TV-Test.apk`, SHA-256 `829c73c0503b28325c68b90357a3585893f6ea105581b8fdb924883b21ca42f5`. This QA build uses the test signer and `com.pureapps.xapkinstaller.qa`, API 22+, build 136. Production update checks are disabled. Physical phone and TV tests remain pending.

## Mobile and TV engineering audit · 23 December 2026

**Hold distribution.** See [audit results](INSTALLER_AUDIT.md) and [baseline issues](INSTALLER_AUDIT_BASELINE.md). The initial worktree based on 0a76cb7 already contained uncommitted compatibility and TV changes. A separate local snapshot retained that state. No identity, signing, publication or remote changes were made.

Changes cover pre-Android 10 receipt retention, DNS-SD discovery, intent compatibility, legacy legal navigation, list position, text input, TV focus and Back, memory use, manifest checks and regression coverage. Local evidence is in the sibling workspace's `.android-dev/installer-audit` directory. It includes the original status and source snapshot, emulator logs, timings, UI observations, scanner output and the pre-edit mobile and TV runs. Reproduction uses the project development environment and isolated Gradle output.

- `./gradlew --offline :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleQa :core:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug` passed. The actual runs used five workers, a temporary project cache and the local isolated-build init script. The final test rebuild, JVM tests and both lint tasks passed. Unit results were 54 app and 32 core, with zero failures. Lint produced 60 app warnings and one core warning. See `verified-build.log` and `resume-verify.log`.
- `python3 scripts/test_product_manifest.py` passed. `python3 scripts/check-product-manifest.py MANIFEST --package ID --device-access --analytics MODE` passed for all four merged manifests, with analytics on only in release. AAPT checked package, SDK and launcher metadata. `apksigner verify --verbose` verified the QA test key signature.
- ADB installed QA, debug and test packages on disposable emulators. Mobile instrumentation used `adb -s SERIAL shell am instrument -w -e notClass app.pwhs.universalinstaller.ProductTvTest com.pureapps.xapkinstaller.debug.test/androidx.test.runner.AndroidJUnitRunner`. TV used the corresponding class filter for ProductTvTest, TransferTlsTest, ProductUpdateDialogTest, ReceivedFilesTest and LegacyNavigationTest. The phone-width API 25, 27 and 28 runs reported 221 checks without failures. API 30 and 36 mobile reported 220. The two dedicated TV runs reported 76 each. API 22 ran selected checks. Some checks have access or device assumptions. Use the matrix and per-run logs rather than summing overlapping runs.
- Core used `adb -s SERIAL shell am instrument -w -e bundleMiB 32 app.pwhs.core.test/androidx.test.runner.AndroidJUnitRunner`. The 280 MiB transfer stress used `-e transferMiB 280 -e class app.pwhs.universalinstaller.TransferTlsTest#acceptedTransferPublishesTheVerifiedBytesAfterConsent` with the app runner. Both API 25 and TV 36 verified all bytes. These were local TLS sessions. See `large-25.log`, `large-36.log`, `mobile-flow`, `tv-flow` and `matrix.sh` in the audit evidence.
- `gitleaks dir --redact --ignore-gitleaks-allow .` and `gitleaks git --log-opts="--all" --redact --ignore-gitleaks-allow .` checked current files and history. Nine historical matches were classified as fixtures or prose. The final tree had one additional documentation-only match on two adjacent test class names in the report. `semgrep scan --metrics off --disable-version-check --config p/kotlin --config p/java --config p/security-audit --config scripts/semgrep-android.yml .` used the source snapshot and a local copy of the project ruleset. See the report for all nine review findings. Promptfoo version checked, no AI integration to evaluate. OSV returned no matches for the 115 release coordinates checked.
- Normal `:app:validateReleaseConfiguration` failed on owner metadata and signing access. A diagnostic unsigned run of `:app:assembleDirect :app:assembleRelease :app:bundleRelease :app:lintVitalRelease` explicitly excluded that task for local compilation only. It succeeded and is unsuitable for publication. Keep validation enabled for any distributable build. See `normal-publish-check.log` and `unsigned-only.log`.
- Remaining work includes fixing the live artifact URL and SDK metadata, providing verified release configuration, real low-end and Fire TV testing, adaptive layout follow-up, performance traces, two-device transfer, low-storage and network-loss recovery. No signed build was produced.

## Settings privacy link · 16 December 2026

The phone-test artifact is `../output/PureApps-APK-Installer-1.3.5-settings-test.apk`. Android 16 installed it over the prior build and showed App data on this device and Terms of service in Settings. APK label, signature, permissions, integrity, and alignment checks passed.

Settings omits the Privacy policy link. The App data on this device popup remains available. Debug Kotlin compilation and Android lint passed.

## App name · 16 December 2026

The phone-test build is `../output/PureApps-APK-Installer-1.3.5-test.apk`. Its launcher label is exactly PureApps APK Installer. APK integrity, alignment, signing, and permission parity checks passed. Android 16 installed it over the previous 1.3.5 test APK and opened Home.

The launcher and in-app text now use PureApps APK Installer, including the startup screen, Settings, and English and Arabic dialogs. The Android package ID is unchanged. App unit tests, Android test compilation, and lint passed.

## Installer icon phone-test APK · 16 December 2026

`../output/PureApps-Installer-1.3.5-new-icon-test.apk` adds the approved arrow-and-tray mark to the existing green tile on the launcher icon, static startup screen, and in-app mark. The adaptive, legacy, and in-app vectors share the same tile paths. The APK retains the test package and signer. The Debug build, signature, permission parity, alignment, and in-place installation and launch on Android 16 passed.

## Privacy policy label · 16 December 2026

The phone-test APK `../output/PureApps-Installer-1.3.5-privacy-test.apk` includes the new App data on this device popup and Privacy policy label. Android 16 installed it over the previous 1.3.5 test build and displayed the label and all three popup sections. APK identity, version, signature, permission parity, integrity and alignment passed.

Settings uses Privacy policy for the existing privacy link in English and Arabic. Debug Kotlin compilation and Android lint passed.

## App data popup · 16 December 2026

Settings presents local storage, file access, and Android’s Clear storage action in three short sections in English and Arabic. The dialog distinguishes clearing the saved scan list from resetting settings and installation history. App unit tests and Android lint passed.

## Green Installed badge and deferred APK review · 16 December 2026

The phone-test artifact is `../output/PureApps-Installer-1.3.5-install-flow-test.apk`. Android 16 installed it over the prior 1.3.5 test APK and opened Home. Package ID, version, signing certificate, permissions, archive integrity, and alignment were verified.

Installed uses the approved green background and dark green text. Uninstalled APKs opened inside PureApps Installer initially show Install and start package inspection after the tap. A standard APK shows Reading during inspection. Bundles show Unpacking when extraction is needed. External handoffs retain their existing preview behavior.

App unit tests, lint, and four focused Android 16 tests passed for the badge, APK and XAPK inspection timing, progress labels, and duplicate taps.

## Updated 1.3.5 phone-test APK · 16 December 2026

`../output/PureApps-Installer-1.3.5-updated-test.apk` includes the approved update popup, the shorter rating popup, single-line app names on App details, Installed badges and installed XAPK icons, the static startup screen, and full-card press feedback in the Delete file dropdown. It retains test package `com.pureapps.installer.updateqa`, version code 135, the existing test signer, and the bundled update feed. The Debug build, archive integrity, 16 KB alignment, signature and permission parity passed. On Android 16 it installed over the previous 1.3.5 test APK and opened Home and the revised rating popup.

## Full-card press feedback for the Delete file dropdown · 16 December 2026

The pressed tint now covers the rounded dropdown surface, including its top and bottom padding. The whole card opens the same confirmation. The shared Clear history dropdown uses the same press treatment.

`./gradlew --offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest` passed. Two focused Android 16 tests verified the tint at both edges of the Delete file dropdown and confirmed that the delete confirmation still opens.

## Static startup screen · 16 December 2026

The complete PureApps logo and app name display without motion while the first screen loads. The app shows the prepared screen once its first layout settles.

`./gradlew --offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest` passed. Three focused Android 16 tests passed for the static logo, first and returning Home, and activity recreation. The Home test's font-size expectation was aligned with the existing 16 sp section headings.

## Installed XAPK icons in Library · 16 December 2026

The APKs tab and its wide-screen preview use the installed app icon for an XAPK that matches the installed version. Other XAPK rows use the package icon. This reuses the installed icon already available in the library data.

`./gradlew --offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest` passed. Three focused Android 16 tests verified the icon change when the installed version matches, the fallback after uninstall, and the Installed and Old version badges.

## Installed badge for Library archives · 16 December 2026

The APKs tab shows an Installed badge on the right when an available archive matches the app version installed on the device. It uses the existing version badge layout. Older and newer builds keep their respective badges.

`./gradlew --offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest` passed. Four focused Library tests passed on Android 16, including APK, XAPK and APKM matches at 320 dp, older and newer files, and the existing row actions.

## Single-line app names in App details · 16 December 2026

The title stays on one line and opens the full app name when the title is shortened. In Technical details, a long app name gets a full-width line under its label, following the certificate layout. Short names can still fit beside the label.

`./gradlew --offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest` passed. Six focused App details tests passed on Android 16, including the narrow-width app-name regression.

## Rating dialog copy · 16 December 2026

The rating dialog omits “Continue to Google Play to leave your rating” in English and Arabic. The Submit feedback action still opens the Google Play listing. `./gradlew --offline :app:testDebugUnitTest :app:lintDebug` passed.

## Styled update actions phone-test APK · 16 December 2026

`../output/PureApps-Installer-1.3.4-update-buttons-test.apk` retains test package `com.pureapps.installer.updateqa` and build 134. The required update dialog uses the approved design with a green-tinted Contact support button and a neutral outlined Exit button. Android 16 verification confirmed the side-by-side layout at normal and 320 dp widths. Both dialog tests, app and core unit tests, lint, APK signature and 16 KB alignment passed.

`../output/PureApps-Installer-1.3.5-update-buttons-test.apk` includes the same design with build 135 and the same test package and signer. It installed over 1.3.4 on Android 16 and opened Home with the bundled 1.3.5 feed. A simulated required build 136 on the emulator showed the redesigned popup. APK signature and 16 KB alignment checks passed.

## Required update dialog phone-test APK · 16 December 2026

`../output/PureApps-Installer-1.3.4-update-popup-test.apk` retains test package `com.pureapps.installer.updateqa` and build 134. The required dialog displays the approved message in place of release metadata, omits Check again, and places Contact support and Exit side by side. Suggested updates still display the version and size. Android 16 verification of the APK confirmed the copy and button layout, and Android Back left the dialog open. APK integrity, 16 KB alignment, signature and permission parity passed.

## Phone-test APKs for the version gate · 16 December 2026

The first release defaults to version 1.3.5 with Android build code 135. The two local phone-test APKs are `../output/PureApps-Installer-1.3.4-update-test.apk` (build 134) and `../output/PureApps-Installer-1.3.5-update-test.apk` (build 135). They share the debug signing identity and test package `com.pureapps.installer.updateqa`. A bundled test manifest fixes the required minimum at build 135. This feed only exists in the phone-test APKs and lets the test run offline. It does not publish a Google Play update.

An Android 16 emulator showed the required dialog on 1.3.4 and kept it open when Back was pressed. Android installed 1.3.5 over 1.3.4, and opening it showed Home without the dialog. Both artifacts passed archive integrity, 16 KB alignment and signature verification. Their package IDs, versions and permission parity were checked with Android build tools.

## Website version check for direct distribution · 16 December 2026

The `direct` variant reads the [Android release manifest](https://updates.pureapps.com/android/pureapps-xapk-installer/latest.json) in the foreground and under **Settings → Check for updates**. It compares the Android `versionCode` with the website’s `build` and `minSupportedBuild`. A supported device below the minimum sees a required update dialog with Google Play, Contact support and Exit. It stays in place on Android Back or an outside tap, and the shared installer flow rejects new installation requests while the gate is active. Installed builds at or above the latest continue normally. The optional update prompt applies to builds between the minimum and the latest. A failed check retains the last valid policy. The Play release continues to use Google Play for its updates.

The public endpoint returned HTTP 200 and revalidated with HTTP 304 on 16 December. It currently serves sample values for `com.pureapps.xapkinstaller` and its example APK returns HTTP 404. The client rejects the sample identity against the default `com.pureapps.installer` and independently rejects the example digest. Production activation needs a manifest generated from the real signed release.

1. Read the application ID, version code, version name and minimum Android API from the final signed APK. Verify its existing signing identity, then compute the exact byte count and SHA-256.
2. Publish the APK to an immutable URL on `downloads.pureapps.com` and verify download, signature and a real upgrade. Verify that Google Play offers the target build to the affected users under the same application ID and compatible signing identity.
3. Publish the matching manifest atomically at the existing URL. Use the build code as `build`. Set `minSupportedBuild` to `build` to require the update for all older builds, or carry forward the approved floor to keep older supported builds usable. Raise the floor after checking the upgrade path.
4. If a release cannot be installed, publish a safe lower floor on the same latest build. Valid same-build policy corrections clear the gate on recheck. Older manifest build numbers are rejected.

Verification passed with `./gradlew --offline :app:testDebugUnitTest :core:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`. Direct and Play Kotlin compilation and the direct merged manifest passed with `./gradlew --offline :app:compileDirectKotlin :app:processDirectMainManifest :app:compileReleaseKotlin -x :app:validateReleaseConfiguration`. The six update unit tests covered comparison, manifest validation, ETag handling, caching, offline recovery and concurrent checks. Both `ProductUpdateDialogTest` cases passed on a headless Android 16 emulator. The production-signed upgrade and Google Play availability require the real release. APK transfer, unattended updates and periodic background jobs are outside this version-check integration.

## Phone-test APK with Install button stages and review reuse · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-review-cache.apk` includes the Unpacking and Reading stages inside Install and reuses a verified copy when a recent unchanged APK or XAPK is reopened. It keeps package `com.pureapps.installer.debug` and the previous test signing certificate. Build, unit tests, lint, manifest, signature, and 16 KB alignment checks passed. The exact delivered file installed as an update on the Android 16 emulator. SHA-256 is `4259ef663a5fbc9520b731dc6c4d35592421002cbdb0e9435e70ff649fd30b5c`.

## Reuse recently verified package details · 4 December 2026

Leaving App details retains up to three verified single-file reviews for the current app session. When the same readable file is reopened, PureApps checks the source's filesystem identity and timestamps, the selected split configuration, and the private snapshot before reusing it. Changed or uncacheable sources follow normal inspection. The regression test confirms that reopening an unchanged XAPK keeps the same staged copy and that changing its contents with the original length and modification time forces a fresh check.

The Debug build, app and core unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed.

## Show inspection progress inside Install · 4 December 2026

For an uninstalled package, App details shows the animated spinner and Unpacking or Reading label inside the primary Install button. The button stays in place and becomes enabled when inspection is complete. A request already in progress continues through the normal Installing stage and Android confirmation. The Debug build, app unit tests, lint, packaged manifest audit, and four Android emulator tests passed.

## Phone-test APK with App details, sharing, and Directory updates · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-app-details-directory.apk` includes faster XAPK unpacking, animated App details loading with blank pending values, the PureApps install source label, Play Store link and installed package sharing, and the Directory filter position and Android Back behavior. The Debug APK keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous test APK's signing certificate. The build, app and core unit tests, lint, packaged manifest audit, signature, and 16 KB alignment checks passed. The exact delivered APK installed as an update on the Android 16 emulator. SHA-256 is `10d69f15aab80649b859b6120af61c2736c8ddfef063f04b430fa41fe96f1b06`.

## Return to Home with Android Back at the Internal storage root · 4 December 2026

Android Back closes Directory at a storage volume root, revealing the screen that opened it. From Home's Browse directory button, that screen is Home. Back inside a nested folder follows its parent path. The file-location entry from App details keeps its existing return depth. The Debug build, unit tests, lint, packaged manifest check, and three emulator tests passed. A native Back key press also returned directly to Home on Android 16.

## Place the Directory filter after Refresh · 4 December 2026

Directory shows the filter in the header immediately after Refresh. The search field spans its row, with breadcrumbs below it. The existing filter and sort menu uses the same folder session state. The Debug build, app unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed.

## Share Play Store listings and complete installed packages · 4 December 2026

App details uses the Google Play listing for Share whenever Google Play is the reported source, including when details were opened from a matching APK. Other user-installed apps can share readable APKs even when Android does not report the install source. A split installation is bundled on demand into an APKS attachment containing the original signed base and splits. The attachment is private, tied to the current installed version, and shared by a read-only URI grant.

The Debug build, unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed. A native check opened the Android share sheet from an unknown-source split app and confirmed that the APKS attachment preserved the signed base and split files byte for byte.

## Show PureApps as the install source · 4 December 2026

App details displays PureApps under Installed from for installs attributed to this installer. Prior recorded APK and bundle formats resolve to the same label, and the journal retains their original format. Android's Google Play and other install-source labels still reflect their reported origin. The Debug build, app unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed.

## Show download metadata as it becomes available · 4 December 2026

App details leaves missing values blank and shows an animated Reading package details or Unpacking status during inspection. For a queued install, the existing button spinner shows the current stage. A stored base APK in a bundle can supply the version and minimum Android requirement before extraction. A compressed base publishes those fields as soon as it has been extracted, alongside the existing copy-first fallback for stream-only sources. Download dates and location are resolved while the package is being inspected. Full archive and signature checks still gate the handoff to Android. The Debug build, unit tests, lint, packaged manifest audit, and six Android 16 emulator tests passed. The tests verified blank pending fields, both animated status labels, and APK and stored XAPK metadata before copying or extraction. The original download was unavailable for a timing measurement.

## Unpack large XAPK downloads directly and show the current stage · 4 December 2026

A regular seekable XAPK, APKM, or APKS delivered by a content provider is read from its authorized file descriptor. PureApps extracts and verifies the APKs into private staging without first copying the outer archive. Stream-only providers retain the bounded copy path. Two workers can extract and verify independent APKs, and package discovery yields while the Android install session is being prepared. A queued bundle install displays Unpacking during extraction and Installing during the remaining verification and handoff. Android retains its standard confirmation.

The Debug build, app and core unit suites, lint, packaged manifest audit, and five Android 16 emulator tests passed. The targeted tests covered XAPK extraction without an outer archive copy, both progress labels, signature verification, and APKM snapshot integrity. In one Android Files run, a synthetic 286 MB XAPK reached the native confirmation about 1 second after the Install tap. The phone and its original download were outside this measurement.

## Show browser APK details before copying · 4 December 2026

Android Open with now reads the manifest directly from a seekable APK download before starting the private copy. Once the package identity is available, users can tap Install while preparation continues. A queued tap applies only if the verified APK has the same package ID and passes the existing compatibility, signature, and installer checks. Stream-only providers still use the staged copy. Background discovery yields to an externally opened package.

Verified with `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug`, the packaged manifest audit, and four Android 16 emulator tests. The new regression asserts version, size, and minimum SDK are reported before the staged APK exists, and verifies the completed private copy. The Android Files handoff also displayed full APK and XAPK details and opened the native share sheet for both. No phone timing was measured for the reported download.

## Fix App details for browser and Files downloads · 4 December 2026

Android's Open with flow supplies the package icon from the handed-off media type or filename, and updates it from the inspected archive. App details displays the measured file size and APK manifest version and minimum SDK. The original file stays shareable while its read grant is valid, even if installation checks fail. Staging now depends on available private storage. APK assets that PureApps passes through intact no longer trigger the bundle extraction ratio check.

Verified with `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and `scripts/check-product-manifest.py`. Android 16 emulator checks used Files to open a signed APK with a highly compressed asset and an XAPK, then confirmed real metadata, the APK and XPK icons, and Android's share sheet. The same compressed APK showed Unknown values and a size error in an older emulator build. Host regressions cover an archive beyond the former 4 GiB cap and the retained bundle extraction guard. The user's original package was unavailable for testing.

## Use the name-only search prompt on Apps · 4 December 2026

The Apps search field shows and announces Search by name. APKs and Directory use Search by name or format. The Debug build, app unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed, including search focus and APK format filtering.

## Show installed PureApps details immediately for its matching APK · 4 December 2026

APKs and Directory use the installed name, logo, and app metadata on the first App details screen when an indexed archive matches the current PureApps build. Reinstall is displayed during inspection and the existing verification still runs before Android installation. The archive keeps its own filename and folder. The Debug build, app unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed. The regression test checks the initial state before archive inspection and the verified state for both entry points.

## Reduce the Home section heading size · 4 December 2026

Storage overview and Recent downloads now use the same 20 sp semibold style as History’s day headings. The Debug build, app unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed.

## Phone-test APK with Directory and sharing fixes · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-directory-sharing.apk` includes the latest startup and Home layout changes, restored installed APK sharing, correct file locations, reinstall and uninstall feedback, the single-line Old version badge, and Directory’s header Back action. The Debug APK keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous signing certificate. The build, app and core unit tests, lint, packaged manifest audit, signature, and 16 KB alignment checks passed. The exact delivered APK installed over the previous phone-test build, passed ten Android 16 emulator tests, and cold-launched successfully. SHA-256 is `08ce3e23235cbbd8dacfe1f4a7bbd8e62981b78d403bb9d872f09d3145f6e8b4`.

## Directory header Back returns to the previous screen · 4 December 2026

The header arrow closes Directory and returns to its entry screen, including Home when opened through Browse directory. Breadcrumbs and Android Back still support folder navigation. The Debug build, app unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed.

## Keep the Old version badge on one line · 4 December 2026

APKs rows reserve the previous width when there is no badge and give the badge only the extra space it needs to fit on one line. Long filenames continue to shorten in the middle. The Debug build, app unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed, including a narrow-row regression that verifies the full Old version label is visible.

## Match the Home section heading weight to History · 4 December 2026

Storage overview and Recent downloads use the same semibold weight as History’s day headings and keep their Home heading size. The Debug build, app unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed.

## Use the recorded install source and preserve each APK’s folder · 4 December 2026

Apps associates a shared APK with an installed app only when the current installation record identifies that file. For unrecorded external installs, App details shows Android’s installed APK location. APKs keeps discovered files independently, with the filename and folder of the selected copy. Debug and QA builds, app unit tests, lint, the packaged manifest audit, and ten Android 16 emulator tests passed. A native check with duplicate APKs in Downloads and a simulated WhatsApp folder showed the installed APK in Apps and the real Downloads folder when the downloaded file was opened from APKs.

## Restore Reinstall without a spinner after dismissal · 4 December 2026

The confirmation wrapper’s separate green spinner and exit animation are hidden. When the installer reports a dismissed reinstall, the button immediately displays Reinstall without an inline spinner and is enabled after the cancellation is recorded. Debug and QA builds, app and core unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed. Native checks confirmed that tapping outside and tapping Cancel both restored the button, and that confirming a subsequent reinstall still updated the installed package.

## App details shows Uninstalling while preparing the uninstall · 4 December 2026

The disabled Uninstall button displays Uninstalling while PureApps checks the package and opens Android’s confirmation. The Debug build, app unit tests, lint, packaged manifest audit, and two Android 16 emulator tests passed. The tests confirmed that the pending button keeps its size and position.

## Lay out Home before removing the startup logo · 4 December 2026

The startup logo now covers the app while Home is placed and the next frame is prepared. Startup input and accessibility focus stay on the covered state until the app is revealed. The Debug and QA builds, app unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed. Frame comparisons after a fresh installation and on a repeat launch showed the Home header and Storage overview at their settled positions from the first visible frame. The reported overlap did not reproduce on the baseline emulator recording.

## Restore APK sharing from installed App details · 4 December 2026

App details restores Share for non-system apps outside Google Play with a readable standalone installed APK, including PureApps itself when the original download is unavailable. The Android share sheet gets a read-only grant for that installed version. Original archives still share their file, and installed-only Google Play entries share their store link. The Debug and QA builds, app unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed. Tests confirmed byte-for-byte sharing and rejection of write access and stale versions. Native checks opened the share sheet from Apps for PureApps and a second disposable APK-installed app.

## Keep the startup logo at one size · 4 December 2026

When Android supplies a branded splash, PureApps keeps that same view visible until the first app content frame is ready. The in-app logo remains available for launches without a system icon. Older Android starting windows and the in-app fallback share one logo size. The Debug and QA builds, app unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed. Frame-by-frame recordings of a fresh QA launch and a repeat cold launch showed the centered logo staying at a single size after the launcher transition until Home appeared.

## Phone-test APK with startup, installer, and History updates · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-startup-history.apk` includes the startup logos, retained APKs and reinstall flow, install-dialog dismissal and folder shortcut updates, APK filename spacing, and History and header icon changes. The Debug APK keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous signing certificate. The Debug build, app and core unit tests, lint, packaged manifest audit, APK signature, and 16 KB alignment checks passed. The exact delivered APK installed over the previous phone-test build, passed ten Android 16 emulator tests, and cold-launched successfully. SHA-256 is `c57468cf74bd035ffe26359a5cd5cc42690914e1f63f78c0954f38ad2845b028`.

## Load the Largest app logo during startup · 4 December 2026

When Home opens from the saved Apps index, startup loads the largest app’s Android icon before revealing Home. The preload uses the existing 400 ms startup limit. If the icon is still unavailable for a named app, the card reserves its space without drawing a generic logo. The Debug build, app unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed. The cached-startup regression test verified that the real icon was present when startup marked Home ready, before the foreground scan ran.

## Rate uses an outline star · 4 December 2026

Home, Settings, and the rating dialog share one outline star. The Debug build, app unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed. The Home screenshot check confirmed that the star’s center shows the header background.

## Match the four tab header icons · 4 December 2026

Home and APKs apply optical scaling in the header so their visible outlines match the height of Apps and History within the shared 20 dp slot. The Debug build, app unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed. The rendered height check measured all four actual toolbar icons within 1 dp of one another.

## History shows complete app names before their versions · 4 December 2026

History wraps the full app name and places the smaller version text immediately after it. The Debug build, app unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed. The History checks covered one-line, two-line, and longer names at a 320 dp width, as well as centering and divider placement.

## Dismissing Android’s installation confirmation restores Install · 4 December 2026

The Ackpine 0.25.4 fallback for a confirmation that stopped waiting now follows the same cancellation path as Android’s Cancel button. App details restores Install without the failure banner or retry actions. The Debug and QA builds, app and core unit tests, lint, packaged Debug manifest audit, and three Android 16 emulator tests passed. Tapping outside and pressing Cancel both restored Install on the emulator, and a later attempt installed the same fixture. The emulator reported ordinary cancellation for the outside tap, so the library’s alternate result was verified separately by a regression test.

## File location icon stays visible during installation · 4 December 2026

For a browsable file location, App details keeps the folder icon visible through preparation, Android confirmation, installation, and inline results. The shortcut is disabled while the install flow is active and works again when App details returns to its interactive state. The Debug build, app unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed.

## Older PureApps APKs use Android’s installer · 4 December 2026

Direct-download and test builds show Install for older local PureApps APKs and use Android’s standard confirmation. Same-version APKs can still use Reinstall. The Google Play build directs users to Google Play for its own updates. The Debug and QA builds, app unit tests, lint, packaged Debug manifest audit, and four Android 16 emulator tests passed. A native test opened version 10 from version 11. Android displayed Update, then reported `INSTALL_FAILED_VERSION_DOWNGRADE` after confirmation and kept version 11. PureApps returned to the Install button.

## Keep the original installer in APKs · 4 December 2026

An available APK stays in APKs after installation, with its original filename and file date. Its app still appears in Apps, and opening the matching archive offers Reinstall. The Debug and QA builds, app unit tests, lint, packaged Debug manifest audit, and three Android 16 emulator tests passed. A native emulator check installed a disposable APK from Downloads, found the installed app in Apps, reinstalled it from the original APK, and found the file in APKs again after restarting PureApps.

## PureApps self-reinstall returns to Home · 4 December 2026

A successful self-reinstall is recorded in History, then the recovered session clears the previous review and opens Home. The Debug and QA builds, app unit tests, lint, packaged Debug manifest audit, and four Android 16 emulator tests passed. A native same-version QA reinstall through Android’s Update confirmation reproduced the old result page before the fix. With the fix, the first reopen and a subsequent cold launch reached Home, and History showed the successful reinstall.

## APKs filenames keep their original width · 4 December 2026

APKs rows reserve the former Install button area for right-aligned badges. Rows without a badge leave that area empty. The Debug build, app unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed, including a comparison of filename bounds with and without the former Install action.

## PureApps logo on first launch · 4 December 2026

First and subsequent launches show the PureApps logo before Home. The activity declares the logo in Android’s starting theme and draws it in the first app frame while startup finishes. The Debug build, unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed. Emulator recordings show the centered logo on both a fresh QA install and a subsequent cold launch.

## Phone-test APK with library updates · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-library-updates.apk` includes the latest list and header layout, right-aligned badges, aligned Home and APKs results, responsive tab switching during scans, attributed share messages, and same-version reinstall from a matching local test APK. An identical copy was placed in Downloads. The Debug APK keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous signing certificate. The build, unit tests, lint, manifest audit, signature, and 16 KB ZIP alignment checks passed. Six checks passed on the Android 16 emulator with the delivered bytes, which installed as an update and cold-launched. SHA-256 is `7fedd466f5f7fb8a513ef874574d6955f36297946c502089c5388348dd79fc05`.

## System and version badges at the right edge · 4 December 2026

The Apps and APKs rows place the System and version badges in the trailing space. Old is now Old version. Multiple badges stack when needed. The Debug build, unit tests, lint, manifest audit, and five Android 16 emulator tests passed, including narrow rows with long names.

## Filter menu follows Refresh in library headers · 4 December 2026

The Apps and APKs headers display Search, Refresh, and then Filter or Sort. The Debug build, unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed.

## Directory empty state omits Choose a file · 4 December 2026

The No package files found state in Directory displays the centered message and icon without a file picker action. The Debug build, unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed.

## Install moved out of APKs list rows · 4 December 2026

APKs rows open App details, where Install remains available. The APKs row content and dividers use the space freed by the removed button. The Debug build, unit tests, lint, packaged manifest audit, and five focused Android 16 emulator tests passed.

## Reinstall a matching local PureApps APK · 4 December 2026

Device-access builds show Open, Uninstall, and Reinstall when a local PureApps archive matches the installed version code and current signing certificates. The checks run again before Android installation. The Debug build, unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed. The exact previous phone-test APK showed the three actions and reached Android’s update confirmation on the emulator. The confirmation was canceled during verification.

## Recent downloads matches the APKs inventory · 4 December 2026

Home previews the first three packages from the same APKs inventory, using the active file-type filter and the shared Most recent order. Supported bundles and packages from every indexed folder can appear with their matching file icons. The Debug build, unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed. A native check confirmed that an APK in Downloads and an XAPK in Documents appeared in the same newest-first order on Home and APKs.

## Tabs stay responsive during automatic scans · 4 December 2026

Automatic scans show progress in the list area and defer composing the files until they are ready. Tab switching remains available and the scan continues across tabs. Manual refresh retains its full-screen input lock. The Debug build, unit tests, lint, packaged manifest audit, and six Android 16 emulator tests passed, including actual tab changes during an active scan.

## Formatted app and package share messages · 4 December 2026

The Android share sheet receives the app name and Google Play link or the original package attachment and its filename. Each message ends with Shared via PureApps Installer, with localized captions. The Debug build, unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed, including the chooser text and attachment read grant.

## PureApps Installer appears in Apps · 4 December 2026

The installed apps list includes this app's launcher entry. Its App details work with Files access off, and a matching APK on shared storage still produces one installed row. The Debug build, unit tests, lint, packaged manifest audit, and three focused Android 16 emulator tests passed.

## Centered Recent downloads access prompt · 4 December 2026

When Files access is needed, Home centers the short Recent downloads prompt above an outlined Grant access button. The button opens APKs permissions. The Debug build, unit tests, lint, packaged manifest audit, and five focused Android 16 emulator tests passed, including alignment and navigation with Files access turned off.

## Phone-test APK with Apps and Directory updates · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-apps-directory.apk` includes the rounded menus, installed app sorting, and Uninstall in App details. It also includes the internal folder shortcut and breadcrumbs, the download handoff in Android Open with, synchronized Recent downloads, and consistent date labels. This Debug APK matches the preceding phone-test APK's package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and signing certificate. The build, unit tests, lint, manifest audit, signature, and 16 KB ZIP alignment checks passed. Six smoke tests passed against the delivered bytes, which installed as an update and cold-launched on the Android 16 emulator. SHA-256 is `4842b3e0ea1ae3997a237729d1c5b3511928fa77e4588eec0e6c361631ad00b6`.

## Uninstall moved out of the Apps list · 4 December 2026

Installed app rows use the available width and open App details, where Uninstall can request Android confirmation. The APKs list keeps its Install action. The Debug build, unit tests, lint, packaged manifest audit, and five focused Android 16 emulator tests passed, including row navigation, APK installation actions, and the uninstall request from details.

## Sort menu for installed Apps · 4 December 2026

Apps uses the rounded options menu between Search and Refresh. It opens directly to Most recent, Name, and Largest first, with a checkmark for the current order. The Debug build, unit tests, lint, packaged manifest audit, and four focused Android 16 emulator tests passed, including all three Apps sort orders and the existing APKs and Directory menus.

## Rounded APKs and Directory options menu · 4 December 2026

APKs and Directory share a rounded menu with File type and Sort submenus. Each list offers its available package formats and shows checkmarks for the current choices. Both lists can sort by date, name, size, or format, and Directory keeps subfolders visible ahead of the file results. The Debug build, unit tests, lint, packaged manifest audit, and six focused Android 16 emulator tests passed. Native checks exercised the Directory XAPK filter and size sort, and screenshots of both menus were reviewed on the emulator.

## Today and Yesterday date labels · 4 December 2026

Recent downloads, Apps, APKs, Directory, App details, and History share the Today and Yesterday labels while keeping their existing calendar formats for older dates. The Debug build, unit tests, lint, packaged manifest audit, and five focused Android 16 emulator tests passed.

## Installed PureApps row opens installed details · 4 December 2026

When a saved PureApps APK matches the installed version, its Apps row opens installed app details directly. Explicit archive review still applies the existing self-update restriction. The Debug build, unit tests, lint, packaged manifest audit, and three focused Android 16 emulator tests passed, including navigation through both the Apps row and the selected self APK in Directory.

## App details opens the containing folder in Directory · 4 December 2026

The File location shortcut opens the containing folder inside PureApps using shared storage access or the current folder grant. Directory shows the folder's breadcrumbs and files, and Back from the entry folder returns to App details. The Debug build, unit tests, lint, packaged manifest audit, and five focused Android 16 emulator tests passed. A native check opened an XAPK from Android Downloads, tapped its folder shortcut, verified the XAPK appeared in PureApps Directory, and returned to App details.

## Matching date, time, and size in app lists · 4 December 2026

Apps, APKs, and Recent downloads share a formatter that puts the local date and time before the size and uses Today or Yesterday where applicable. Directory keeps its existing size-first order. The Debug build, unit tests, lint, packaged manifest audit, and three focused Android 16 emulator tests passed.

## Recent downloads shares APKs discovery results · 4 December 2026

Home and APKs use the same file discovery results, including batches published before the initial scan completes. Returning to Home checks for new files, and Recent downloads opens the APKs tab through View all. The Debug build, unit tests, lint, packaged manifest audit, and three focused Android 16 emulator tests passed. A native check added an APK while the app was backgrounded, saw it in Recent downloads on return, and found the same file in APKs after tapping View all.

## Open with for downloads with generic file types · 4 December 2026

The Open with entry now accepts Android content files labeled ZIP or generic binary alongside installer-specific types. The existing content read grant and package inspection remain in the review flow. The Debug build, app and core unit tests, lint, packaged manifest audit, and two Android 16 resolver tests passed. Android Files handed an XAPK labeled `application/octet-stream` to PureApps Installer, which showed its package ID and Install action on App details. A physical phone and browser-specific launcher were outside this verification.

## Clickable Directory breadcrumbs · 4 December 2026

Every visible breadcrumb has a 48 dp minimum touch height. Tapping a parent opens its folder, and tapping the current folder refreshes its contents. The Debug build, unit tests, lint, packaged manifest audit, and four focused Android 16 emulator tests passed. A native check refreshed a nested folder to reveal a new APK fixture, opened its parent to see a separate fixture, and returned to Internal storage.

## Directory opens in Internal storage · 4 December 2026

Browse directory initially lists folders and supported package files directly inside Internal storage. The Internal storage breadcrumb returns to that same listing from subfolders. The Debug build, unit tests, lint, packaged manifest audit, and three focused Android 16 emulator tests passed. A native emulator check opened a test subfolder, returned via the breadcrumb, and found a top-level APK fixture.

## Stable Directory controls during loading · 4 December 2026

Directory keeps the search box and breadcrumbs in place while folders load and omits the inline loading bar. Refresh and filter keep their positions while temporarily disabled. The Debug build, unit tests, lint, packaged manifest audit, and four focused Android 16 emulator tests passed.

## Compact storage breadcrumbs · 4 December 2026

Shared-storage paths start with a home icon and the volume label, such as Internal storage. Breadcrumb text, spacing, and chevrons are smaller, and long paths remain scrollable. The Debug build, unit tests, lint, packaged manifest audit, and two Android 16 emulator tests passed.

## Home installer scan indicator · 4 December 2026

The Installer files card shows an animated spinner with Scanning while the shared-file totals load. The Debug build, unit tests, lint, packaged manifest audit, and two Android 16 emulator tests passed.

## APKs permissions and installed Apps · 4 December 2026

The Apps tab lists installed apps using the existing Android package visibility declaration and skips Files access and Unknown sources setup. APKs retains both permission cards on the shared-storage build, and the Home Grant access shortcut opens APKs. The Debug build, unit tests, lint, packaged manifest audit, and eight focused Android 16 emulator tests passed. With both permissions off, a native check opened an installed app's details and then confirmed both permission cards appeared in APKs.

## Phone-test APK with APKs tab and Directory updates · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-directory-tabs.apk` includes separate APKs and Apps tabs, the smaller rating title with its star, and the Directory updates for breadcrumbs, package-format icons, file filtering, and date and time. It also includes the compact Home access action and omits the Choose a file icon from the Directory header. The Debug APK keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous phone-test signing certificate. The build, manifest, signature, and 16 KB ZIP alignment checks passed. The exact APK installed as an update and cold-launched on the API 36 emulator. SHA-256 is `8751df8b6901a4e4e987ffc020d85c86733d4bbb963f8790f0a2a08bd5531f9d`.

## Directory header cleanup · 4 December 2026

The Directory header omits the Choose a file icon. Folder selection still opens app details, and the file chooser remains available in Directory fallback states. The Debug build, unit tests, lint, packaged manifest audit, and both focused Android 16 emulator tests passed.

## Directory format filter · 4 December 2026

The filter icon sits at the end of the Directory search box. Format choices come from the current folder, and an applied filter highlights the icon while keeping subfolders visible. The Debug build, unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed.

## Directory heading and breadcrumbs · 4 December 2026

The folder browser has a fixed Directory heading. A horizontally scrollable path sits below search, with tappable parent folders. The Debug build, unit tests, lint, packaged manifest audit, and four Android 16 emulator tests passed. Actual breadcrumb taps navigated from Download to Internal storage and then to storage locations.

## Package format icons on directory rows · 4 December 2026

Folder rows display one small icon per package format found directly in the folder. Folders without detected package files retain their arrow. Previews read one folder's metadata at a time and only start for rendered rows. The Debug build, unit tests, lint, packaged manifest audit, and 11 Android 16 emulator tests passed. An end-to-end check showed APK and XAPK icons on a disposable folder and opened it by tapping the row.

## Date and time in directory and Apps rows · 4 December 2026

The in-app directory and installed Apps rows show time beside the date after size. They use the device time zone and clock format. The Debug build, unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed.

## Directory dates and newest-first Apps · 4 December 2026

Directory rows display size followed by the file date. Shared storage uses Android's indexed added date when available, then file creation or modification time. Granted document providers supply modification time when available. Apps stays in newest-install order and shows dates without a prefix. The Debug build, unit tests, lint, packaged manifest audit, and ten focused Android 16 emulator tests passed.

## Centered package empty states · 4 December 2026

The empty-package sections in APKs and in the folder browser sit in the center of their content area. The Debug build, unit tests, lint, packaged manifest audit, and three focused Android 16 emulator tests passed.

## Rating dialog heading · 4 December 2026

The rating dialog uses the same 22 dp star as the Settings rate action and a smaller single-line title. The Debug build, unit tests, lint, packaged manifest audit, and both rating emulator tests passed. The tests checked enlarged text and confirmation from Home and Settings.

## Separate APKs and Apps tabs · 4 December 2026

The bottom tabs show Home, APKs, Apps, and History. APKs lists installable files, including same-version copies and older or newer versions kept on the device. Format filters apply to APKs. Apps lists installed apps, including system apps when enabled. Both tabs use the existing App details and Android confirmation flows.

The Debug build, 50 unit tests, lint, packaged manifest audit, and 12 focused Android 16 emulator tests passed. A native APK install moved the installed version into Apps, kept a newer installer in APKs, and opened installed App details with Uninstall.

## Compact Files access action on Home · 4 December 2026

The Installer files card uses one **Grant access** action when Files access is missing. Removing the separate status line keeps the card shorter. The Debug build, unit tests, lint, packaged manifest audit, and both focused Android 16 emulator tests passed.

## Phone-test APK with Home startup updates · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-home-startup.apk` includes the Home Files access shortcut, installed-app storage preloading during launch, and the stable Largest app card. The Debug APK uses `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the same signing certificate as the previous phone-test APK. The build, manifest, signature, and 16 KB ZIP alignment checks passed. The exact delivered file installed as an update and cold-launched on the API 36 emulator. SHA-256 is `b70fb57dde4cd73a57758751f8e026edb52164fb178d29d2c8a9a8e475c2c402`.

## Stable Largest app card on Home · 4 December 2026

The Largest app card stays visible while data loads and uses placeholders when no size is available. The app name occupies one line so a long name does not move the controls below the card. The Debug build, unit tests, lint, packaged manifest audit, and three Android 16 emulator tests passed. The layout test checked that Browse apps keeps its position when the largest app arrives.

## Installed app storage at launch · 4 December 2026

Home preloads the visible installed-app count, total app-file size, and largest app while the launch screen is visible. It reuses the existing app index when available. A cold lookup queries launcher metadata and app-file sizes and loads only the largest app's label and icon. The startup wait for that lookup is capped at 400 ms. The full installer-file scan continues separately after startup.

The regression reproduced missing installed-app totals before the foreground scan on the prior build. The Debug build, unit tests, lint, packaged manifest audit, and five Android 16 emulator tests passed. A cold launch with Files access off showed Installed apps and Largest app.

## Files access shortcut on Home · 4 December 2026

When Files access is missing, the Installer files card shows **No access** and a **Grant access** button that opens the Apps permission setup. Once the card can show its totals, it omits the shortcut. The Debug build, unit tests, lint, manifest audit, and three Android 16 emulator tests passed. The emulator exercised the shortcut with Files access absent and verified that the button disappears from the populated card.

## Phone-test APK with compact Home cards · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-compact-home.apk` includes the approved compact outlined cards, the matching Apps and unfilled APK icons, side-by-side browse actions at standard phone widths, and Recent downloads. Home shows up to three complete APKs from Downloads, sorted by date added with file modification time as fallback and tie-breaker. View all opens the primary Downloads folder inside the app. Choose a file is available from the directory toolbar.

The Debug build, 50 unit tests, seven focused emulator tests, lint, manifest, signature and 16 KB alignment checks passed. On API 36, synthetic downloads appeared newest first, a bundle and an APK outside Downloads stayed out of Home, and tapping a recent APK opened Android's native confirmation. The delivered file installed as an update and uses `com.pureapps.installer.debug`, version `1.6.1-dev` (11), with the previous test signing certificate. SHA-256 is `798d14b6bf9b1f2d62439e2d8c215ee660e740e056058fe4370ec5bcdffc1a15`.

## Phone-test APK with Home and directory browsing · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-home-browser.apk` includes the Home storage overview and internal directory browser, independent APK rows with version badges, install source in App details, and filtering of incomplete packages in Apps. It uses package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the same signing certificate as the previous phone-test APK. The Debug build, packaged manifest, signature, and 16 KB ZIP alignment checks passed. The delivered file installed as an update and cold-launched on the API 36 emulator. SHA-256 is `b69530b4ae478c03aeb55e5825310b4c3efa2f0dc19eff1ab040b300687d7ba1`.

## Phone-test APK with App details and APKM updates · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04-app-details.apk` includes the faster APKM preparation, the Home Rate star, the Old badge placement, and the App details changes for reinstall metadata, installed APK paths and identifier colors. The signed Debug APK keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous phone-test signing certificate. The build, unit tests, lint, manifest, signature and ZIP alignment checks passed. SHA-256 is `6f9378213da4b55c6aa30b82e9045f761cea45b5936d22891b0c1e64f3a17946`.

## Apps permission options

The phone-test APK for the faster scan and animated loading message is `../output/PureApps-Installer-1.6.1-test-2026-12-04-faster-scan.apk`. It keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous test build's signing certificate. Signature, packaged manifest and ZIP alignment checks passed. SHA-256 is `233013e3b52ed55e83082a58b6c1b2bd71582453d8ad1e9f20af2d5ff8cfe6a5`.

The first Apps scan displays discovered package filenames before archive inspection finishes. File discovery runs alongside installed-app indexing, and archive previews use at most two workers. After **Show apps**, the animated **Scanning for package files…** indicator stays visible and blocks list input until the initial scan finishes. The setup screen continues to hide scan results while permissions are pending.

Verified using `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug`, the APK manifest allowlist, and seven focused API 36 emulator tests. The synthetic APKM test observed the filename while the scan was active, then confirmed that the finished row contained the package identity, installed state and certificate fingerprints. All 45 unit tests and seven emulator tests passed. Lint reported zero errors and seven warnings. Physical-device scan time remains unmeasured.

The updated phone-test APK is `../output/PureApps-Installer-1.6.1-test-2026-12-04-permission-stepper.apk`. The Debug APK keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the previous phone test APK's signing certificate. Signature, packaged manifest and ZIP alignment checks passed. SHA-256 is `bd51e7bc3f566a10387b1a72bfdd13ce95c84ebc2c1e386aab43239d02c66765`.

Compared both distributed APKs on the API 36 emulator using `adb install -r` and Android's permission controls. With Files access granted and Unknown sources still off, the earlier `-permissions.apk` displayed package and installed-app rows below the permissions card. The `-permission-stepper.apk` indexed a synthetic APK in the background and displayed only setup, even after backing out of Unknown sources settings. The fixture appeared after the second grant and a tap on **Show apps**. The one-permission screen is `../output/PureApps-permission-visibility-pending.png`.

Each permission card keeps its button after Android grants access. The label changes to **Allowed** and the button becomes disabled. The Debug build, 45 unit tests, lint, manifest audit, and two targeted emulator UI tests passed. The tests check that both **Allowed** buttons stay visible and disabled while **Show apps** becomes available.

First-time Apps setup shows a stepper below Unknown sources and enables **Show apps** once Android grants both permissions. The list opens when the user taps the button. The app remembers that choice for later launches. File discovery still starts after Files access and can finish while Android's Unknown sources settings are open.

Verified on the API 36 emulator using Android's permission screens and a synthetic APK. Tapping **Show apps** before both grants had no effect. After both grants, the button opened the list with the discovered file. Restarting retained completed setup. The preview is `../output/PureApps-permission-stepper-preview.png`.

Ran `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug`, the merged APK manifest allowlist, and three focused AndroidJUnitRunner tests. All 45 unit tests and all three emulator tests passed. Lint reported zero errors and seven warnings. The stepper has been checked on the emulator. Physical-device and TalkBack verification remain pending.

The permission screen has more vertical space between and within the cards. Both permission layout tests passed on the emulator. The updated screenshot is `../output/PureApps-permission-cards-spaced.png`.

Files access and Unknown sources now appear in separate cards. Their descriptions reserve the same number of lines at the current screen width and text size. The copy names all five supported package formats and explains that installation applies to files the user selects. The Debug build, unit tests, lint, manifest audit and two focused emulator tests passed, including the equal description height check at 320 dp.

The phone test build is `../output/PureApps-Installer-1.6.1-test-2026-12-04-permissions.apk`. It keeps package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the signing certificate of the preceding phone APK. The packaged manifest and ZIP alignment checks passed. SHA-256 is `1c73baa672234e1ef86e0410c962e6e75ba55a020fd1ead9bfdf19b252af55bb`.

Apps offers Files access and Unknown sources together with short descriptions. A granted permission displays the saved green checkmark style while the other is pending. File discovery starts as soon as Files access is granted and continues while Android's Unknown sources screen is open. A synthetic APK appeared in the private index with installation access still off and was listed after the second grant. The Debug build, unit tests, lint with zero errors and seven warnings, manifest audit, and three focused UI tests passed.

## Combined phone test APK · 4 December 2026

`../output/PureApps-Installer-1.6.1-test-2026-12-04.apk` includes the current main checkout, including patches 29–49 and the subsequent changes to Home, Apps loading, App details, APKM preparation, the Old badge, and History. It uses package `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the same debug signing certificate as the previous combined APK. SHA-256 is `3c98fb1165769568efaed956568c3ea2d0d674163256c20c88055e859aff995a`.

The isolated Debug build, signature verification, ZIP alignment and manifest audit passed. All 45 unit tests and 15 focused emulator tests passed on the combined source. The APK installed over the existing emulator app. Lint reported zero errors and 11 warnings. Play Protect on the owner's phone is pending.

## Review again from History

History reuses the saved file metadata for App details and can queue an eligible Install tap while the file is verified. A regression test confirmed that an invalid saved APK still fails inspection without opening an installation session. Canceled entries with Review again have 6 dp less bottom padding before their divider. The Debug build, unit tests, lint, manifest audit and four focused emulator tests passed. The divider check covers standard and larger text.

## Old badge placement

The **Old** badge follows the end of the displayed title on the Apps page. If the title wraps, the badge sits beside the final line. The Debug build, unit tests, lint, merged-manifest audit and both targeted emulator tests passed. The narrow-screen test covers a short name, a wrapped `(Dev)` suffix, and a longer name.

Apps displays “Old” beside the app name for archives with a lower version code than the installed app. The Debug build, unit tests, lint, manifest audit and both badge placement tests passed.

## APKM install confirmation

For a queued APKM install, the locked button shows **Unpacking…** until extraction finishes, then **Installing** while the remaining checks and Android installation proceed. Build, unit tests, lint, the manifest audit and four emulator tests passed. A recording of the synthetic compressed APKM showed both labels in order before Android confirmation, and confirming completed the install.

User-selected APKMs now take priority over background file scanning. APKM split preparation and signature checks use up to two workers, and DEFLATE reads use the same 64 KiB buffer size as the staging writes. Archive size limits, CRC checks, staged-file digests, split compatibility, and signature checks still apply.

On the API 36 emulator, tapping Install in Apps for a synthetic compressed three-split APKM (168 MiB on disk, 224 MiB expanded) opened the Android confirmation in 3.51 seconds before these changes, 3.04 seconds with parallel preparation, and 1.23–1.34 seconds with the larger decompression buffer. Measurements used Package Installer activity resume events. The final preview passed native cancel and successful install, the Debug build, all unit tests, lint, the APK manifest allowlist, and two targeted emulator integrity tests. Actual timing on the owner's phone remains unmeasured.

Install reuses the verified private APK snapshot when its read-only file identity still matches. A changed or unavailable file identity triggers the full digest check. Bundles picked from resolvable shared-storage documents can stage their APK members directly after the selected URI's read grant is verified. The content-provider copy remains available for other documents. Android still presents the system install confirmation.

On Android 16, the same synthetic 96 MiB APKM reached Android's displayed confirmation in 1,298 ms before the change and 973 ms after it, measured from tapping Install on App details. Cancel restored Install on both runs. The Debug build, unit tests, lint, manifest audit, and two emulator tests passed. The tamper test rejected a staged APK whose content changed with its size and modification time preserved. The delay on the owner's phone remains unmeasured.

## App details header during installation

App details retains the Play Store and Share icons from package review through first install, reinstall, and the result screen when package details are available. The actions are enabled on package review. The Debug build, unit tests, lint and three focused header tests passed on the Android emulator.

## Folder icon for Google Play app locations

App details uses the same compact path row and folder icon for Google Play's installed base APK location and browsable package files. The installed location icon opens the full path with a copy action. The browsable location icon still opens the containing folder. The Debug build, unit tests, manifest audit, lint and both focused location tests passed.

## First Apps scan during install permission setup

With Files access granted, an unfinished initial scan starts or continues while Android’s install permission screen is open. Initial loading clears once usable rows arrive and the remaining rows appear as indexing continues. Manual refresh keeps the page locked until it finishes. The Debug build, unit tests, lint, manifest audit and four focused Android emulator tests passed. The startup test covered a pending install permission and a partial scan of 96 synthetic package files. Physical phone timing remains unmeasured.

## Apps loading input

Whenever Apps displays its loading spinner, the page consumes taps and gestures, stops any existing list motion, and exposes only the loading status to accessibility services. The Debug build and manifest audit passed, all 45 unit tests passed, and lint reported zero errors and 11 warnings. Three Android emulator tests verified tap and scroll blocking for manual refresh, file scanning, and installed-app loading, plus spinner animation and input after loading.

## One Home screen

Home shows the Rate star beside Settings. The star opens the same rating popup as Settings, and its confirmation opens the Play Store listing. Share is available under Help & feedback in Settings. The Debug build, unit tests, lint, APK manifest audit, and four Home emulator tests passed.

First launch and later launches use the same Home screen with Share and Settings in the header, file and folder actions, recent files, and labeled navigation. The former Welcome illustration is retained with the store-listing artwork. Rate remains in Settings. The debug APK and test APK compiled, all 45 unit tests and nine Home emulator tests passed, and lint reported zero errors and 11 warnings. The APK passed the device-access manifest, signature and alignment checks.

## Changes since the last working phone APK

1. Start APK scanning during permission setup, after file access is granted and while Unknown sources is pending. (Reverted)
2. Fit the rating popup title on one line. (Restored in simple UI APK)
3. Center the Apps empty search result message. (Restored in simple UI APK)
4. Apply the saved light or dark appearance before the first screen. (Reverted)
5. Preload App details in the background, including signing fingerprints, file locations, and installed-app permissions. Rolled back in r5. (Reverted)
6. Scroll to show permission entries when Permissions is expanded. (Restored in simple UI APK)
7. Show Reinstall for Play Store apps after verifying a matching local package. (Reverted)
8. Show the base APK location for Play Store apps. (Reverted)
9. Keep the Play Store and Share icons visible during reinstall. (Restored in simple UI APK)
10. Show the Reinstall complete message. (Reverted)
11. Return to App details with Install or Reinstall available after Android rejects a package. (Reverted)
12. Remove the Apps search result count. (Restored in simple UI APK)
13. Restore the Apps search and scroll position after viewing App details. (Reverted)
14. Show the install source in Apps and App details. (Reverted)
15. Add the APKM file icon. (Restored in simple UI APK)
16. Group duplicate APKs of each version and label older versions. (Reverted)
17. Show Install in green and Uninstall in muted red. (Restored in simple UI APK)
18. Shorten the System app badge to System. (Restored in simple UI APK)
19. Add permanent APK deletion from the Apps long-press menu. Rolled back in r4. (Reverted)
20. Open Android’s email chooser from Settings → Feedback with `installer@pureapps.com` as the recipient. (Reverted)
21. Add History dividers from app name to timestamp and correct the Apps divider placement. (Restored in simple UI APK)

## Remaining patches grouped for phone testing

**Main checkout integration · 4 December 2026.** Integrated all original patches 29–49 into the working tree on `main` using the December 3 baseline and the verified combined source. The existing privacy notice, website policy link and install-on-demand permission flow were carried forward. Apps still begins discovery after Files access is granted and can show results before the user grants installation access. Gradle defaults to `com.pureapps.installer.debug` and version `1.6.1-dev` (11) for debug, and the CI manifest checks expect the PureApps package names for debug and QA.

The main Debug and QA builds passed. The Debug build passed 45 unit tests, 17 focused emulator tests, signature and alignment checks, and lint with zero errors and 11 warnings. The decoded Debug and QA manifests passed the appropriate audits, including the opt-in analytics configuration exercised in QA. On the emulator, Apps listed a new synthetic APK with installation access off. Tapping Install opened Android’s installation permission screen.

**Combined patches 29–49 test build · 4 December 2026.** `../output/PureApps-Installer-1.6.1-test-patches-29-49.apk` applies the 21 original diffs from the patch manual in order to the December 3 baseline. Each extracted diff matched its numbered backup byte for byte. The combined source is saved in `../.android-dev/source-patches-29-49/`. The test APK uses `com.pureapps.installer.debug`, version `1.6.1-dev` (11), and the existing debug signing certificate.

SHA-256 is `d68919ec1fd1b8c13a9b8552302846148f46c94b320b3a1e47229cfa9356fefe`. Gradle assembled the debug APKs, 45 unit tests passed, and lint finished with zero errors and seven warnings. APK signature, alignment and device-access manifest checks passed. The emulator installed the combined APK over the preceding test build and passed 15 focused tests covering rating, Feedback, system badges, install sources, search state, deletion, startup appearance, reinstall, and History layout. The phone Play Protect result is pending.

**System badge test build.** `../output/PureApps-Installer-1.6.0-test-system-badge.apk` starts from the verified December 3 baseline and applies only the saved patch 46 badge text change. Apps shows “System” in English and “النظام” in Arabic. Only `resources.arsc` differs inside the APK. SHA-256 is `72e2a13686a110d495a691866f7116aab199cafb24bf2946459dbc3bf1fd3dff`. Gradle assembled both debug APKs, the product APK passed signature, alignment and manifest checks, and both focused badge tests passed on the Android emulator.

The owner reported that Play Protect displayed a harmful-app warning with an “Install anyway” option for the System badge build. A fresh local comparison confirmed that the APK’s code, manifest, and debug signing certificate match the original December 3 APK. Google’s classification trigger remains unknown.

Rechecked the flagged APK against [Google's warning guidance](https://developers.google.com/android/play-protect/warning-dev-guidance). APK Analyzer found no SMS, notification-listener or accessibility-service declarations and no `isAccessibilityTool` attribute. The packaged target is API 36 and the compile SDK is API 37. APK Signer verified Android Debug signing with APK Signature Scheme v2. The Gradle debug build does not run R8 minification. Its dependency inputs match the previously audited rating-only build, whose 122 resolved versions returned zero matching OSV advisories. The compiled Plausible site is empty, so analytics is disabled in this artifact.

The owner confirmed that `PureApps-Installer-1.6.0-test-2026-12-03.apk` installs on their phone. It contains patches 01–28. The numbers below refer to the 49-patch archive.

The [patch manual](FEATURE_PATCHES_29_49.md) embeds the complete source and test diffs for patches 29–49 and the four saved variants. Extracting the code blocks reproduced the saved files byte for byte. The original series and the UI-only sequence both applied to temporary copies of the working source.

### Simple text and UI changes

| Patch | Change |
| --- | --- |
| 30 | Fit the rating popup title on one line. |
| 31 | Center “No matching files” in Apps. |
| 34 | Scroll to show the first permission entries when Permissions expands. |
| 37 | Keep the Share and Play Store icons visible during reinstall. |
| 40 | Remove the search result count. |
| 43 | Add the APKM file icon. |
| 45 | Use green Install text and muted red Uninstall text. |
| 46 | Shorten “System app” to “System.” |
| 49 | Add History dividers and fix Apps divider alignment. |

The simple UI APK restores all nine changes above. Patches 45, 46, and 49 were adapted to the working baseline and saved under `../.android-dev/rollback-49-feature-patches/simple-ui-first/`. The original numbered patches are preserved.

### Larger behavior changes

| Patch | Change |
| --- | --- |
| 29 | Start APK scanning before Unknown sources permission is granted. |
| 32 | Apply the saved appearance before the first screen. |
| 33 | Preload App details, including fingerprints, paths, and installed permissions. |
| 35 | Offer Reinstall for Play Store apps after verifying a matching local installer. |
| 36 | Read and show the installed base APK path for Play Store apps. |
| 38 | Track completed reinstalls and display the completion message. |
| 39 | Restore Install or Reinstall after Android rejects a package. |
| 41 | Preserve Apps search and scroll position across App details navigation. |
| 42 | Detect and display the install source. |
| 44 | Group duplicate APK versions and label older versions. |
| 47 | Add permanent package-file deletion from Apps. |
| 48 | Replace the feedback page with Android’s email chooser. |

## Changes included in the working phone baseline · 3 December 2026

The 28 changes below were built before the 21 numbered changes above. The current checkout includes all 28 as its working baseline.

### Apps list and search

- Load and refresh the Apps list in the background from Home after both permissions are granted.
- Improve scrolling performance for a long Apps list.
- Discover APKM, APK+, and APKS alongside APK and XAPK, and offer only file formats currently present in the filter.
- Scroll to the top and focus the search box when Search opens. Return to the first result when the query changes.
- Close and clear Apps search when opening App details.
- Save the selected file format across restarts and keep it selected when its files disappear.
- Open Apps at the top after launch or when switching from another tab.
- Move the System app badge beside the app name.
- Hide Uninstall, Share, and the Play Store action for system apps.

### App details and installation

- Move Share from the Apps list to the right side of the App details header.
- Replace the View on Play Store button with a header icon beside Share.
- Remove the divider lines above and below the App details action buttons.
- Show Share and Play Store actions as soon as their information is available. Share the original installer when available or the Play Store listing for a recorded Play Store install without a local installer.
- Keep long version numbers on one line with an ellipsis. Tap to view the full version.
- Show Android’s installed app details when an installer file in Apps is missing required split APKs.
- Open Android’s uninstall confirmation faster for local bundles.
- Open Android’s install confirmation faster from Apps.
- Show App details and the Install button for uninstalled packages while verification continues.
- Rename Modified to Last updated and place it after First installed when both dates are available.
- Show a disabled gray Installing button with a leading animated spinner for Install and Reinstall.

### Home, Settings, Help, and History

- Use the full PureApps Installer name throughout app copy and project documentation.
- Remove the gray backgrounds from the Home header’s Rate and Settings icons.
- Remove Help from Home and the welcome screen. Keep Help in Settings.
- Rename Hide installed apps to Show installed apps and enable it by default.
- Give Package files, Installation, and Apps and history separate Help cards.
- Replace Open email app on the feedback form with a disabled Send button and list `info@pureapps.com` while direct sending remains deferred.
- Group Rate, Share, Help, and Feedback in that order under Help and feedback.
- Show app logos in History and put the version next to the app name.

## Play Protect investigation of the working APK and patch 30

**Patch 30 version 1.6.1 debug update.** `../output/PureApps-Installer-1.6.1-test-patch-30-new-package.apk` uses the same source and debug package `com.pureapps.installer.debug` as the version 1.6.0 build below. The isolated brand configuration sets version name `1.6.1` and code `11`, which produces `1.6.1-dev`. SHA-256 is `9f75dbfa338763635601e4ce1f545f7f1c4997a6b5d19171f3528abb1b02635a`. All 44 unit tests and the signature, manifest and alignment checks passed. The emulator updated the installed app from version code 10 to 11 and cold-launched it successfully.

**Patch 30 test build with the PureApps package name.** `../output/PureApps-Installer-1.6.0-test-patch-30-new-package.apk` uses the original rating-only source with both storage permissions restored. The isolated build sets `applicationId=com.pureapps.installer` in its local brand configuration, producing debug package `com.pureapps.installer.debug`. SHA-256 is `d113a30aa968bbeb644713a9b16757f2387285ba4ee5c5d3348b45f19be8bbc3`. All 44 unit tests passed, as did signature, alignment and manifest checks. On the emulator the new package installed alongside `com.example.installer.debug`, the rating title passed its single-line test, and a synthetic APK appeared after both Android grants. The phone Play Protect result is pending.

**Patch 30 picker-only test build.** `../output/PureApps-Installer-1.6.0-test-patch-30-picker-only.apk` uses the rating-only source and turns off the debug build's shared-storage scanner. The packaged manifest removes `MANAGE_EXTERNAL_STORAGE` and `READ_EXTERNAL_STORAGE`. Package installation, removal, Terms and the private receiver retain their existing permissions. The build change is saved as `../.android-dev/rollback-49-feature-patches/simple-ui-first/after-30-picker-only.patch`.

SHA-256 is `87a7d6f0eab9da8f13089249a84c97b382ced3c1a9179a6951d6025b321f9154`. Gradle built the debug APK and passed 44 unit tests. Signature, alignment and picker-only manifest checks passed. The welcome file and folder choices and the one-line rating title passed their emulator tests. Selecting a synthetic APK in Android's file picker opened App details with the expected filename and package ID. The phone Play Protect result is pending.

**Permissions and privacy test build without patch 30.** `../output/PureApps-Installer-1.6.0-test-privacy-and-permissions-no-patch-30.apk` applies the saved privacy and permission changes to the December 3 baseline through patch 28. The compiled rating heading and dialog signatures match the December 3 APK. SHA-256 is `7237bb5534c65116ca26f388daa2ca7d5169f57979698c7f1d3308953aa5b399`. All 44 unit tests passed. Lint recorded zero errors and ten warnings. Signature, alignment and manifest checks passed, and the manifest matches the baseline byte for byte. The emulator listed the synthetic APK with installation access off and opened Android’s permission screen when Install was tapped. The phone Play Protect result is pending.

**Permissions and privacy test build.** `../output/PureApps-Installer-1.6.0-test-privacy-and-permissions.apk` is based on the rating-only source. It permits Apps browsing with installation access off and keeps the permission check at installation. The file-access prompt explains automatic scanning and private storage. Settings includes a local data notice and a link labeled Website privacy policy. The same changes were applied to the development checkout. The original test artifacts are preserved.

SHA-256 is `b1999352b848e7bff1296ea942dd7e3c7969c7b970bc73966cf1dcb4d8b7b6bb`. Gradle assembled the debug APK, all 44 unit tests passed, lint recorded zero errors and ten warnings, and signature, alignment and manifest checks passed. Two emulator UI tests passed. On emulator-5582, a newly added fixture was indexed and the Apps list was available with installation access off. Tapping Install then opened Android’s permission screen. The phone Play Protect result for this artifact is pending.

The [full static security audit](PLAY_PROTECT_CODE_AUDIT.md) covers the flagged build's production sources, packaged permissions, all nine DEX files, four native libraries and debug runtime dependency advisory lookup. Verification used the archived build hash, APK Analyzer, APK Signer, baksmali, an offline Gradle runtime dependency report and the OSV batch API. The owner's phone verdict was not independently reproduced.

The owner reported that the December 3 baseline installed from WhatsApp and that the patch 30 APK was blocked after accepting Google's scan prompt. The archived `PureApps-Installer-1.6.0-test-change-02-rating-only.apk`, which the owner previously reported installed successfully, matches the flagged patch 30 APK byte for byte. The file that WhatsApp delivered on the phone was unavailable for an independent hash check. The earlier phone photo shows “Harmful app blocked” for PureApps Installer (Dev) during the r2 test. Its message does not identify an API, permission, or malware family.

| Local artifact | SHA-256 of the entire signed APK |
| --- | --- |
| `PureApps-Installer-1.6.0-test-2026-12-03.apk` | `6b232afc65415f95592bc5155093c95866c6eb2c197e915180c968705af669ba` |
| `PureApps-Installer-1.6.0-test-change-02-rating-only.apk` | `c3482a9884285c431b67031a7b6910bf3da3c3170e9c855137de2083496b6ca2` |
| `PureApps-Installer-1.6.0-test-patch-30-rating-title.apk` | `c3482a9884285c431b67031a7b6910bf3da3c3170e9c855137de2083496b6ca2` |

**Latest phone retest.** The owner identified the two attachments by filename. Play Protect displayed the harmful-app warning for `PureApps-Installer-1.6.0-test-change-02-rating-only.apk`. The December 3 baseline installed without a warning. A fresh comparison of these attachments found that only `classes8.dex` differs among their 154 packaged entries. The change 02 attachment also matches the patch 30 file byte for byte. The baseline is the working reference for this pair.

Both APKs contain 154 ZIP entries with unique names. Comparing every entry's uncompressed bytes found a single difference in `classes8.dex`. The other eight DEX files, four native libraries, compiled manifest, resources and dependency metadata match. ZIP integrity, 16 KB alignment, manifest allowlist and v2 signature checks passed for both. Both use the same Android Debug certificate, SHA-256 `18b45777c585147a4e89c12483afa8c5017d9124800066aa389846608fb0532e`, package `com.example.installer.debug`, version `1.6.0-dev` (10), minimum API 24 and target API 36.

Disassembling all 664 classes in each copy of `classes8.dex` found identical class names. Ignoring debug positions, 63 class disassemblies differ, all in the app's presentation package. With debugging information included, 65 differ. Across that DEX, the only newly invoked external methods are Jetpack Compose's `TextAutoSize.StepBased`, `TextStyle.getFontSize` and the getter for `TextUnit.Unspecified`. Comparing string constants found no new URL. The production source diff is confined to `ProductScreen.kt`. The rating dialog opts into a single-line heading that can shrink to 10 sp and use an ellipsis. Changing the shared heading and dialog parameters also changes their compiled callers. The other changed source file adds an instrumentation test for large text, delivered separately from the app. [Full patch 30 code](FEATURE_PATCHES_29_49.md#patch-30)

Tracing the shared code shows that the rating confirmation opens a Google Play listing through Android's view intent. In these debug builds the existing link resolves to the placeholder package `com.example.installer`. The file scanner enumerates local package files. The install gateway passes local files into an Ackpine system session with immediate Android confirmation. Uninstall delegates to Android's delete intent. Both APKs already request all-files access, legacy read access through API 29, permission to request installs and uninstalls, internet access, and the app's signature permission for private receivers. Neither declares SMS, call-log, overlay, notification-listener, accessibility-service or unrestricted package-query permissions.

The comparison found no new privileged behavior in patch 30. It cannot identify Google's classification rule or reproduce the verdict on the owner's phone. An earlier successful install also does not establish that Google scanned that copy and gave it a clean verdict. Google documents several inputs to classification, including cloud analysis. If the owner disputes the classification, the appeal concerns the exact patch 30 SHA-256 above. No APK was uploaded or rebuilt during this investigation. [Google's warning guidance](https://developers.google.com/android/play-protect/warning-dev-guidance) · [How Google classifies apps](https://developers.google.com/android/play-protect/cloud-based-protections) · [Play Protect appeal form](https://support.google.com/googleplay/android-developer/contact/protectappeals)

## Working APK and patch 31 comparison

The original working December 3 APK and the patch 30 and 31 test APKs have byte-identical packaged manifests. Each declares `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`, `MANAGE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE` through API 29, `INTERNET`, and an app-specific signature permission for non-exported dynamic receivers. The manifests declare none of `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `BIND_ACCESSIBILITY_SERVICE`, or SMS and call-related permissions.

All 11 available APK files verified with APK Signature Scheme v2 and the same debug certificate. Its SHA-256 fingerprint is `18b45777c585147a4e89c12483afa8c5017d9124800066aa389846608fb0532e`. The working and patch 31 builds both use app ID `com.example.installer.debug`, version `1.6.0-dev` (10), minimum API 24, target API 36, and compile API 37.

Only `classes8.dex` differs between the working APK and patch 31. All class changes are in the app’s own namespace. The native libraries, dependency metadata, and seven compared Gradle and dependency configuration files match. The separately recorded December 3 r2 audit also found matching manifests, signatures, SDK settings, and native libraries.

Patch 30 also changes only `classes8.dex` in the APK. It adds the one-line, auto-sized title option to `ProductHeading` and `ProductConfirmDialog` for the rating popup. Patch 31 changes `AppsFileList` to center the no-results message. The only class changed by both comparisons is `ProductFilesKt`. Patch 30 changes that class’s call to the shared `ProductHeading` signature, while patch 31 changes the Apps list layout itself. Neither comparison adds or removes a DEX class.

## Alternate rating title test · Patch 30

`../output/PureApps-Installer-1.6.0-test-rating-title-local.apk` uses the confirmed working source through patch 28. It renders a one-line, auto-sized title inside the rating dialog. `ProductHeading` and `ProductConfirmDialog` retain their original signatures. The saved variant is `../.android-dev/rollback-49-feature-patches/simple-ui-first/30-rating-title-local.patch`.

The large-text title test failed on the baseline and passed with this change. The exact APK installed and cold-launched on the emulator. All nine Home tests, 44 unit tests, lint, signature verification, ZIP alignment, and the manifest audit passed. Only `classes8.dex` differs from the working APK, with 19 affected classes confined to the dialog's source file and its generated Compose code. SHA-256 is `006070a53a9c3e851853b5045bd217c212792dbfe910c49875192a7be45a4f30`. The owner reported the same Play Protect issue and requested a revert. The isolated source was restored to the verified working baseline and the byte-identical baseline APK was supplied again. Both patch 30 implementations remain saved.

## One-at-a-time UI test · Patch 31

`../output/PureApps-Installer-1.6.0-test-patch-31-centered-message.apk` uses the confirmed working source through patch 28 and adds only patch 31. The Apps empty search and filter message is centered. Patch 30 is reverted in this APK and preserved in the patch backup.

The build, lint, signature, alignment, manifest audit, 44 unit tests, and two targeted Android emulator tests passed. The APK installed and cold-launched on the emulator. SHA-256 is `1c9ef9a9c2f6e7c86b2f3f6953c84d1f68f2866ff2ee6a1c9e907fc8fa8637bd`. The owner reported that Android requested a Play Protect scan and then flagged the APK as harmful. The owner requested that patch 31 be reverted. The isolated test source again matches the confirmed working baseline, and the exact original baseline APK was supplied for the next phone test. The owner confirmed that the baseline installed without an error. Patch 31 remains in the saved patches.

## One-at-a-time UI test · Patch 30

`../output/PureApps-Installer-1.6.0-test-patch-30-rating-title.apk` uses the confirmed working source through patch 28 with only patch 30 added. The rating popup title fits on one line. This fresh build matches the previously phone-confirmed rating-only APK byte for byte. The build, signature, alignment, manifest audit, 44 unit tests, and nine Android Home tests passed. The owner reported that Android requested a Play Protect scan and then flagged the APK as harmful. Patch 30 was dropped from the next isolated test. The APK and the earlier rating-only build that installed successfully match byte for byte, so the reason for the different results remains unconfirmed.

## Phone test APK with the nine simple UI changes

`../output/PureApps-Installer-1.6.0-test-simple-ui.apk` uses the phone-confirmed APK's source baseline through patch 28. It includes patches 30, 31, 34, 37, 40, 43, 45, 46, and 49. The checkout matches the tested source.

The Debug build, lint, 44 unit tests, and 13 focused Android emulator tests passed. The delivered file installed and cold-launched on the emulator. Signature verification, 16 KB ZIP alignment, and the manifest audit passed. The signing certificate and merged manifest match the phone-confirmed baseline. SHA-256 is `ecf324935cc20ee6bf35a684340bcb0173774dcf7273c5bf31630fa853cdc43b`. The owner reported that this simple UI APK installed successfully.

A fresh Gradle rebuild produced `../output/PureApps-Installer-1.6.0-test-simple-ui-r2.apk`. It is byte-for-byte identical to the first simple UI APK. The signature, ZIP alignment, and manifest audit passed. The owner reported a Play Protect block with this copy.

A separate clean build produced `../output/PureApps-Installer-1.6.0-test-simple-ui-fresh.apk`. It also matches the original simple UI APK byte for byte. Signature verification, ZIP alignment, and the manifest audit passed.

For phone testing without the nine UI changes, the owner requested the original `../output/PureApps-Installer-1.6.0-test-2026-12-03.apk`. This file matches the previously confirmed baseline byte for byte. The active UI source is preserved, and `../output/PureApps-Installer-nine-UI-patches-backup.zip` contains the nine patches verified against that baseline.

## Rollback of all 49 changes · 3 December 2026

This rollback returned the checkout to the source from before the first listed change. The rollback preserves earlier work and keeps the implementation history below.

`../output/PureApps-Installer-before-49-change-rollback.tar.gz` holds the complete source from immediately before the rollback. `../output/PureApps-Installer-49-feature-patches.zip` and `../.android-dev/rollback-49-feature-patches/` hold the 49 patches in implementation order. Patches 01–28 recreate the earlier working phone baseline. Patches 29–49 correspond to the previously tracked points 1–21. All patches applied one at a time in a clean copy, and the first 28 reproduced the known working baseline's app and core source.

The recovered source built successfully and passed 44 unit tests, 27 Home and Apps emulator tests, lint, and the manifest audit.

The phone test APK is `../output/PureApps-Installer-1.6.0-test-all-49-reverted.apk`. It matches the APK tested on the Android 16 emulator. Signature verification and 16 KB ZIP alignment passed. SHA-256 is `0ad8fcc58bbbdd8e7eefa4f88683f8a6a0f2680545476715c25dbddcc3b982b2`. Phone verification is pending.

## Phone test APK with changes 02–03 · 3 December 2026

After the owner reported a harmful-app warning on the build with changes 03 and 04, change 04 was reverted. `../output/PureApps-Installer-1.6.0-test-changes-02-03.apk` keeps the single-line rating title and centered Apps no-results message. Early scanning remains reverted. The app and test source exactly match the baseline with patches 02 and 03 applied. Patch 04 remains saved for later use.

The Debug build, lint, 44 unit tests, signature verification, ZIP alignment, and manifest audit passed. The exact delivered APK installed and cold-launched on the Android 16 emulator. All 11 focused Home and Apps tests passed. The manifest and signing certificate match the phone-confirmed rating-only APK. SHA-256 is `72870088b95c0b8ff4809074cca894a6e6a1ace5216838084e440c7e9a6ac35c`. Phone verification is pending.

## Phone test APK with changes 03–04 restored · 3 December 2026

`../output/PureApps-Installer-1.6.0-test-changes-02-03-04.apk` keeps the phone-confirmed one-line rating title from change 02. Changes 03 and 04 center the no-results message in Apps and apply the saved appearance before the first Home screen. Early scanning from change 01 remains reverted.

The build, lint, 44 unit tests, and 12 focused Android tests passed. Emulator cold starts displayed Home in the saved Dark and Light appearances even when Android used the opposite appearance. A new synthetic APK appeared only after both permissions were granted. The merged manifest and signing certificate match the phone-confirmed rating-only APK. ZIP alignment and the manifest audit passed. SHA-256 is `1634aeed4cdc9924bfbf4ac7591167a433335bdda7d5946380340b5953c75ae0`. The owner reported a Play Protect harmful-app warning with this build.

## Phone test APK with change 02 only · 3 December 2026

`../output/PureApps-Installer-1.6.0-test-change-02-rating-only.apk` restores the single-line “Rate PureApps Installer” popup title. Early APK scanning is reverted. Compared with the working source baseline, the only changed source files are the rating dialog and its Android test. The 21 numbered restoration patches are also stored in `../.android-dev/rollback-feature-patches/`.

The signed Debug build, lint, 44 unit tests, ZIP alignment, and manifest audit passed. The merged manifest and signing certificate match the working baseline. Only `classes8.dex` differs among the packaged entries. SHA-256 is `c3482a9884285c431b67031a7b6910bf3da3c3170e9c855137de2083496b6ca2`. The exact delivered APK installed and cold-launched on the Android 16 emulator. All nine Home tests passed, including the one-line title at 160% text scale. A new synthetic APK appeared only after both permissions were granted. The owner initially reported a successful phone installation. Their [latest phone retest](#play-protect-investigation-of-the-working-apk-and-patch-30) produced a harmful-app warning for this file.

## Phone test APK with changes 01–02 restored · 3 December 2026

The owner confirmed the original rollback APK installed successfully on their phone. `../output/PureApps-Installer-1.6.0-test-changes-01-02.apk` restores early APK scanning while Android’s Unknown sources permission is pending and the single-line rating popup title. Apply two numbered changes per phone-test build and record the phone result before moving on to the next pair.

The Debug build, lint, 44 unit tests, and nine Android rating and Home tests passed. On the Android 16 emulator, the Apps list stayed hidden until both permissions were granted. A synthetic APK entered the index after Files access was granted, while Unknown sources was still off. It appeared on Apps after the second grant without a loading indicator.

The delivered APK installed and cold-launched on the emulator. Signature verification, ZIP alignment, and the manifest audit passed. The APK uses the baseline app ID, version code, signing certificate, and merged manifest. SHA-256 is `5aae97879a15e873bb7fdf37cfd4cc632bb9f5b2f9c00001f3a9aa1c6b12becf`. The owner reported that Play Protect marked this APK harmful and blocked installation.

## Phone test APK with all 21 changes reverted · 3 December 2026

`../output/PureApps-Installer-1.6.0-baseline-test-2026-12-03.apk` is a byte-for-byte copy of the original APK the owner installed successfully from WhatsApp. Its SHA-256 is `6b232afc65415f95592bc5155093c95866c6eb2c197e915180c968705af669ba`. The APK passed signature verification, the manifest audit, 16 KB ZIP alignment, and installation and cold launch on the Android 16 emulator.

The local source is restored to the same baseline. The Debug APK and test APK builds, 44 app and core unit tests, and lint passed. All 100 Android tests passed on the exact delivered APK. All 154 entries inside the source rebuild match the original APK byte for byte, and the signing certificate matches. The complete APK files have different hashes because the ZIP containers differ. The delivered APK uses the exact original phone-test bytes.

`../output/PureApps-Installer-21-feature-patches.zip` contains one numbered patch per item above. All 21 patches applied in order to a disposable copy of the recovered source, and the app and Android test source compiled with the changes reapplied. Apply one patch and record the phone result before applying the next. `../output/PureApps-Installer-r6-source-checkpoint.tar.gz` preserves the complete source before this rollback.

The owner reported the same Play Protect warning after the cumulative r4, r5, and r6 rollbacks. The specific trigger remains unconfirmed.

## Phone test APK with early scanning reverted · 3 December 2026

`../output/PureApps-Installer-1.6.0-test-2026-12-03-r6.apk` waits for installation permission before starting a scan. The direct-download build also checks Files access for its device-wide scan. The APK uses the existing test identity and signing certificate, and its merged manifest matches r5. SHA-256 is `e47a93e88b7f47164e49c9e128a885dd3d53c6ada56c01d0b51bac1c2b271ddd`.

The Android 16 permission flow indexed a new APK with only Files access granted on r5. On r6 the new APK entered the index after both grants and appeared in Apps. The Debug build, app and core unit tests, lint, signature verification, ZIP alignment, manifest audit, and seven emulator tests passed. The owner reported the same Play Protect warning on the affected phone with r6.

## Phone test APK with App details loaded on demand · 3 December 2026

`../output/PureApps-Installer-1.6.0-test-2026-12-03-r5.apk` keeps file discovery, the basic Apps index, and APK version grouping. Opening App details loads the file location, folder shortcut, verified signer fingerprints, installed app permissions, and installed APK location as applicable. The background scan reads bounded manifest metadata. A large compressed bundle whose identity falls outside that preview limit remains listed and is inspected when selected. The index migrates version codes from earlier builds without using their cached App details. The permanent deletion rollback remains in this build.

Ten targeted emulator tests passed, including deferred details, older index migration, foreground scanning, and signature verification. A native install confirmed the Apps list still groups duplicate versions and shows the older copy. The Debug build, app and core unit tests, lint, signature, 16 KB ZIP alignment and manifest audit passed. SHA-256 is `9f5f03efd60a32b0ec4f445ed5cbbba3f3b4190ac234faee8b22f20461242111`. The owner reported that the affected phone still shows the same Play Protect warning with r5.

## Phone test APK with permanent file deletion reverted · 3 December 2026

`../output/PureApps-Installer-1.6.0-test-2026-12-03-r4.apk` removes the Apps long-press Delete file action, its confirmation and write-access picker, and the storage deletion implementation. The APK uses the existing test app ID, version, and signing certificate. Its SHA-256 is `9899e2b88bc7d0725625b3d8020f7defb100fc9625877016a20cedda018c5a64`.

The packaged code check confirmed removal of the deletion entry points. The Debug build, app and core unit tests, lint, signature verification, ZIP alignment, and manifest audit passed. Android 16 installed and cold-launched the exact delivered APK. Six emulator tests covered long press, the Apps and History dividers, the feedback chooser, APK version grouping, and Android uninstall confirmation. The owner reported the same Play Protect warning on the affected phone with r4. Removing permanent deletion alone did not clear the block.

## Play Protect comparison with the working APK

The owner retested the attached original December 3 debug APK through WhatsApp without a warning. Its SHA-256 matched the archived build record (`6b232afc65415f95592bc5155093c95866c6eb2c197e915180c968705af669ba`). The flagged APK matched the r2 and r3 hash. A fresh comparison with `apkanalyzer`, `apksigner` and Baksmali found matching merged manifests, signing certificates, app IDs, SDK settings and native libraries. The modified dependency classes were AndroidX resource-ID classes. Both APKs have an empty analytics site.

- Permanent APK deletion is the strongest candidate for review. This capability is new in the flagged APK. The confirmed Apps action deletes the selected archive directly using granted shared-storage access, or via `DocumentsContract.deleteDocument` when the Android document provider grants access. The direct path uses an in-app confirmation, while the build specification calls for system-backed confirmation.
- Earlier and broader metadata loading is a secondary candidate. The Apps scan now uses the existing storage grant to inspect nested APKs and cache signer fingerprints, version codes, install sources, installed APK locations and granted permissions for visible packages.
- The installer gateway and staged-file verification were identical in the disassembly. Both full-inspection paths use APK signature verification and the Android installer confirmation. The install-session changes include a local flag to show the reinstall success message. Feedback launches a user-selected email app. The remaining changes cover the Apps and History presentation, sorting, labels, search, and file grouping.

The comparison identifies the behavior added between the two tested files. Google’s generic [Play Protect warning](https://developers.google.com/android/play-protect/warning-dev-guidance#harmful-app-blocked) leaves the specific trigger unconfirmed.

## Rebuilt phone test APK · 3 December 2026

Running Gradle `assembleDebug --rerun-tasks` produced `../output/PureApps-Installer-1.6.0-test-2026-12-03-r3.apk`. The result is byte-identical to r2, with SHA-256 `70bd5cb781238eb2505bc12edb976aae9f68fc04ce14e28f5d6b5d29aca5ac18`. Signature verification, ZIP alignment, the manifest audit, and installation and cold launch on the Android 16 emulator passed. Play Protect review remains pending.

## Play Protect block on the r2 phone test APK

The phone showed “Harmful app blocked” for `PureApps-Installer-1.6.0-test-2026-12-03-r2.apk` opened from WhatsApp. The earlier test build opened from the same source without the warning, per the owner. The dialog gives a generic risk message. [Google’s warning guidance](https://developers.google.com/android/play-protect/warning-dev-guidance#harmful-app-blocked)

The flagged APK’s SHA-256 is `70bd5cb781238eb2505bc12edb976aae9f68fc04ce14e28f5d6b5d29aca5ac18`. Signature verification, ZIP integrity, 16 KB ZIP alignment, and the packaged manifest audit passed. Both APKs have the same merged manifest, Android Debug signing certificate, package ID, version code, and target SDK. The archive comparison found app code and resource changes. Native library entries matched, and the APK contained zero files with package archive extensions.

The exact r2 APK opened Android’s native confirmation for a selected synthetic APK on the AOSP Android 16 emulator. The emulator lacks Google Play services, so classification review is pending. Google’s appeal form asks for the VirusTotal hash of the exact submitted APK. [Play Protect appeal form](https://support.google.com/googleplay/android-developer/contact/protectappeals)

The appeal is pending authorization to share the APK and a contact address. The release configuration check also confirmed that this checkout lacks the approved production identity and signing setup. [VirusTotal submission and sharing details](https://docs.virustotal.com/docs/how-it-works)

## Updated phone test APK · 3 December 2026

The latest phone test build is `../output/PureApps-Installer-1.6.0-test-2026-12-03-r2.apk`. It includes the current workspace through the History row dividers. The package ID (`com.example.installer.debug`), version code (`10`), and signing certificate match the preceding test APK. Android 16 installed the delivered file with `adb install -r` and successfully launched it from a cold start.

The Debug APK and test APK builds, app and core unit tests, lint, signature, 16 KB ZIP alignment and manifest audit passed. SHA-256 is `70bd5cb781238eb2505bc12edb976aae9f68fc04ce14e28f5d6b5d29aca5ac18`.

All 109 tests in `ProductFlowTest`, `ProductHomeTest`, `ProductLibraryTest` and `ProductStartupTest` passed on the installed APK.

## History row dividers

Entries within each date group use the Apps divider style. The line starts at the app name and ends at the timestamp. At larger text sizes, the timestamp sits on a separate line at the trailing edge. Apps dividers render beneath their rows with the long-press menu available.

Eight emulator checks passed, including divider alignment in History with light and dark themes and larger text, Apps divider placement, and the long-press menu. The Debug build, app and core unit tests, lint, and the packaged manifest audit passed.

## Feedback opens the email chooser

Settings → Feedback opens Android’s chooser for email apps. The chosen app opens a draft addressed to `installer@pureapps.com`, where the user can write and send it. Returning from the email app restores Settings. [Android email intent guidance](https://developer.android.com/guide/components/intents-common#Email)

On Android 16, two synthetic email apps appeared in the chooser, and the selected app received the expected address. All nine `ProductHomeTest` checks passed. Gradle `assembleDebug`, `assembleDebugAndroidTest`, app and core `testDebugUnitTest`, and `lintDebug` passed, along with the packaged manifest audit.

## Delete a package file from Apps (Reverted)

Long-press an available package file, tap Delete file, and confirm the named file. A confirmed deletion removes the archive from storage and updates Apps, including saved shortcuts for that source. The direct storage path validates the current file against the displayed file. For documents that need write access, the Android picker requires selection of the same document and the provider must support deletion. [Android storage access guidance](https://developer.android.com/training/data-storage/shared/documents-files#delete-file)

On Android 16, the native install and delete flow showed that Cancel preserved the APK and Delete removed it from storage while preserving the installed app and a neighboring APK. Five targeted emulator tests passed, including checks for changed files and saved shortcuts. The Gradle `assembleDebug`, `assembleDebugAndroidTest`, app and core `testDebugUnitTest`, and `lintDebug` tasks passed, along with the packaged manifest audit. Picker reauthorization remains unverified on-device.

## System badge

The Apps list labels system apps System. Both emulator checks passed, covering the settings toggle and badge placement on narrow screens. Gradle `assembleDebug` and `assembleDebugAndroidTest` and the packaged manifest audit passed.

## Apps action colors

Apps uses green text for Install and the theme's red for Uninstall on transparent buttons. Both labels exceed 4.5:1 contrast against the page background in light and dark themes. The light-theme emulator preview showed both colors, and the two Apps layout tests, Gradle `assembleDebug` and `lintDebug`, and the packaged manifest audit passed.

## Duplicate APK versions in Apps

After installation, Apps keeps one readable APK per package ID and Android version code. Unavailable copies for installed packages are hidden. Older APKs show an Older version tag and keep the Install action, which opens Android confirmation.

On Android 16, installing one of two identical APKs with an older APK alongside them produced three Uninstall actions before the fix. The updated list showed one Uninstall action and one Older version row with Install. Tapping Install opened Android's confirmation for the older APK. Nine selected emulator tests passed, including a saved entry with expired access and a separate XAPK for the same version. The Gradle `assembleDebug`, `assembleDebugAndroidTest`, app and core `testDebugUnitTest`, and `lintDebug` tasks passed, along with the packaged manifest audit.

## APKM file icon

APKM files use a folded-page vector with APKM lettering. The Android 16 emulator showed the new icon on both the Apps row and App details for an APKM fixture. The two selected icon and format-filter tests, the Debug build, unit tests, lint and the packaged manifest audit passed.

## Installed app source

Apps shows the install source alongside an installed app’s size and date. App details shows the same source under Installed from. The Apps index caches Android’s reported source for installed packages, including those with a matching local archive. Source labels distinguish Google Play, APK files, other stores and unknown sources.

On Android 16, a native install from a local APK showed APK file on both screens. The UI and cache regression tests used simulated Google Play attribution. All 29 selected emulator tests, the source classifier unit test, the Debug build, lint and packaged manifest audit passed.

## Return to Apps search from App details

Opening a result keeps the Apps search query and list position saved. Back restores the filtered list with the search field ready to edit and the keyboard dismissed.

All five selected `ProductLibraryTest` checks passed on Android 16, including exact scroll position after returning and editing the restored query. A native Back action from a real APK’s App details also restored the query and matching row. The Debug build, unit tests, lint and packaged manifest audit passed.

## Search match counts

Apps search, format filters and folder search show matching package rows directly. Empty results still show “No matching files” where applicable.

The previous build reproduced the numbered label in Apps and folder search. All five selected `ProductLibraryTest` checks passed on the Android 16 emulator, including the centered empty state. The Debug build, unit tests, lint and packaged manifest audit passed.

## App details after an Android rejection

When Android rejects an APK as invalid or refuses a downgrade, PureApps records the failed attempt in History and returns to the original App details review. The Install or Reinstall button is available for another user-initiated Android confirmation. Restored sessions reopen the saved package selection when it remains available.

On the Android 16 emulator, `uiautomator` reproduced the old rejection screen for `INSTALL_FAILED_INVALID_APK` and `INSTALL_FAILED_VERSION_DOWNGRADE`. The updated build restored Install and Reinstall respectively, and both buttons opened native confirmation again. All 26 selected startup and App details tests passed, along with the Debug build, unit tests, lint and packaged manifest audit.

## Reinstall completion message

PureApps Installer keeps a local record of Min SDK and the earliest known installation date for apps the user inspects, installs, or uninstalls. It matches records using the package ID and signing fingerprints. The verified APK details can display both fields while the app is uninstalled and after a fresh install. Clear History also clears the retained records.

Verified with Android's native uninstall and install dialogs on an API 36 emulator. Both fields remained visible immediately after uninstalling and after restarting PureApps. Android reported a new installation time for the fresh install, while the retained original timestamp in PureApps stayed the same. The Debug build, 49 unit tests, lint, manifest audit, and two focused emulator UI tests passed.

App details retains the installed app's Min SDK and First installed date through an in-place reinstall. When Android returns incomplete package information, the review uses the last known values for that package. Fresh Android values and granted permissions take precedence when available.

Ran the Debug build, 47 unit tests, lint, the packaged manifest audit, and three focused review UI tests. The API 36 emulator reinstalled a synthetic APK through Android's confirmation. Min SDK and First installed matched before reinstall, after reinstall, and after restarting PureApps Installer and reopening App details.

PureApps shows “Reinstall complete” after Android reports a successful reinstall and the installer records the result. The active session remembers that it was a reinstall, so the completion message can also be delivered after the app restores the session.

On the Android 16 emulator, `uiautomator events` captured the completion toast after confirming a native reinstall. Cancel returned to App details without a completion toast. The previous build completed the same reinstall without announcing it. All 24 selected startup and reinstall tests, the Debug build, unit tests, lint and packaged manifest audit passed.

## Play Store and Share icons during Reinstall

App details keeps the Play Store and Share icons in place as a reinstall moves from review through preparation, Android confirmation and installation. The actions become available again when the app returns to review.

The previous build failed the header visibility check at the start of Reinstall. All five selected `ProductFlowTest` checks passed on the Android 16 emulator, including checks of both icons’ positions and disabled states during reinstall. The native confirmation test checked that the icons were available after both canceling and completing a reinstall. The Debug build, unit tests, lint and packaged manifest audit passed.

## Installed base APK location

App details now shows the base APK path reported by Android for Play Store apps. Installed-only entries show it under File location. Entries with a local archive show its folder separately from Installed APK location. Tapping the base APK opens the full path and the Copy path action. The Apps scan caches the path, and older indexes obtain it from Android when opening details.

The previous build reproduced a missing location in both the UI and the first cached review state. All 28 selected `ProductFlowTest` and `ProductStartupTest` checks passed on the Android 16 emulator using simulated Play Store attribution and the installed APK path reported by Android. The Debug build, unit tests, lint and packaged manifest audit passed.

## Reinstall for Play Store apps

App details keeps Open and Uninstall available while checking a local archive for a Play Store app. Reinstall appears only after the archive passes verification and matches the installed app. The installed-only view opens without Reinstall when the local archive is missing required split files.

The emulator tests reproduced the initial Reinstall button and verified the first review frame, the verified-archive action and the cached Play Store source. All 28 selected `ProductFlowTest` and `ProductStartupTest` tests passed. A native base-only split fixture also opened the installed-only details. The emulator image lacks Google Play, so the source-specific tests used simulated Play Store attribution. The Debug build, unit tests, lint and packaged manifest audit passed.

## Permissions expansion scroll

Expanding Permissions in App details scrolls just far enough to reveal the first two granted permissions once the section opens. The Android 16 emulator test reproduced a clipped second row on the previous build and verified both rows fit in the viewport after tapping the heading. All three targeted `ProductFlowTest` permission checks, the Debug build, unit tests, lint and the packaged manifest audit passed.

## Preloaded App details (Reverted)

The background Apps scan stores file locations, folder shortcuts, certificate fingerprints and installed-app permission details in the private Apps index. Unchanged archives reuse their saved metadata by size and modification time. Installed permission grants are refreshed from Android during the scan. App details can show the indexed fields immediately while the existing package verification prepares the install or uninstall action.

On the Android 16 emulator, the regression reproduced a missing folder shortcut on the previous build. `ProductStartupTest` checks the first details state for an installed APK, permission and version details restored from the index, and signing details from both stored and compressed bundles. `adb shell input` and `uiautomator` confirmed that a cached bundle opens the native installer, installs successfully and returns to App details with Reinstall. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Saved appearance on cold launch

The launcher restores the saved appearance before loading the Apps index. The first app frame uses the selected theme for Home, the window background and the system bar icons.

On the Android 16 emulator, `adb shell am start -W` confirmed cold launches with Dark selected on a light system and Light selected on a dark system. The `adb shell screenrecord` captures showed Home in the saved theme from its first appearance. The startup regression failed on the previous build and passed on the fix. All 31 `ProductHomeTest` and `ProductStartupTest` tests passed through `adb shell am instrument`. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Centered no-results message in Apps

Apps centers “No matching files” below the search and filter controls when a search or format filter returns zero results.

All 25 `ProductLibraryTest` tests passed on the Android 16 emulator, including the centered message for both search and format filters. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Single-line rating prompt title

The rating popup fits “Rate PureApps Installer” to the available width on a single line. It sizes the title independently of the message and buttons.

All nine `ProductHomeTest` tests passed on the Android 16 emulator, including the full title fitting on one line at 160% font scale and the rating flow from both Home and Settings. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Preload Apps during permission setup (Reverted)

Granted file access starts the device scan and allows the private Apps index to load and save while Android’s Unknown sources permission is pending. The permissions screen remains visible until both grants are in place. Apps can then show the scan results already available as the scan finishes in the background.

On the Android 16 emulator, `adb shell input` and `uiautomator` followed both Android settings screens with a new sample file. The old build left the file unindexed while Unknown sources was off. The updated build indexed the file with that permission still off, then showed it on Apps without a loading indicator when installation access was granted.

All 23 selected `ProductStartupTest` and `ProductLibraryTest` tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Consolidated phone test APK · 3 December 2026

An isolated offline rebuild from the December 3 source snapshot produced the same APK byte for byte. The fresh file is at `../output/PureApps-Installer-1.6.0-test-2026-12-03.apk` and has SHA-256 `6b232afc65415f95592bc5155093c95866c6eb2c197e915180c968705af669ba`. Gradle assembled the debug APK and passed all 44 app and core unit tests. The APK passed signature, ZIP alignment and manifest checks, then installed and cold-launched on the Android 16 emulator.

The updated device-access APK is `../output/PureApps-Installer-1.6.0-test-2026-12-03.apk`. It includes the current workspace changes through the gray Installing buttons. Its package ID (`com.example.installer.debug`), version code (`10`), and signing certificate match the earlier local test build. `adb install -r` accepted the exact output file on Android 16, and `adb shell am start -W` reported a successful cold launch.

The `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` build, `apksigner verify`, `zipalign -c -P 16 4`, and packaged manifest audit passed. SHA-256 is `6b232afc65415f95592bc5155093c95866c6eb2c197e915180c968705af669ba`.

All 100 `ProductFlowTest`, `ProductHomeTest`, `ProductLibraryTest`, and `ProductStartupTest` tests passed on the installed APK using the Android 16 emulator.

## Gray Installing buttons with an animated spinner

Install and Reinstall show the same disabled gray Installing state with a leading animated spinner. Both keep their button dimensions during the handoff to Android. Five `ProductFlowTest` tests passed on the Android 16 emulator, including checks of the gray fill, spinner position and animation, and disabled taps. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Last updated date in App details

App details labels the modification date Last updated and places it immediately after First installed when both dates are available. The six selected App details tests passed on the Android 16 emulator, including the horizontal order and Added date preference. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Immediate App details for uninstalled packages

The Apps scan saves bounded version and minimum Android hints with the file size and dates. App details uses those hints on its first render and fills in verified information in place. An Install tap during inspection shows Installing at the same position and queues one request. Android presents confirmation after the package passes verification. Bundles that need separate consent still present that choice first.

On Android 16, `adb shell input` opened App details for an uninstalled APK and tapped Install shortly afterward. The app's private scan index contained the package version and minimum SDK. Android presented one confirmation and Cancel returned to App details with Install available.

All 25 selected `ProductStartupTest` and `ProductFlowTest` tests passed, including manifest previews, the queued Install action, the disabled Installing button, rejection of invalid packages, and separate consent for extra data. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Faster Android install confirmation from Apps

Tapping Install in Apps opens App details with the disabled Installing button immediately. Local bundles stage the APK payloads directly from the archive. An immediate install reuses the verified, read-only private snapshot when its file identity and change time match. Any change falls back to the full digest check.

On the Android 16 emulator, `adb shell input` and the `wm_activity_launch_time` event measured the time from tapping Install until Android drew its confirmation. The same 96 MiB APK improved from 1,515 ms to 1,282 ms. The same 320 MiB APKS improved from 1,448 ms to 722 ms. Cancel restored Install on App details for both. Confirming the APKS installed the disposable fixture and returned to App details with Reinstall.

The 23 selected `ProductStartupTest` and `ProductFlowTest` tests passed, including first-frame Installing and rejection of a modified staged APK with its original size and a restored modification time. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Faster Android uninstall confirmation for local bundles

Local APKM, APK+, and APKS bundles use the same in-place archive inspection as XAPK on the Apps page and in App details. PureApps stages the APK payloads for verification before handing off to Android.

On Android 16, `adb shell input`, `logcat` activity timestamps, and `uiautomator` measured 3,708 ms before and 221 ms after from tapping Uninstall on the same 320 MiB APKS to the native uninstaller resuming. App details handed off in 152 ms on the updated build. Android Back canceled the uninstall and kept the fixture installed. An APKM with a conflicting signer stayed in Apps and showed the mismatch.

The 19 selected `ProductStartupTest` and `ProductLibraryTest` tests passed, including the local APKS verification and the system-app restriction. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Settings action group

The Settings help and feedback card lists Rate, Share, Help, and Feedback in order. The four actions use the same row alignment and fill the card width.

All eight `ProductHomeTest` tests passed on the Android 16 emulator, including row order and each of the four actions. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Feedback form Send button

The feedback form shows a disabled Send button and lists `info@pureapps.com` as the interim contact. The topic and details fields remain available. In-app delivery and the sent confirmation are deferred until the mail service is connected. Show confirmation after the service accepts the request.

All eight `ProductHomeTest` tests passed on the Android 16 emulator, including the feedback form with both fields filled in. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Separate cards for Help topics · 3 December 2026

Package files, Installation, and Apps and history have separate rounded cards with shaded headers and inset question dividers. Questions open one at a time and keep their full-width tap targets.

The Android 16 emulator verified the three headers, expanding and collapsing answers, preserving the open answer during activity recreation, and the shared permission rows. All 11 selected `ProductHomeTest` and `ProductFlowTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Show installed apps · 3 December 2026

Settings uses the Show installed apps switch, which defaults to on. Existing visibility preferences carry over. Switching it off hides installed apps, and the Apps empty state points to the new switch label in English and Arabic.

The Android 16 emulator verified that the switch was on with no saved preference and that switching it off survived a cold relaunch. All 33 `ProductHomeTest` and `ProductLibraryTest` emulator tests passed, including hiding and restoring installed rows. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Apps opens at the top · 3 December 2026

Apps opens at the top after launch and when selected from another tab. A scan that inserts files above the first visible row keeps the start of the list in view. Back from App details preserves the current scroll position.

The Android 16 emulator reproduced both scroll jumps in the previous build. After the fix, the newest sample archive was visible after returning through Home and after an `adb shell am force-stop` and cold launch. All 42 `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Help under Settings · 3 December 2026

Removed the Help buttons from Home and the first-run welcome screen. Settings opens the offline Help page.

Android 16 tests reproduced both buttons on the old build and verified their removal. They also opened Help from Settings, checked its expandable answers across recreation, and returned to Settings. All eight `ProductHomeTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Plain Rate and Settings icons on Home · 3 December 2026

The Home header draws the Rate and Settings icons directly on the header background.

The Android 16 emulator test detected the gray surface on the old build and verified that the background beside each icon matched the header after the change. The test also tapped both actions. All eight `ProductHomeTest` tests passed, along with the packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug`.

## Full product name in app copy · 3 December 2026

English and Arabic app copy uses PureApps Installer in ratings, permissions, help, history, installer messages, and the analytics notice. The README and current product and release copy use the full product name as well.

`aapt dump --values resources` verified the English and Arabic strings in the packaged Debug app. All 55 `ProductHomeTest`, `AnalyticsChoiceTest` and `ProductFlowTest` emulator tests passed, including the rating dialog. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Remember the Apps file format filter · 3 December 2026

PureApps saves the selected file format across restarts. The filter stays applied when no files match, and All files clears it. The filter menu offers the formats currently represented in Apps.

On Android 16, `adb shell am force-stop` and `uiautomator` verified that XAPK remained selected after a cold launch and excluded a separate APK. Switching to All files restored both files and survived another cold launch. The regression test verified that the selection survived the last matching file disappearing and applied again when it returned. All 23 `ProductLibraryTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Close Apps search after opening App details · 3 December 2026

Opening App details from Apps closes the search box and clears its text. Returning to Apps shows the list without the previous search term.

The Android 16 regression reproduced the restored search box and query on the old build. On the updated build, the test opened a matching app, returned from details, and verified that the search box was closed and both original rows were visible. All 23 `ProductLibraryTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Home storage overview and directory browser · 4 December 2026

Home provides Browse apps, Browse directory, and direct file selection. It shows visible installed user-app count and package-file sizes, the largest measured app, and installer-file count and size from shared storage. Installed app sizes cover base APKs and split APKs. App data and cache are outside the total. Installed app figures can load before Files access is granted. Installer-file figures use the existing shared-storage scan.

The directory browser lists shared storage locations and their readable folders on builds with Files access. Builds without shared-storage access ask Android for a folder grant and then list that folder and its subfolders inside the app. Parent navigation and returning from package review preserve the directory. The browser lists supported installer files and opens package content through the existing review and install flow.

The Debug build, 50 unit tests, lint, packaged manifest audit, and 12 focused API 36 emulator tests passed. The managed-folder tests cover nested document providers and reject a different tree. Release verification stopped at the project's existing owner branding and signing configuration check.

On the API 36 emulator, Home showed installed-app figures before Files access. Browse directory stayed in PureApps Installer while permission was pending. After granting access, the browser navigated four levels, skipped an unrelated text file, and opened Android's native confirmation for a synthetic APK. Canceling the prompt and pressing Back restored the directory. Home displayed the installer storage figures after the scan.

## Independent APK versions in Apps · 4 December 2026

Apps keeps each available, complete archive as a separate row, including multiple files with the same package and version. The current install has one Uninstall action. Apps uses the archive recorded for the current install when available. When the app came from a store, or its recorded archive is gone, an available installed-app row represents it. Where Android reports an installed version without a recorded archive or known store, a stable matching row represents it. System apps retain their Uninstall restriction.

Other files keep Install in Apps and on their App details screen. Android version code comparison shows Old or Newer next to the filename. Same-version copies show Install without a version badge. After removal, the remaining files all offer Install.

Built with `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug`. The Debug manifest audit, 50 unit tests and six focused Android 16 emulator tests passed. The grouping regression reproduced missing duplicate rows on the previous build.

On Android 16, installed one of two same-version APKs alongside an older and a newer file. Apps gave the selected file the single Uninstall action, kept the same-version copy available with Install, and displayed both version badges. A native update moved the Uninstall action to the newer file. Native uninstall restored Install on all four files.

## Install source in App details · 4 December 2026

Apps rows show size and date. App details keeps Installed from and shows Google Play or the recorded file format, including APK, XAPK, APKM, APKS and APK+. A successful install records the inspected format in the local installer journal. On later launches, the app uses that journal entry when Android attributes the install to PureApps Installer and the installed package's update time matches the operation. Older entries can supply the format from the recorded filename. Android file installs without a matching format use Package file.

Built with `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug`. The packaged Debug manifest audit, 50 unit tests, and four focused API 36 emulator tests passed. The Apps regression first reproduced the source label on the previous build. The details tests cover Google Play, APK and the three requested bundle formats.

A synthetic APKM installed through Android's native confirmation on the API 36 emulator. After removing the original archive and restarting, the installed app's Apps row omitted the source and its App details still showed APKM file.

## Hide incomplete package files in Apps · 4 December 2026

Apps hides unavailable installer files and downloads it identifies as missing required APK parts, whether or not the app is installed. The scan checks package manifests for standalone splits, missing base APKs, and required split dependencies. An installed app with a launcher can still appear with its installed-app actions. If full inspection later identifies missing parts in an indexed download, Apps hides that file for the current device configuration until the file changes.

On the API 36 emulator, Apps hid a standalone base requiring splits, a standalone split, a base-only APKM, an APKS without a base, and an XAPK without APKs. A complete APK and APKM remained visible with Install, and the installed test app retained Uninstall. The Debug build, 49 unit tests, four focused emulator tests, lint, and the packaged manifest audit passed.

## Installed app details with incomplete installer files · 3 December 2026

For Play Store apps, complete downloads with a different version use their own filenames and installer actions. If a standalone APK declares required splits and the installed Play Store app already has a launcher entry, Apps shows that installed entry instead of duplicating it with the incomplete APK. A pending installed-app preview hides cached archive certificate details.

Verified on the API 36 emulator using a synthetic Play Store-attributed split app, an older base-only APK, and a complete older APK. The installed row opened with Open and Uninstall and no certificate. The complete older archive displayed Old and Install under its filename. The incomplete archive did not appear in Apps. The Debug build, unit tests, lint, manifest audit, and four targeted emulator tests passed.

When an Apps row points to an installed package and its saved installer is missing required APK parts, App details reads the installed app’s metadata from Android. Directly opening the incomplete installer still reports the missing parts.

On Android 16, a synthetic app was installed with its matching split via `adb install-multiple`, then its base APK alone was copied to Downloads. `adb shell input` and `uiautomator` reproduced the missing-parts screen on the old build. The updated build showed the installed version, Open and Uninstall, and selecting the same incomplete APK directly still reported missing parts. All 39 `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## System app actions · 3 December 2026

PureApps hides Uninstall for system apps in Apps and App details. The App details header omits Share and Play Store for system apps. Open is available for apps with a launcher, and a verified compatible installer can offer Reinstall.

Android 16 emulator tests reproduced the old Uninstall controls and verified the updated Apps and App details with Android Settings. The tests checked that the uninstall confirmation was rejected for Settings and exercised a synthetic system app with a compatible installer. All 85 `ProductFlowTest`, `ProductLibraryTest` and `ProductStartupTest` tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## System app badge beside the name · 3 December 2026

The Apps page places the System app badge to the right of the app name. Long names can use two lines beside the badge.

An Android 16 regression reproduced the old badge position and verified side-by-side alignment for short and long names at 320 dp. All 22 `ProductLibraryTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Start Apps search at the top · 3 December 2026

Opening Search returns the Apps list to the top and focuses the search field. Editing the search term returns the filtered list to its first result.

The Android 16 regression used 48 files and reproduced the retained scroll position on the old build. The updated test verified the first row after opening Search and the first match after editing the term while scrolled. All 21 `ProductLibraryTest` emulator tests passed, including the search animation and autofocus checks. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Long versions in App details · 3 December 2026

The Version field uses its allotted width in the horizontally scrolling detail row. Long values stay on one line and end with an ellipsis. Tapping a shortened value opens a dialog with the full, selectable version.

On Android 16 at 320 dp, the focused test reproduced the shift in App size with `2.0.4-ForGoogleAndroidDevices` on the old build. The updated test verified the fixed position, single-line ellipsis and full value in the dialog. All 65 `ProductFlowTest` and `ProductLibraryTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Immediate Share and Play Store actions · 3 December 2026

App details can open Google Play as soon as the package ID is known and share the original installer as soon as it has read access. For installed apps with a recorded Google Play install source and no local installer, Share opens Android’s share sheet with the store link. The Apps cache retains installation source for this decision.

The Android 16 regression reproduced both missing actions during inspection on the old build. The updated tests verified that the header actions were visible and enabled during inspection, that early Share handed off the original file, and that a simulated Google Play install immediately offered its listing link. All 89 `ProductFlowTest`, `ProductLibraryTest`, `ProductHomeTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

A touchscreen check with `adb shell input`, `uiautomator` and `dumpsys activity` confirmed that the header Share icon opened Android’s share sheet for a synthetic APK.

## App details action dividers · 3 December 2026

Removed the horizontal rules above and below the App details action buttons.

On Android 16, `uiautomator` and `adb exec-out screencap` identified the Install button and measured three divider-pixel rows in each gap before the change and zero in both gaps after it. All 44 `ProductFlowTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Play Store icon in App details · 3 December 2026

App details shows the Play Store icon just before Share in the header when the selected package’s identity is known. The icon opens that package’s Google Play listing. Share stays at the far right when an installer file is available.

The focused Android 16 test reproduced the missing header icon on the old build and verified the new icon’s position and actions at 320 dp. All 88 `ProductFlowTest`, `ProductLibraryTest`, `ProductHomeTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

A touchscreen check used `adb shell input`, `uiautomator` and `dumpsys activity` to tap the icon beside Share. The browser fallback opened the Google Play address for the synthetic APK’s exact package ID.

## APKM, APK+ and APKS in Apps · 3 December 2026

Apps discovers APK, XAPK, APKM, APK+ and APKS files on allowed storage, regardless of extension case. APK+ archives use the existing checks for ZIP-based split APK bundles. Filters offer only formats represented in Apps and return to All files when a refresh removes the selected format. Standalone installed apps appear under All files.

The discovery unit test reproduced the missing extensions and then passed. Android 16 tests verified that the chips appeared, disappeared and filtered rows as the list changed. All 50 `ProductLibraryTest`, `PickerFolderReaderTest`, `ProductStartupTest` and `ProductHomeTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

A touchscreen check used `adb shell input`, `uiautomator` and `adb shell pm list packages` with disposable mixed-case fixtures. The device scan identified all three formats and their package IDs, skipped a `.apk+.zip` lookalike, and opened Android’s install confirmation for each bundle. Android installed the APK+ fixture after confirmation.

## Smoother Apps scrolling · 3 December 2026

Apps reuses file metadata formatting and lazy row content as items come into view. Installed app names use a single text layout and the scrollbar caches fixed dimensions. During background refresh, the Apps page uses the completed scan to determine whether previously selected device files are still listed. File actions continue to validate availability when tapped.

On Android 16, `adb shell cmd input swipe` and `adb shell dumpsys gfxinfo` measured three passes over 57 synthetic rows on each build. The median 90th-percentile frame time went from 101 ms to 81 ms and the median share of janky frames went from 83% to 64%. Slow frames were still visible on the debug emulator. Physical-device performance remains unverified. All 43 `ProductHomeTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Prepare Apps from Home · 3 December 2026

With both permissions granted, PureApps restores the last completed Apps list on launch and checks shared storage in the background from Home. Opening Apps can show the saved list while automatic refresh adds or removes files. The first uncached scan and manual Reload still show their progress indicator. The disposable index is stored privately outside Android backup.

On Android 16, the focused tests verified that a fresh launch displayed cached entries without a spinner, found newly added files and dropped removed files, and retained the loading state during the first uncached scan. A native cold-launch check verified through `uiautomator` and the private index that Home refreshed both additions and removals before Apps opened. All 43 `ProductHomeTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Updated phone test APK · 3 December 2026

The updated device-access test APK is `../output/PureApps-1.6.0-test-2026-12-03.apk`. The `:app:assembleDebug` build, `apksigner verify`, `zipalign -c -P 16 4` and the packaged manifest audit passed. The package ID, version code and signer match the previous phone test APK. `adb install -r` accepted the exact delivered file on Android 16 and the app launched successfully. SHA-256 is `a553edd392321401b02a6ed0fe51b96169f26cb448b599fea0fbf374b02f96e5`.

## Package sharing from App details · 3 December 2026

Removed package sharing from the Apps rows and the wide Apps preview. The far-right Share icon in App details opens Android’s share sheet when the original installer file is available.

The focused Android 16 regression checked available installed and uninstalled archives and verified that an app without an installer file has no Share action. A touchscreen check used `adb shell input`, `uiautomator` and `dumpsys activity` to open Android’s share sheet for a synthetic APK from the App details header. All 42 `ProductLibraryTest`, `ProductHomeTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## App logos and inline versions in History · 3 December 2026

History shows the app icon beside its name and places the version immediately after the name. New records save a bounded 48-pixel icon when Android provides one. Uninstall captures the installed version and icon before opening Android’s confirmation. Older entries can load the current icon for an installed package. Entries with no available logo use the outcome icon.

On Android 16, the focused tests verified inline version placement, rendered a saved logo for a removed package and checked the fallback icon’s alignment. A disposable app installed and uninstalled through Android showed version 7.1.1 on both History rows and kept both logo snapshots after restarting PureApps. All 67 `ProductFlowTest`, `ProductHomeTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## History includes confirmed uninstalls · 2 December 2026

The page heading is History. A successful uninstall through PureApps appears in the same dated list as installation results. The entry uses the app name and “App uninstalled” with a trash icon. Cancel and failed removals add no entry. The centered empty state and Clear history copy cover both kinds of records.

On Android 16, `adb shell input` and `uiautomator` verified that Cancel left the disposable app installed without adding a record, while OK added exactly one dated uninstall entry that survived a restart. The journal unit test verified mixed install and uninstall persistence and duplicate-result handling. All 66 `ProductFlowTest`, `ProductHomeTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Apps input lock during manual reload · 2 December 2026

The Apps screen ignores taps on rows, header actions and bottom tabs while a manual reload spinner is visible. Screen readers get the loading status during the scan, and input resumes as soon as the spinner clears.

On Android 16, the old build opened App details from a tap during reload. A touchscreen check using `adb shell cmd input tap` and `uiautomator` confirmed that the updated build ignored taps on an app row, Search and History during reload, and accepted a normal tap afterward. The focused test also checked Install, Filter and repeated Reload taps. All 42 `ProductLibraryTest`, `ProductStartupTest` and `ProductHomeTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Spinner in the Reinstall button · 2 December 2026

Reinstall uses the existing rotating spinner beside “Installing” in the same disabled button while PureApps prepares the package, waits for Android confirmation and installs. The same behavior applies to Reinstall without extra data. The button keeps its place even when its original label wraps.

The Android 16 focused tests verified the spinner during queued inspection, preparation, confirmation and installation. They checked button bounds and disabled taps at 320 and 390 dp. A disposable APK returned to App details with Reinstall enabled after both Cancel and a completed native reinstall. All 76 `ProductFlowTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Uninstall completion animation · 2 December 2026

Once Android returns a successful uninstall result, PureApps shows its rotating progress indicator with “Finishing uninstall…” while it refreshes the current screen. The confirmed result also clears stale installed-app information for the removed package. Cancel returns without showing the indicator.

On Android 16, `adb shell input`, `uiautomator` and `screenrecord` verified Cancel and OK with a disposable emulator app. The app stayed installed on Cancel and was removed on OK. Video frame analysis detected the spinner moving over 28 frames after OK and zero spinner frames after Cancel. All 41 `ProductStartupTest`, `ProductLibraryTest` and `ProductHomeTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Faster native uninstall handoff · 2 December 2026

Apps can confirm that a local APK is identical to Android’s installed copy without staging it again. For a local XAPK, PureApps reads the bundle in place and snapshots only its APK payloads, including when opening details for an installed app. Package and signer verification still protect the handoff to Android’s confirmation.

On Android 16, `adb shell input`, Android activity timestamps from `logcat` and `uiautomator` verified the handoff and Cancel. For the same 320 MiB XAPK, the system uninstaller resumed in 1,612 ms before the change and 148 ms after it. App details handed off in 58 ms. The conflicting-signer fixture stayed in Apps and showed the mismatch. All 74 `ProductFlowTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Apps row long presses · 2 December 2026

Holding an installed app or an installer file on the Apps page and releasing leaves the user on the same list. A regular tap opens App details, where tapping a shortened filename can still show its full name.

The Android 16 focused emulator test reproduced the old Source file popup. A touchscreen check using `adb shell input` and `uiautomator` verified that a long press followed by release stayed on Apps for an installed app and an uninstalled APK, and a regular tap opened App details for both. All 19 `ProductLibraryTest` and selected `ProductFlowTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Centered empty Installation History · 2 December 2026

The empty History message, illustration and description are centered in the space between the page heading and the bottom tabs. Populated History continues to list records from the top.

The focused Android 16 emulator test detected the old top-aligned position and passed with the centered layout at 320 dp. All 50 `ProductFlowTest` and `ProductHomeTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Bottom-tab touch highlight · 2 December 2026

The bottom tabs switch without the gray touch highlight. The selected tab still has a green marker, and tabs still expose their selected state and keyboard focus.

An Android 16 touchscreen check used `adb shell input swipe`, `adb exec-out screencap` and `uiautomator` to compare the tab background during six presses and verify selection on release. The old build showed an intermittent gray highlight. The updated build showed no background change in the sampled area on any press. All 39 `ProductHomeTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Smooth Apps search opening · 2 December 2026

The Apps search box expands and fades in while the list moves with it. Opening the keyboard keeps the spacing above the list steady, and Search still receives focus automatically.

On Android 16, the focused regression reproduced the immediate row jump on the old build and verified intermediate movement on the updated build. A touchscreen check using `adb shell input` and `uiautomator` confirmed autofocus, filtering, closing Search, and stable positions for the field and first row as the keyboard was hidden and shown. All 39 `ProductLibraryTest`, `ProductStartupTest` and `ProductHomeTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Shorter permission headings · 2 December 2026

App details uses concise localized names for common Android permissions. When an unmapped label is too wide, it uses the readable permission ID suffix if that is shorter. The full permission ID remains under the heading.

The Android 16 focused test checked compact headings at 320 dp without ellipses, including Foreground data sync, Selected photos and videos, and a shortened custom heading. All 41 `ProductFlowTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Permissions heading taps · 2 December 2026

The Permissions heading in App details expands and collapses without a gray tap highlight.

An Android 16 screen capture check verified that the heading stayed clear through three taps that expanded and collapsed the list. All 49 `ProductFlowTest` and `ProductHomeTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Responsive installed-app actions in App details · 2 December 2026

Open, Reinstall and Uninstall respond as soon as App details shows a recognized installed package. Open launches the installed app immediately. A Reinstall or Uninstall tap made during inspection waits for a verified match to the selected installed package, then follows the normal Android flow. The screen accepts one pending action, and Back cancels it.

The Android 16 checks verified the initial button positions, early Open, cancellation on Back, a deferred uninstall effect for the verified package, and a deferred reinstall reaching Android’s native confirmation. The reinstall was canceled in Android. All 71 `ProductFlowTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Immediate Install button in App details · 2 December 2026

For an uninstalled APK or XAPK, App details shows the Install button as soon as the screen opens. The button stays disabled during package verification and enables in place when verification succeeds.

The Android 16 regression verified that APK and XAPK details each show the button during inspection at the same position as the enabled button, with no progress bar in that area. A native check opened Android’s installation confirmation and verified that canceling returned to App details with Install enabled. All 55 `ProductFlowTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Loading indicator for the first Apps scan · 2 December 2026

Apps keeps the animated spinner visible through the initial scan, including while it displays partial batches. The spinner disappears when the complete results are published. After the first scan completes, automatic refreshes continue in the background and manual refreshes retain their spinner.

On Android 16, the first-scan regression reproduced the premature dismissal on the old build. The updated build kept loading through partial results and cleared it after all 96 synthetic files were listed. All 30 `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Granted checkmark in Apps permissions · 2 December 2026

When one of the required Apps permissions is granted, its row uses Installation History’s circular checkmark. It sits at the leading edge, centered beside the heading and description.

The Android 16 test verified the circular background, its position beside both text lines and its center alignment with either permission granted first. All 56 `ProductLibraryTest` and `ProductFlowTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## View an app on Google Play · 2 December 2026

App details shows View on Play Store below the existing actions after the app’s package ID is known. This works for installed entries and APK or XAPK reviews. The handoff targets the Play Store app and falls back to the browser when it is unavailable.

On the Android 16 emulator, the browser fallback opened the Google Play URL with the exact package ID from a downloaded synthetic APK. All 61 `ProductFlowTest`, `ProductHomeTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Share original installer files · 2 December 2026

Apps shows Share beside Install or Uninstall when the original installer file is available. The wide Apps layout offers Share original in the file panel, and App details offers sharing when a single original file is readable. Installed entries without a matching installer file have no Share action. Android’s share sheet receives the original file through a temporary read-only grant.

On Android 16, the focused tests verified row actions, original APK and XAPK content, sharing from App details, and a file removed after discovery. A touchscreen check opened the native share sheet with a downloaded synthetic APK. All 76 `ProductFlowTest`, `ProductHomeTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Send feedback from Settings · 2 December 2026

Send feedback opens a form with Installation issue, Apps list issue, Feature request and Other feedback. The user selects a topic and enters details before opening an email draft. The subject contains the chosen topic, and the body contains the entered details. The draft uses the configured support address or PureApps’ published `hello@pureapps.com` inbox. The user sends it from their email app.

The Android 16 test verified required fields and the email recipient, subject, and multiline body, including an ampersand in the body. A touchscreen check verified the unavailable-email-app message and that the form keeps the draft. All 35 `ProductHomeTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Share the PureApps listing from Settings · 2 December 2026

Share app opens Android’s share sheet with the app name, a short APK and XAPK installer description, and the same Google Play URL as Rate us. The development build uses the existing placeholder listing.

The Android 16 instrumentation test verified the text and listing URL. A touchscreen check opened the native share sheet, showed PureApps in its preview, and returned to Settings when dismissed. All 34 `ProductHomeTest`, `ProductLibraryTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Rate PureApps from Home or Settings · 2 December 2026

The Home star beside Settings and the Rate us row in Settings open the same rating popup. Its Rate us button targets a Google Play listing by app ID and opens the web listing if the Play Store app is unavailable. The current development build uses the placeholder `com.example.installer`. Owner-configured builds use the configured app ID.

The Android 16 emulator test verified both entry points, dismissal and the targeted Google Play intent. A touchscreen check also opened the browser fallback because this emulator lacks the Play Store app. All 57 `ProductHomeTest`, `ProductFlowTest` and `ProductStartupTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Optional system apps in Apps · 2 December 2026

Settings includes a saved Show system apps switch, off by default. Enabling it adds system launcher apps Android makes visible to PureApps under the existing package queries. Their rows show a System app badge, including when a matching APK or XAPK already represents the installed app. The switch controls the standalone entries, and Hide installed apps continues to hide installed rows.

The Android 16 emulator test verified the saved preference, an Android Settings row with the badge, and removal of that row through either switch. All 71 `ProductLibraryTest`, `ProductStartupTest`, `ProductHomeTest` and `ProductFlowTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Updated phone test APK · 2 December 2026

The requested APK is `../output/PureApps-1.6.0-test-2026-12-02.apk`. The `:app:assembleDebug` build, `apksigner verify`, `zipalign -c -P 16 4` and the packaged manifest audit passed. The app ID, version code and signing certificate match the preceding phone test APK. `adb install -r` accepted the exact output file on the Android 16 emulator. SHA-256 is `8041dce1ccfbbf39333d17b704daab4eb19664dac67fcdbf6d669be2a93f9256`.

## Help question taps · 2 December 2026

Help questions expand and collapse without the gray press background. Their chevrons still indicate the expanded state, and the rows retain keyboard focus feedback.

The Android 16 screen capture check detected the background on the old build and verified the updated questions open and close through touchscreen taps without it. All 44 `ProductHomeTest` and `ProductFlowTest` emulator tests passed. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Installation History rows · 2 December 2026

Installation History shows the app name, its version when available, the time and the result. Each result icon centers vertically alongside the complete entry, including rows with a retry action.

On the Android 16 emulator, Android’s native confirmation installed a synthetic APK, and History showed the app label and installed status without the source filename. All 44 `ProductFlowTest` and `ProductHomeTest` emulator tests passed, including APK and XAPK filename visibility and icon alignment on a row with a retry action. The packaged Debug manifest audit and `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Immediate Apps status after installation · 2 December 2026

When Android confirms an installation, PureApps updates the installed status for that package before showing the completed App details view. It cancels any scan that may have observed the earlier state so the first Apps list shown after Back can offer Uninstall while a fresh scan runs.

On the Android 16 emulator, a native install-and-return check reproduced the stale Install button before the fix and verified Uninstall in the first Apps state after Back with the fix. All 26 Apps and startup instrumentation tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Apps discovery without a downloaded package · 2 December 2026

Apps refreshes its list of user-installed launcher apps from Android when PureApps resumes or the user taps Refresh. All files includes those apps alongside APK and XAPK files. A matching available archive represents the installed app in the list. Standalone entries show Android’s installed app details and offer Open and native Uninstall. The APK and XAPK filters and Hide installed apps apply to the combined list. When the list is already at the top in Most recent, it keeps the top in view as a new launcher app appears.

On Android 16, a synthetic launcher app installed while PureApps was in the background appeared on return with no shared-storage APK. The live check opened App details, opened and canceled native Uninstall, and verified one row after copying a matching APK into Downloads. All 63 package-flow, Apps and startup instrumentation tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed. The install-and-return check used an emulator fixture.

## Min SDK position in App details · 2 December 2026

The App details summary places the installed app's Min SDK directly after Requires and before the file date. Android 16 tests verified the order and the partially visible next field in the horizontal row. All 36 package-flow tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Headings for unlabeled granted permissions · 2 December 2026

App details gives the app's unlabeled private broadcast receiver permission a readable heading and formats other unlabeled permission IDs as headings. The full technical ID still appears beneath each heading. Android 16 verified both cases in the granted list. All 36 package-flow tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Granted permission count · 2 December 2026

App details shows the granted-permission count at the trailing edge of the Permissions heading in both disclosure states. The zero-count cases still identify whether the installed app requested no permissions or was granted none. Android 16 verified the count and placement. All 41 package-flow and Home tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## History checkmark for granted permissions · 2 December 2026

Granted permissions in App details use the same circular checkmark and size as successful History entries. Android 16 verified the background and placement to the left of each granted permission. All 36 package-flow tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Installed app actions in the first App details view · 2 December 2026

App details shows Reinstall and Uninstall for packages recognized as installed in Apps, plus Open when Android provides a launcher. Apps records launchability with the installed label and icon. The buttons are disabled during package verification and enable in place if verification succeeds.

The Android 16 tests verified the first view, disabled taps during inspection, and the buttons enabling at the same coordinates after verification. All 48 package-flow and startup tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Two-line File location · 2 December 2026

For Play Store APKs installed under `/data/app`, App details shows `/data/app` on the first line and the APK filename on the second. Tapping the text still opens the exact path and **Copy path**. The folder button is available only for locations that can open in Android's file picker. The Debug build, unit tests, lint, packaged manifest audit, and four emulator layout and interaction tests passed.

App details limits the File location preview to two lines. A final folder name that wraps gets both lines. Otherwise the first line shows the shortened parent path and the second shows the final folder. Tapping the preview shows the original path with Copy path, and the folder icon opens the location when Android provides a browsable folder.

The Android 16 regression test verified the line limits and full-path popup at 320 dp. All 35 package-flow tests, `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Uninstalled App details filename popup · 2 December 2026

App details uses the filename as the heading for uninstalled single packages. Long names stay on one line with a middle ellipsis. Tapping the heading opens the selectable full filename in the same dialog used by the Apps list. Installed packages continue to show their app name, including during inspection.

Android 16 tests verified ellipsis and the popup for APK and XAPK at 320 dp. The final rerun passed all five affected App details tests. The other package-flow and Apps tests passed on the same app build. `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## App details opens during package inspection · 2 December 2026

App details opens directly for installed and uninstalled packages. It displays the name, size, date and installed icon when available from the list, then fills in verified metadata on the same page. The toolbar Back action cancels inspection, and install actions still wait for verification.

On Android 16, the APK and XAPK regression tests observed App details as the first page. Live checks opened verified details for the synthetic Trail Notes APK and Focus Timer XAPK and opened and canceled Android’s installation confirmation for Trail Notes. All 58 selected startup, Apps and package-flow tests passed. `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Apps refresh position and New labels · 2 December 2026

A completed manual refresh returns the Apps list to the top and replaces the New labels with the files first found in that refresh. Most recent shows those files first, even when their stored dates are older. Search, the format filter and the selected sort stay active. Background scans preserve the list position and do not add New labels.

On Android 16, a regression test added an XAPK while Apps was scrolled down, confirmed that refresh returned to the top with one New label, and verified that another refresh cleared the label. All 25 selected Apps and startup tests passed. `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the packaged Debug manifest audit passed.

## Faster Apps scans · 2 December 2026

The Apps scan reads a bounded, checksum-verified APK manifest to identify the package and match its installed label and icon. Full archive and signer validation still runs for installation and removal. The XAPK reader retains its existing bounds and selection logic.

An Android 16 emulator benchmark used 45 APK and XAPK files, including 36 synthetic packages, alongside 5,400 unrelated files. The first benchmark entry appeared after about 0.35 seconds, down from 3.7 seconds. The full scan went from 4.1 seconds to 0.52–0.60 seconds across two optimized runs. A separate manual refresh went from 3.3 seconds to 0.61–0.65 seconds, including the minimum spinner time. Phone timing remains to be measured.

All 57 selected Apps, startup and package-flow instrumentation tests passed. `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug` and the packaged Debug manifest audit passed.

## Apps header active backgrounds · 2 December 2026

Search and Filter use a circular theme-colored background and report their selected state while their panel is open. The Android 16 test verified the rendered backgrounds and selected states when opening Filter, switching to Search, and closing Search. All 12 Apps instrumentation tests passed. `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Apps refresh spinner with Android animations disabled · 2 December 2026

The Apps spinner rotates using display frame time while a scan is active. Android 16 reproduced the stationary spinner at animation scale zero before the fix. Live refresh recordings after the fix showed rotation at scales zero and one. The automated test clicked Refresh, measured three quarter turns at scale zero, and verified that the spinner disappeared when the scan ended. All 12 selected Apps and startup tests passed. `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Apps row spacing · 2 December 2026

The Apps list uses 12 dp side margins and gives the app information an 8 dp gap before the Install or Uninstall action. On Android 16, the layout test failed against the old margins and passed with the new spacing at 320 dp. All 11 Apps instrumentation tests passed, including the aligned action labels and divider endpoints. `:app:assembleDebug :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed.

## Full-card Settings press highlights · 2 December 2026

The Help and Hide installed apps cards include their insets in their tappable rows. Press highlights reach the card edges and clip to the rounded borders, with the same label and icon spacing. The app and core unit tests and Debug lint passed. Android 16 verified that both rows share the same full-width tap target and that the Help press highlight reaches all four edges inside the card. All 17 selected Home, Apps and Terms instrumentation tests passed. The updated phone test APK passed signature, ZIP alignment and manifest checks.

## Direct browser transition from Terms · 2 December 2026

The Terms toolbar back arrow launches the homepage first. PureApps returns to Settings when its activity resumes after the browser visit. The app and core unit tests and Debug lint passed. The updated Debug APK passed the manifest, signature and ZIP alignment checks. The Android 16 regression test passed, and the live emulator opened the homepage in its default browser and showed Settings on return. The recorded transition contained 43 frames without a Settings flash.

## Hide installed apps press highlight · 2 December 2026

The Hide installed apps row extends its press highlight and tap target to the full settings card width, with its label and switch inset. The app and core unit tests and Debug lint passed. The Android alignment check compiled, with device verification pending.

## Home header · 2 December 2026

The main and first-launch Home screens show the Home title and tab icon using the same header layout as Apps. The app and core unit tests and Debug lint passed. The Android assertions for the title and the separate Home tab compiled, with device verification pending.

## Apps search focus · 2 December 2026

Tapping the Search icon focuses the Apps search field and requests the keyboard immediately. The focus request is consumed after the field gains focus. The app and core unit tests and Debug lint passed, and the updated Android focus assertions compiled. Device verification is pending.

## Full-width Apps filter spacing · 2 December 2026

The Apps filter controls spread across the available row with Sort at the trailing edge. The row keeps a minimum gap between controls and scrolls horizontally when they need more space. The app and core unit tests and Debug lint passed. The updated Android regression test compiled, with device verification pending.

## Collapsible permissions · 2 December 2026

App details starts with the granted permissions list collapsed. The accessible Permissions heading and its leading chevron toggle the list. Empty permission summaries stay aligned on the right. The app and core unit tests and Debug lint passed. The Android regression test for the collapsed, expanded and re-collapsed states compiled, with device verification pending.

## Permission heading capitalization · 2 December 2026

App details capitalizes the initial letter of permission headings using the current locale and preserves the permission IDs and the rest of each heading. The app and core unit tests and Debug lint passed. The updated Android regression test compiled, with device verification pending.

## Leading permission checkmarks · 2 December 2026

App details places a green checkmark before each granted permission. The app and core unit tests and Debug lint passed, and the Android regression test for checkmark alignment compiled. Device verification is pending.

## Installed app name in Technical details · 2 December 2026

Technical details shows App name for matching installed apps, using the installed Android label when available. Uninstalled packages show File name, and File location stays available for single archives. The app and core unit tests and Debug lint passed, and the Android regression tests compiled. Device verification is pending.

## Filter button in the Apps header · 2 December 2026

The Apps header places Filter between Search and Refresh. Filter opens the existing single row of options, and switching back to Search restores the query. The header stays visible while entering search text. The app and core unit tests and Debug lint passed. After installing the updated Debug build on Android 16, the live check verified button placement, opening the filter, selecting XAPK and restoring All files. All 13 selected Apps and App details instrumentation tests passed, along with the packaged Debug manifest, signature and ZIP alignment checks.

## Installed app names in Apps · 2 December 2026

Installed entries display the Android app label when available. Other entries show the package filename. Apps search accepts either name, name sorting uses the visible title, and the original filename remains available in App details and the long-press preview. The app and core unit tests and Debug lint passed, and the Android regression tests compiled. Device verification is pending.

## Apps scrollbar · 2 December 2026

The Apps list draws a scrollbar on its trailing edge during scrolling and fades it shortly after scrolling stops. The thumb follows the list position and stays hidden when all rows fit. `./gradlew :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` passed. Device verification is pending.

## First Apps scan · 2 December 2026

The initial device scan prioritizes Downloads and publishes the first checked APK or XAPK, then additional batches as scanning continues. Installed status is resolved before each batch appears. The app and core JVM suites passed 43 tests, including coverage for Downloads priority and the first batch returning before the directory walk finishes. Debug lint passed. The spinner rotation test passed on the Android 16 emulator using the existing installed build. First-scan timing and the reported stalled animation on the phone remain unverified.

## Older APKs and Android confirmation · 2 December 2026

App details offers Reinstall for a matching APK with a lower version code. On Android 16, an installed fixture at version code 3 and its signed version-code-1 APK reached Android’s Update prompt. After confirmation, Android reported `INSTALL_FAILED_VERSION_DOWNGRADE`. PureApps displayed its Android rejection message and the installed fixture stayed at version code 3. All 43 App details and startup tests passed, along with the Debug build, app and core JVM tests, app lint, packaged Debug manifest audit, and phone APK signature and ZIP alignment checks.

## Inset Apps dividers · 2 December 2026

The Apps row dividers start at the filename and end at the Uninstall label’s trailing edge. The Android 16 pixel check matched both endpoints for an installed and an uninstalled row. All 26 Home, Apps and startup tests, the Debug build, JVM tests, lint, and the phone APK signature and ZIP alignment checks passed.

## First-launch tabs · 2 December 2026

The Install from a file screen shows Home, Apps and History in the bottom bar, with Home selected. The header contains Help. Android 16 verified tab placement, direct navigation to Apps and History, return to Home, and persistence of the first-run state. All 25 Home, Apps and startup tests passed. The clean build passed `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug`, and the packaged Debug manifest, signature and ZIP alignment checks passed.

## Direct uninstall from Apps · 2 December 2026

The Apps row’s Uninstall action keeps the list visible while verifying the selected package, then opens Android’s uninstall confirmation. Android 16 showed the confirmation directly for both APK and XAPK samples, returned to Apps on Cancel, and displayed an in-view error for a mismatched signer. All 21 selected Apps, startup and App details instrumentation tests passed. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug`, the packaged Debug manifest audit, and the phone APK signature and ZIP alignment checks passed.

## Settings homepage shortcut · 2 December 2026

Removed the standalone pureapps.com row from Settings → About. The Android 16 tests checked that the row is absent, Terms of Service is visible, and its toolbar back action still targets the homepage. All 14 Home and startup tests, the Debug build and lint, and the phone APK signature and ZIP alignment checks passed.

## In-app Terms of Service · 2 December 2026

Settings now opens the live Terms page inside PureApps. Android 16 verified the native heading and back arrow, the homepage opening in the default browser from that arrow, and Android’s system Back returning directly to Settings. All 14 Home and startup instrumentation tests passed, along with `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug`, the Debug and configured QA manifest audits, and the phone APK signature and ZIP alignment checks.

## Terms of Service link · 2 December 2026

Settings lists Terms of Service under About. The Android 16 emulator opened https://pureapps.com/terms/ from that row and displayed the page. `./gradlew :app:assembleDebug :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

## Hide installed apps · 2 December 2026

Settings includes a Hide installed apps switch, off by default and saved across launches. The Android 16 preview verified that an installed fixture disappeared, an uninstalled fixture stayed visible, the setting survived a restart, and turning it off restored the installed row. All 22 Home, Apps and startup tests passed, along with `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug` and the phone APK signature and ZIP alignment checks.

## Settings shortcuts · 2 December 2026

Removed the Apps and Installation history links from Settings. Four Android 16 navigation tests passed, including an assertion that both links are absent. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

## Apps search and filters · 2 December 2026

The Apps header shows Search beside Refresh. Search opens a field with a filter button beside it. The filter button swaps the field for one horizontal row containing All files, APK, XAPK, and Sort. Closing Search clears the text query. The Android 16 live preview verified switching to XAPK and returning to All files. All 13 Home and Apps tests passed, along with `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks.

## Apps permission setup · 2 December 2026

Apps shows Files access and Unknown sources before discovery starts. Both actions open their Android settings, and the setup shows a checkmark for each granted permission while another grant is pending. Once both are granted, Apps loads automatically. The Play configuration keeps scoped file selection and shows only the installation setting. App details retains its normal actions, and a package opened directly can reach missing installation access by tapping Install or Reinstall.

The Android 16 emulator verified returning without a grant, the first checkmark, package discovery after the second grant, and native update confirmation and cancellation from App details. All 50 Apps, Home, Review, and startup tests passed. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug`, the Debug and Play merged manifest audits, and the phone APK signature and ZIP alignment checks passed. Native permission setup on Android 7 remains unverified.

## Animated Apps refresh indicator · 2 December 2026

The centered Apps spinner rotates at a steady speed. A quick manual scan keeps it visible for at least 600 milliseconds so the movement is easy to see. The Android 16 test measured three consecutive quarter turns in the rendered frames. All 15 Apps and startup tests passed, along with `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks.

## Background refresh when returning to Apps · 2 December 2026

Returning from App details shows the current Apps list immediately and applies discovery updates in the background. Tapping Refresh still shows the centered indicator. The Android 16 test checked that Back keeps existing entries visible and that a new file appears when the background scan finishes. All 14 Apps and startup tests passed, along with `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks.

## Immediate details for installed apps · 2 December 2026

Tapping an installed row in Apps opens App details with the cached app name and icon and the known file information. Package inspection continues on that screen. The action buttons appear after verification, and Back cancels an in-progress inspection. All 38 Review and startup tests passed on Android 16, and the live preview verified that the installed Unit Converter sample reached its three actions. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`, the merged manifest audit, and the phone test APK signature and ZIP alignment checks passed.

## Apps action alignment · 2 December 2026

Install and Uninstall share a centered action column sized for the localized labels and the current font size. Nine Apps and Home tests passed on Android 16. The alignment test compared the rendered label centers at a 320 dp width. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

Apps shows a thin gray divider below each row. All eight Apps tests passed, and the Android 16 live preview showed eight divider lines below its eight visible rows. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

## Long filenames in the Apps list · 2 December 2026

Uninstalled APK and XAPK rows use one line for the filename. Android shortens long names in the middle while the full filename remains available to accessibility services and on long press. Eight Apps and Home tests passed on Android 16, including both package formats at a 320 dp width. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` passed, and the phone test APK passed signature and ZIP alignment verification.

## Dates in the Apps list · 2 December 2026

Apps shows the date after the file size, for example 12.69 kB · Dec 2, 2026. It uses the added date when available and falls back to the modified date. Five Android 16 tests passed for Apps and the App details date headings. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` passed, and the phone test APK passed signature and ZIP alignment verification.

Size and date in Apps share the App details size color. Four Android 16 tests passed, including a comparison of the text color across the two screens. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

## Android confirmation from App details · 2 December 2026

The Install button starts Android confirmation once the selected package is ready. The reviewed package stays visible, with preparation, recovery and the outcome shown in App details. A restored session can show its status when the review is unavailable. On Android 16, one tap on the synthetic Unit Converter APK opened Android's installation dialog over App details. Canceling returned to the same details and Android confirmed the APK remained uninstalled. All 37 Review and startup tests passed, along with the Debug build, unit tests, lint and the merged manifest audit.

The normal handoff now uses the original button with the Installing label. Android cancellation restores Install on the same review. A canceled attempt retains the verified private package so the next tap can start a fresh Android session. The Android 16 emulator confirmed two consecutive cancel-and-retry cycles and an identical button size in the layout test. All 37 Review and startup tests, the Debug build, unit tests, lint and the manifest audit passed.

Installing stays disabled throughout the active attempt. A focused UI test verifies that a tap is ignored even when Android confirmation can resume, that the button keeps its size, and that Install is enabled when the review returns. Four focused Review tests passed on Android 16 along with the Debug build and lint.

After Android reports success and PureApps verifies the installed match, App details uses the regular installed-app buttons for the same selected package. The Android 16 emulator verified a fresh installation, a reinstall, and launching the synthetic Unit Converter only after tapping Open. Completing the Android uninstall returned to the same details with Install available again. All 37 Review and startup tests passed. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` and the merged Debug manifest audit passed.

## File location breadcrumb · 2 December 2026

File location shows the parent folders in a muted breadcrumb above the current folder. Primary shared storage is displayed as Internal storage. Tapping the breadcrumb opens the original location, and Copy path places that value on the clipboard. The folder icon opens the containing folder. The Android 16 preview showed the nested Downloads example. Four focused Review tests verified the layout, original clipboard text and folder action. The Debug APK, Android test APK, and Debug lint checks passed.

## Technical details layout · 2 December 2026

File name, Package ID, and certificate fingerprint values use the same theme color in Technical details. The Debug build, unit tests, lint, APK manifest audit, and two focused emulator tests passed. The color test checked short and wrapped values in both light and dark mode.

Technical details uses muted labels and trailing values in rows with dividers. The file name and location stack on narrow screens and with larger text. The certificate fingerprint uses a full-width selectable value below its label. Permission rows show the Android identifier, a friendly name when available, and grant status. The Android 16 phone preview verified the layouts at 1080 and 840 pixels, including a wrapped folder path. The folder icon opened the containing directory. Seven focused Review tests and `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` passed.

Package ID stays on the right when the label and value fit on a single line. If the row would wrap, the ID uses the same full-width selectable layout as the certificate fingerprint. Four focused Review tests passed, including a check that the same ID changes layout with the available width. The Debug build and lint checks passed.

Long filenames now appear beneath File name in the same full-width selectable style as the certificate fingerprint. Four Android 16 Review tests passed, covering long and short filenames, Package ID alignment, and the folder action. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

The Technical details heading now aligns with the field labels beneath it. Three focused Android 16 tests passed, along with `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks.

## App details button styling · 2 December 2026

The installed-app action row shows Reinstall, Uninstall, and Open in that order. On the Android 16 phone preview, the left and center buttons had gray outlines and the right button had a green fill. Six focused Review tests and `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` passed.

At narrow widths, Open spans the first row and the outlined Reinstall and Uninstall buttons share the second row. The Android 16 emulator showed the layout at 840 pixels wide. Five focused Review tests and the Debug build and lint checks passed.

## Scrollable App details summary · 2 December 2026

The App details summary shows one horizontally scrollable row. When the facts overflow, the row fits as many complete fields as space allows and shows part of the next field at the edge. The Android 16 preview showed part of the file date at 1080 pixels and part of Requires at 840 pixels. Swiping revealed Min SDK and First installed on the same row. Six focused Review tests and `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` passed.

At the start of the row, the Version label and value are centered under the app logo. The Android 16 preview verified the alignment. Three focused summary tests and the Debug build and lint checks passed.

Short flicks now settle closer to the release point, and the row stops cleanly at either edge. Six Android 16 summary tests passed, covering the shorter glide, full swipes in both directions, and the partially visible next field. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

The App details summary scrolls across the available screen width. The leading inset scrolls with the row and aligns Version with the app logo at the start. Eight focused Android 16 tests passed, including the viewport bounds, the final scroll position, and logo alignment. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

## Reinstall from App details · 2 December 2026

App details offers Reinstall for an eligible package that matches an installed app. Reinstall starts Android confirmation with the selected file, and Reinstall without extra data requires consent when the expansion data is unsupported. The Android 16 emulator completed same-version reinstalls of the synthetic Icon Test Notes APK and the split Pocket Notes XAPK. Android reported a later update time for each app and the same version and first-install time. The Pocket Notes installation included its English split. Six focused Review tests, `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`, and the Debug merged manifest audit passed.

## Open installed apps from App details · 2 December 2026

App details offers Open beside Uninstall when the reviewed package matches an installed app and Android resolves a launch activity. The screen rechecks the installed package signature before requesting the launch. On the Android 16 emulator, Open launched the synthetic Pocket Notes app and Back returned to its details. The uninstalled Focus Timer fixture showed no Open action. Six focused Review tests and `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` passed.

## Selected files in App details · 2 December 2026

Removed the Files selected for installation row and its APK count from Technical details. When users pick separate APKs together, the selection summary still appears below the app name and installation requires an explicit action. All 27 `ProductFlowTest` cases passed on Android 16, as did `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`.

## Open containing folder from App details · 2 December 2026

On Android 8 and later, a folder icon beside File location opens the system file browser at the containing folder when Android can resolve it. The Android 16 emulator opened the shared Downloads sample folder and returned to the original Focus Timer review after leaving the browser or selecting a file. A clean Debug APK and Android test build passed, Debug lint completed, and all three focused Review tests passed.

## Installed permissions in App details · 2 December 2026

The Permissions section in Technical details lists the permissions requested by a verified matching installed app. PureApps shows Android's display labels when available and reads the grant state from the installed package flags. For an empty list, No permissions requested appears on the right of the heading.

The Android 16 emulator showed Granted for the synthetic app's network-state permission and Not granted for Camera, matching Android's package report. A clean Debug APK and Android test build passed, Debug lint completed, and all four focused Review tests passed.

App details now lists granted permissions with short, single-line descriptions such as Approximate location. The Android permission IDs use the same color as the Android version in the summary. Five focused Android 16 tests passed, including the grant filter, the description line limit, the ID color, and the empty states. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

Each granted permission now has a trailing checkmark with an accessible Granted label. Three focused Android 16 tests passed, including the per-row checkmarks and absence of visible grant text. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

## First installation date in App details · 2 December 2026

The App details summary shows First installed immediately after Min SDK when Android reports an installation date for a matching installed app. The summary displays the selected file's Added or Modified date in its own field. The Android 16 emulator confirmed that the installation date moved from Technical details into the summary. Five focused Review tests and `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` passed.

## Installed minimum SDK in App details · 2 December 2026

The App details summary shows Min SDK as a number such as 24 immediately after the file date when Android reports a level for a verified matching installed app. Requires describes the selected package. Three focused Review tests cover the numeric value, the field order, and details without a matching installed app. The Debug APK and Android test build and Debug lint passed.

## Always-visible package details · 2 December 2026

Review shows Technical details without a disclosure control. Single packages show File name and File location. Shared-storage records show their directory when available, and opaque document providers can fall back to their display label. The Android requirement appears only in the summary.

The Android 16 emulator showed a real APK's filename and shared-storage directory without a tap. All 22 `ProductFlowTest` cases passed, as did `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest`.

Review prints the certificate fingerprint without grouping spaces and omits the signer-check instruction. The Debug APK built, and the Android 16 preview showed all 64 hexadecimal characters without spaces.

The Copy fingerprint button was removed from Review. The Debug APK built and the Android 16 preview displayed the fingerprint without the button.

The focused Review metadata test passed on Android 16 with Requires in the summary and no minimum API row in Technical details.

The package review heading is now App details. The Debug APK built and the heading was verified in the Android 16 preview.

## Source filename in package review · 2 December 2026

The filename for a single package appears as Source file in Technical details. The loose APK selection summary remains visible on Review. A clean Debug and Android test build passed, along with three emulator tests for source filename visibility, loose APK counts and review actions.

The source folder label was removed from Review. The Debug APK built and the Android 16 preview confirmed the folder label is absent with Technical details collapsed and expanded.

## Package review action layout · 2 December 2026

Update and Uninstall share a row when space permits. The actions stack on narrow layouts or with larger text. The Android 16 emulator confirmed both layouts, and all 21 `ProductFlowTest` cases passed after `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest`.

## Installed app icons in package review · 2 December 2026

Review uses the same Android app icon as Apps when inspection verifies that the file matches an installed app. On the Android 16 emulator, the custom APK fixture and the Pocket Notes XAPK both showed their installed icons on Apps and Review. `./gradlew :app:assembleDebug :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug` passed.

The fallback APK and XAPK icons now appear directly on the App details background. Four focused Android 16 tests passed, including pixel comparisons for both icon formats. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug` and the phone APK signature and ZIP alignment checks passed.

## Package review facts · 2 December 2026

An adaptive section beneath the app name shows version, package size, the minimum Android version and the file date. The date prefers Added and falls back to Modified. If neither date is available, the section displays Unknown.

The Android 16 preview showed Modified for an APK and Added for an XAPK. All 21 `ProductFlowTest` cases passed, and the three new metadata cases passed again after the final spacing adjustment. The Debug APK and test APK built, the app and core JVM tests passed, and Debug lint completed.

The section uses the page background, thin dividers between fields and labels centered over their values. The Android 16 preview confirmed the layout, and all three metadata tests passed after the styling change.

The light theme uses the reference image’s heading gray (`#B1B1B3`) and value gray (`#8E8E92`). The Debug APK rebuilt and the rendered colors were measured in the Android 16 preview.

## Package discovery on launch · 2 December 2026

Builds with device discovery start scanning shared storage when PureApps opens or returns to the foreground with file access granted. The scan runs while the current screen stays open and updates Apps when the results arrive. A new Android test observes the scan reading a fixture while Home is still displayed.

The Android 16 emulator showed newly copied APK and XAPK fixtures on both a cold launch and a return to the existing process, with no manual refresh. All seven `ProductStartupTest` cases passed with storage access granted. `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug` and the packaged Debug manifest audit passed.

## Package review subtitle · 2 December 2026

Review shows the version and file size beneath the app name. The Android 16 preview showed `Version 1.0 · 12.76 kB` for the APK fixture and `Version 1.2 · 21.86 kB` for the XAPK fixture. `./gradlew :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest` and all 18 `ProductFlowTest` cases passed.

Review omits the update explanation and source-trust reminder above the actions. The Android 16 preview showed Update app and Uninstall with both messages absent for an APK and an XAPK. `./gradlew :app:assembleDebug :app:testDebugUnitTest :core:testDebugUnitTest` passed.

## Package review uninstall · 2 December 2026

Package review offers Uninstall for a matching installed app, including when the selected file is an older version. It rechecks the installed signer before launching Android’s uninstall confirmation and refreshes the same review when Android returns. Android 16 testing with Pocket Notes verified that cancel kept the action available, and confirmation removed the app, hid Uninstall, and left the original XAPK intact. Reinstalling through Android restored the action on Review.

`./gradlew :app:assembleDebug :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug :app:connectedDebugAndroidTest :core:connectedDebugAndroidTest` passed with 41 unit tests and 38 Android 16 instrumentation tests. The packaged Debug manifest passed `scripts/check-product-manifest.py` with `--device-access`. Native confirmation for this entry point was exercised on the Android 16 emulator.

## GitHub sync · 1 December 2026

Fast-forwarded local `main` to `26227d78` and reapplied the local Apps changes. The pre-sync edits remain in the stash titled `PureApps local Apps work before syncing 26227d78`. The combined checkout preserves the Apps workflows and adds the upstream opt-in Plausible analytics. The configured QA manifest combines storage discovery with the analytics permission and marker. The default Debug, QA and Direct builds keep analytics off.

The Debug and QA APKs built, all 58 JVM tests passed, and app and core Debug lint completed. Seven Android 16 instrumentation tests passed for analytics consent, Apps navigation and the library. Manifest audits passed for packaged Debug and QA, the default Direct and Play manifests, and a QA manifest configured for the local test endpoint. Production dashboard delivery was not exercised.

## Device package discovery · 1 December 2026

The direct-download, Debug and QA builds offer file access on the welcome screen. A grant opens Files and scans shared storage for APK and XAPK files. The manual picker is available before and after granting access. The Play release manifest excludes the discovery permissions and provider.

The Files page shows discovered packages, search and sort. Its heading includes a refresh icon when file access is granted. While refreshing, a centered spinner appears over the list. Home provides the picker actions. On the Android 16 emulator, a synthetic APK added while Files was open appeared after tapping the heading icon. Captures before, during and after a refresh show the spinner only during the scan. The app and core unit tests and app Debug lint passed.

Each Files row offers a three-dot menu with View details for accessible packages. The Android 16 emulator showed the menu for all APK and XAPK fixture rows. View details opened package review for a discovered APK, and a saved XAPK still offered share and export. The app and core unit tests and app Debug lint passed.

Files rows now show storage dates in place of folder names. The scan uses Android's indexed added date when available, checks for a distinct filesystem creation date, and labels modification dates as such. The Android 16 emulator showed the 1 December 2026 added date for a synthetic APK copied with an October 2021 modification timestamp. It also showed the modification date for a file without a readable added date. The app and core unit tests and app Debug lint passed.

The Android 16 Files preview showed the APK and XPK lettering on the new package icons at normal row size. The app and core unit tests and app Debug lint passed.

Files rows now offer Install or Uninstall. Tap a filename to open package review. The install shortcut uses the existing signed-package inspection and Ackpine session. It retains the separate confirmation for files with expansion data. The uninstall shortcut rechecks the package identity and signer before opening Android's removal confirmation. All builds use limited package visibility through the launcher and system uninstall queries plus packages Android makes visible automatically.

On Android 16, the synthetic Pocket Notes XAPK opened native install confirmation directly and installed both the base and English split. Its rows showed Uninstall after installation. Canceling the native uninstall prompt kept the app. Confirming uninstall removed it and switched its rows back to Install. A fixture signed by a different key could not open the uninstall prompt.

After switching all builds to limited visibility, the Android 16 preview still recognized the installed Pocket Notes launcher app and opened Android's uninstall confirmation. The final Debug and QA APKs, app and core unit tests and app Debug and QA lint passed. The manifest audit accepted Debug, QA, Direct and Play and rejected both a broad package visibility permission and a wildcard query when added to each manifest. The rebuilt QA APK SHA-256 is `1da08a7819441f2e4b966594f68f5d46ec1fb213212722ef15e720d8383b6d1c`.

Files rows use the installed Android app icon when one can be loaded. The subtitle shows size and storage date. On the Android 16 emulator, the same fixture row switched from the APK icon and Install to its own full-color icon and Uninstall after installation and refresh. The app and core unit tests and app Debug and QA lint passed. The rebuilt QA APK passed manifest, signature and alignment checks and has SHA-256 `90c4575852206d32ef9755658e2bd9562ca9ad28366b20dc59965e219c7c8c40`.

The Files options menu offers All files, APK and XAPK. Format filtering combines with search and preserves the chosen sort order. The Android 16 emulator verified both filters, combined search, changing sort while filtered, and resetting to All files. The app and core unit tests and app Debug and QA lint passed. The rebuilt QA APK passed manifest and signature checks and has SHA-256 `1be44559ad537a5ae8290f84d630060317f7be79f5ae616e55614426a37e57e9`.

The Android 16 emulator verified Files and Installation history without header back arrows and with working bottom tabs. Package review still had a back arrow and returned to Files. The app and core unit tests and app Debug lint passed.

The Files and Installation history headings reuse the bottom tabs’ folder and history icons. Both heading icons were verified in the Android 16 preview. The app and core unit tests and app Debug lint passed.

The former Files destination is labeled Apps in the heading, bottom tab, welcome shortcut and Settings. The heading, bottom tab and Settings shortcut use the app-grid icon. The Android 16 preview verified the heading and tab, and all four existing welcome and navigation instrumentation tests passed. The app and core unit tests and app Debug lint passed.

The local Gradle run built Debug and QA, passed 27 JVM tests and 34 Android 16 instrumentation tests, and reported zero lint errors. Both packaged APKs passed the manifest, signature, and 16 KB ZIP alignment checks. The merged Direct and Release manifests passed their respective permission audits.

On the Android 16 emulator, backing out of the first permission request kept the welcome screen and manual file actions. Granting access opened Files and found the mixed-case APK and XAPK fixtures in Downloads and a nested folder. The text fixture did not appear. Both packages opened in review. Android confirmed and completed the XAPK update for synthetic Pocket Notes, recorded the development installer, and showed the base APK and English split. The emulator is open on Files.

The updated QA APK at `app/build/outputs/apk/qa/app-qa.apk` has SHA-256 `7e1964f0e5b30a8a4e3654e84d4f148956899cfdc8d1a8fe7db84ca1f939b917`. The Android 7–10 permission path and physical-device behavior still need verification. Production builds use the owner signing configuration.

## Fresh-clone verification on macOS · 1 December 2026

Verified public commit `18591aa2` on Apple silicon using Temurin 17.0.21.1, Gradle 9.3.1, Android platform 37.0 and Build Tools 36.0.0. In this workspace, run the following from the checkout to activate the local tools and repeat the development checks.

```sh
source ../.android-dev/activate.sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug
./gradlew :app:assembleQa :app:lintQa
```

The 6 app and 20 core JVM tests passed. The initial lint run reported 34 app warnings and 3 core warnings. After consolidating inbound URI validation, adopting the suggested Kotlin extensions and documenting the staging policy of using already-free space, fresh Debug and QA lint runs reported only 17 tool, dependency and target-version advisories per app variant. Core Debug lint reported no findings. The pinned versions were retained. Both APKs passed the packaged-manifest allowlist, signature verification and 16 KB ZIP alignment checks. All 13 files generated by the CI fixture command passed their checksum checks.

Start the local AOSP Android 16 test device with `emulator -avd PureApps_API_36 -port 5582`. With Android booted, run `ANDROID_SERIAL=emulator-5582 ./gradlew :app:connectedDebugAndroidTest :core:connectedDebugAndroidTest` from another activated shell. All 33 app tests and the core test passed with zero skips. A separate run of the original minified QA app selected Pocket Notes from Downloads, returned from the install-permission screen, and completed native Android confirmation. Android reported `com.example.installer.qa` as the installer and listed both `base.apk` and `split_config.en.apk`.

The local QA APK at `app/build/outputs/apk/qa/app-qa.apk` has SHA-256 `e9eed8226e7b2e49ed0102016a00727673269d9bc7f6e729b4ccb0367429fdfa`. Physical-device qualification and production signing remain open.

For local UI development, double-click `PureApps Live Preview.command` in the parent Pureapps folder. It starts or reuses the dedicated Android 16 emulator. Saving a change to the app or core sources triggers a Debug build, reinstalls over the existing development app, and reopens its main activity. The reload was verified by changing a visible button label and then restoring it. Close the emulator to end the preview.

## Public source checkout

The public source project is [pureapps-store/xapk-installer](https://github.com/pureapps-store/xapk-installer). Its default branch is `main`. The authoring checkout uses local branch `product/pureapps-installer` and retains the original Universal Installer remote as `upstream`. The product is based on upstream tag `v2.0.2`. See the [README](../README.md) for a fresh-clone build and the [phone screenshots](../release/store-listing/screenshots/phone/) for the current interface.

The internal QA handoffs below record paths on the original development machine. The public tree includes source, tests, listing assets and design documentation. QA packages, raw test logs, local signing files and private recovery archives stay on the development machine. Production binary distribution and Play submission remain owner-controlled.

Before the first public push, the project wrapper passed `:app:assembleDebug :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug`. The packaged Debug manifest passed the permission allowlist. CI uses the official Gradle 9.3.1 wrapper checksum and generates fixtures with `--platform android-37.0 --build-tools 36.0.0`; all 13 fixture hashes verified locally. Push the product branch with `git push origin product/pureapps-installer:main` from the authoring checkout.

The first GitHub verification run stopped before Gradle because the default Ubuntu 26.04 runner lacked `sdkmanager`. Both workflows now use the Ubuntu 24.04 image with the Android SDK and invoke the SDK manager by its installed path.

## Current local candidate · 1.6.0 (10)

The Android release defaults to the existing `pureapps.com` site at `https://analytics.softsynk.com/api/event`. Every opted-in native event carries the string property `xapk-installer-app=true` and a screen path under `/android/installer/`. Debug and QA default to offline-only builds. Release package processing also works offline. See the [shared dashboard setup](ANALYTICS.md) and verification in the [test report](TEST_REPORT.md).

Start with `./gradlew :app:assembleQa :app:testDebugUnitTest :core:testDebugUnitTest` in a configured Android development environment. On the original machine, the unconfigured QA APK is `release/analytics-1.6.0/pureapps-installer-qa.apk` with SHA-256 `00b59839566c9a1a44e09a3a982209c98fbee72923a869162ad33483de25eaef`. See the [test report](TEST_REPORT.md) and local verification under `build/evidence/analytics/`. The collector health check succeeded. Dashboard property/goal registration and receipt of a consented event in the hosted dashboard still require access to the shared Plausible site. The earlier candidate details below are historical.

## Previous 1.5.2 handoff

**Internal candidate · 1 December 2026.** Version 1.5.2-qa (9) adds a labeled Help button to Welcome and Home and updates the existing Settings entry. The offline guide has three steps and nine individual questions in English and Arabic. [QA APK, screenshots and corresponding source](../release/help-1.5.2/README.md)

**First resumption command** from the project root

```sh
(cd release/help-1.5.2 && shasum -a 256 -c SHA256SUMS)
```

On the development machine, install with `adb install -r release/help-1.5.2/pureapps-installer-qa.apk`. SHA-256 is `3ad304f825b6b9b789def6c0b0e1ed1c3ab5bd097601278b35c724286734d8e4`. The candidate was built from the product working tree based on upstream `1c85b809e3820546120a62286957bcd380bc901d`. The corresponding source archive preserves working-tree inputs and their per-file hashes.

**Verification.** [Test report](TEST_REPORT.md) and raw evidence under `build/evidence/help/`. Check the page on your physical phone, including readability and TalkBack. The original Yalla Ludo file and owner-controlled public release steps remain outstanding from earlier milestones.

## Previous 1.5.1 handoff

**Previous internal candidate · 1 December 2026.** PureApps Installer 1.5.1-qa (8) adds a theme-aware folded-file illustration, file and bundle glyphs, illustrated empty states and brief native Compose interaction feedback. The [review build, screenshots and motion recording](../release/illustrated-1.5.1/README.md) are ready for device review.

**First resumption command** from this checkout

```sh
(cd release/illustrated-1.5.1 && shasum -a 256 -c SHA256SUMS)
```

Install with `adb install -r release/illustrated-1.5.1/pureapps-installer-qa.apk`. QA SHA-256 is `5caa7cb174248831a5015592048d0f5df25d10db6a66cc8b2c078644e63d76ca`. Branch `product/pureapps-installer` remains based on upstream `1c85b809e3820546120a62286957bcd380bc901d`. The release directory contains the QA APK/AAB, Debug APK, audited manifests and corresponding working-tree source snapshot.

**Verification.** The [test report](TEST_REPORT.md) records 26 passing JVM tests, device tests on Android 7, 11 and 16, explicit motion-disabled checks, focused and pressed button pixel measurements and a fresh split install through Android. Release evidence is in `build/evidence/illustration/api24/`, `api30/shipped/`, `api36/shipped/` and `artifacts/` beneath the same evidence root. The [store listing](../release/store-listing/README.md) includes the revised feature artwork and 14 final-build captures.

**Next external step.** Review on the intended physical device, including TalkBack and the user-reported Yalla Ludo file if available. The [release handoff](RELEASE_HANDOFF.md) retains public identity, signing and Play qualification requirements.

## Previous 1.5.0 handoff

**Previous internal candidate · 30 November 2026.** Version 1.5.0-qa (7) corrects false inspection failures, adds native loose-APK selection, improves device matching and explains Android rejections. The [photo review](INSTALLER_COMPATIBILITY_REVIEW.md) distinguishes the handset report from reproducible failures. The [test report](TEST_REPORT.md) records the commands and evidence.

**First resumption command** from the project root

```sh
(cd release/compatibility-1.5.0 && shasum -a 256 -c SHA256SUMS)
```

Install with `adb install -r release/compatibility-1.5.0/pureapps-installer-qa.apk`. APKs, the QA AAB, manifests, and the source snapshot are in that directory. Emulator screenshots and raw logs are under `build/evidence/compatibility/`. Branch `product/pureapps-installer` remains based on upstream `1c85b809e3820546120a62286957bcd380bc901d`. The source archive and its per-file manifest preserve the uncommitted product state.

**Validation.** The project Gradle wrapper assembled both APK variants, the QA bundle and instrumentation, ran app/core JVM tests and lint. The packaged-manifest allowlist, signer and bundle checks passed. Android 7 and 16 each passed the 31 app instrumentation checks and one core historical-session check. Native install, rejection and screenshot receipts accompany the [test report](TEST_REPORT.md).

**Next external verification.** Try the exact XAPK on the affected physical phone and retain the new diagnostic if it fails. For public release, complete the physical device and accessibility qualification and owner signing/Play steps in the [release handoff](RELEASE_HANDOFF.md).

## Previous 1.4 handoff

**Previous handoff · 30 November 2026.** The 1.4.0-qa (6) internal review candidate implements the [16 findings from the 1.3 audit](DESIGN_AUDIT_1.3.0.md). The [redesign review](REFINED_EXPERIENCE.md) records the decisions, changes between screenshot passes and verification limits. The [test report](TEST_REPORT.md) records build and device results, including return from Android 7 export, permission-related process recreation on Android 11 and a native XAPK install on Android 16.

**First command** from this checkout

```sh
(cd release/refined-1.4.0 && shasum -a 256 -c SHA256SUMS)
```

Install with `adb install -r release/refined-1.4.0/pureapps-installer-qa.apk`. The QA AAB, Debug APK, compiled manifests, checksums and source rebuild receipt are stored beside it. The branch is `product/pureapps-installer` at upstream `1c85b809e3820546120a62286957bcd380bc901d`. The corresponding-source archive identifies the uncommitted product files by hash. The earlier 1.3 comparison candidate is preserved under `release/picker-1.3.0/`. Evidence for this iteration is under `build/evidence/refined/`.

**Local verification.** The project wrapper assembled both APKs, the QA AAB and both instrumentation APKs, ran the app/core JVM suites and linted the Debug and QA variants. See the exact command and receipts in the [test report](TEST_REPORT.md). The [packaged-file audit](../build/evidence/refined/artifacts/audit.log) checks Android manifests, signers, split delivery and native alignment.

**Next work in order.** Review the candidate on a physical OEM phone with TalkBack and real document providers. Have a fluent Arabic reader complete the same selection and recovery tasks. Confirm the owner-controlled identity, public contact and source URLs, OBB scope and credentials. Rebuild and requalify the owner-signed package and proceed with the [release handoff](RELEASE_HANDOFF.md) after approval.

## Earlier redesign implementation and verification

The pre-redesign corresponding source was independently extracted and rebuilt before integration. The new build, JVM and lint command was `:app:assembleDebug :app:assembleQa :app:bundleQa :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug :app:lintQa`; the native test APK was built with `:app:assembleDebugAndroidTest`. The local command wrapper used the project Gradle wrapper, JDK 17 and the installed Android SDK in offline mode. Build, UI and manifest evidence is under `build/evidence/redesign/`. The [test report](TEST_REPORT.md) records scope and remaining tests.

## Resumption and implementation decisions

- The previous source preservation archive passed every SHA-256 check on resumption. The baseline Debug APK, Android test APK and both JVM suites rebuilt before the UI changes. The branch and upstream pin below were verified.
- A fresh-launch file selection regression was reproduced and corrected. The chooser waits for journal initialization, and startup reconciles orphaned persisted read grants against the selected-file library. The runtime stays on the normal Ackpine Android session path.
- The first-run screen has no permission request. It opens the chooser immediately on explicit request or goes to Home. A valid file opened or shared from another app goes to review. A compact layout preserves access to the CTA with large font or limited height.
- Android 11 installed the split fixture but the package-scoped implicit launch could not resolve its launcher. The app now retains the front-door class from the signed, reviewed APK and can address that component explicitly when needed. Android enforces component launch permissions.
- Fresh lint analysis did not reproduce the earlier AndroidX Kotlin FIR crash. The only error was a line-less notification permission finding from Ackpine's unused deferred confirmation helper. A narrowly matched lint rule removes that incident and leaves other notification checks on. The packaged manifest is still the authority.
- Owner approval and external verification remain the public launch gates. Rebrand artwork supplied for the project is now in the workspace. Production ID, verified publisher, monitored support and public privacy/source URLs, GPL/source approval, OBB scope, owner-controlled upload key, restricted permission review and Play-relevant device evidence remain open.

## Verify the earlier pause archive if recovery is needed

This SHA manifest identifies the earlier preserved state. Recover it only if the current worktree is unavailable.

```sh
cd "$(git rev-parse --show-toplevel)/.handoff/2026-11-30-pause"
shasum -a 256 -c SHA256SUMS
```

These recovery commands refer to the earlier pre-publication checkpoint. Use a separate directory for that historical snapshot.

## Snapshot from the original pause

- The original workspace was on branch `product/pureapps-installer` at `1c85b809e3820546120a62286957bcd380bc901d` (`v2.0.2`). `upstream` is the official Universal Installer remote. The product exists in tracked and untracked working-tree changes. At pause there were no staged changes, no product commit and no push. The large set of deletions removes unrelated upstream code, resources, workflows and product modules while preserving Git history and GPL notices.
- M0 source build and device smoke passed. The clean detached baseline in `/tmp/pureapps-installer-upstream-v2.0.2` built `:app:assembleOpensourceDebug`. The independently downloaded release and source-built APK installed fixture v1 and updated to v3 with `[base, config.en]` on API 30 and API 36 respectively. The updated fixture retained data. See [baseline report](UPSTREAM_BASELINE.md) and `build/qa-evidence/upstream-{baseline,source-build}/RESULTS.md`.
- M1 compiled in `/tmp/pureapps-installer-m1`, a separate **modified** detached worktree at the same baseline. Its APK installed beside upstream and opened the new Home on API 30. Its source changes and binary are preserved independently.
- M2 removed privileged backends, networking, update and telemetry code, general storage and package visibility, and the TV and Wear product builds. An earlier packaged product Debug manifest passed `scripts/check-product-manifest.py`. The product has one exported entry and keeps Ackpine native confirmation and callbacks private. Repeat audits for the final APK and AAB after rebuilding.
- M3 implements bounded private staging, verified APK signing and split selection, durable operation journal and Ackpine system sessions, safe review, typed errors and best-effort session reconciliation. The new launcher hint uses validated manifest metadata so an explicit Open app action can work under Android package visibility. No app-level visibility grant was added. Required OBB is recognized. The app offers explicit APK-only consent and is designed to report a partial result after real APK success. OBB placement is outside the implemented public path and needs owner scope approval.
- M4 implements Home, review, progress, results, selected Files, search and sort, share and export, history, settings, help, themes and adaptive UI. The named `design/reference/installer-flow.png` was unavailable. The supplied `design/reference/download.svg` and the written spec guided the original design.
- M5 verification remains open. An early product Debug build succeeded and a later combined run executed both JVM test suites before lint analysis crashed. Current XML reports app 3/3 and core 10/10. Five Compose instrumentation tests passed on ARM64 API 24 on an earlier APK pair. The earlier packaged Debug APK passed Android signature validation, the manifest allowlist and `zipalign -c -P 16 -v 4`. It includes AndroidX graphics native libraries for ARM64, ARMv7, x86 and x86_64. Final static ELF checks and actual 16 KB runtime evidence remain open.
- M6 draft store metadata, disclosures, original icon and feature graphic are under `release/store-listing/`, with three real phone captures. Tablet boot was attempted. Valid tablet screenshots were not obtained. Release and QA build configuration and CI draft workflows exist. Minified QA APK/AAB, bundletool verification, final artifacts/hashes, final listing captures, `docs/TEST_REPORT.md` and `docs/RELEASE_HANDOFF.md` remain unfinished. `scripts/archive-source.py` exists for later release-specific GPL source packaging. The preservation set below is a development checkpoint.
- M7 remains owner-gated. No source or binary was published, no Play submission was made, and no production signing credential was created. Owner inputs include permanent app ID, name/art approval, verified publisher, real support and privacy/source URLs, GPL distribution and OBB scope approval, owner-controlled signing setup, Play permission and app review, and required external testing.

## Historical evidence at the original pause

| Status | Evidence and implication |
| --- | --- |
| Built and tested earlier | `build/evidence/product/debug-retry.txt` records a successful Debug APK, unit tests and Android test APK build. `build/qa-evidence/product-api36/pureapps-installer-tested.apk` is the API 36 test binary with SHA-256 `60c7e7cd0bec367d95a560bfdcabef01c42ebe2429ffa82791687a329cb98458`. |
| Device tested | API 30 installed the single APK through Android's permission, picker and native confirmation UI. Android reported v1 with `[base]` and this app as installer. `build/qa-evidence/product-api30/16-apk-system.txt`. |
| Device tested | API 36 denial and grant both returned to review without installing. Native cancellation reported canceled with the fixture still absent. Retry and Android confirmation installed v1/base. For the XAPK update the OS kept session `1141445401` across the product process kill and reported v3 with `[base, config.en]` after native confirmation. Product relaunch was recorded. The final product UI state, terminal journal and duplicate-session count still require explicit verification. See `build/qa-evidence/product-api36/`. |
| Known issue followed by unverified fix | API 36 on the older APK hid Open app for a real launcher activity. The local source carries the manifest-based hint and explicit targeted launch fix. Verify across API 30 and 36. The older review labeled one split as one package part. The local source relabels it Selected splits. |
| Legacy partly verified | API 24 instrumentation log shows `OK (5 tests)`. Product UI traces on API 24 reach the native picker. A completed native single or split install is not established by saved evidence. |
| Latest binary is intermediate | `app/build/outputs/apk/debug/app-debug.apk` has SHA-256 `f871258a644714778351f2124875eba8386162b5e31e6dd0bc93a49e8c46db63` and includes the smaller core icon dependency. It predates the most recent launcher and conflict-state changes. The final working tree still needs a clean verification run. |
| Latest combined build failed | `build/evidence/product/final-build-and-lint.txt`. `:core:lintAnalyzeDebug` crashed in AndroidX `ExperimentalDetector` while analyzing `SystemInstallGateway.kt` with `Unexpected owner function: null`. An earlier lint run also flagged three manifest removal declarations and unused deferred notification logic. The source has narrowly targeted manifest annotations for those cases. Reproduce lint on a stable tree and investigate the tooling crash before changing analysis policy. |
| Test gaps | Confirm APKM/APKS and OBB partial on a real device, same-signer update and alternate-signer/downgrade handling, restored session/journal, revoked access and granted Open with/Share, file export/removal/history clearing, rotation/large-font/RTL/TalkBack, realistic tablet layout, latest and 16 KB runtime, physical OEM/ABI/Play-device coverage, performance and novice usability. Inspect fixture archive and evidence paths before treating related earlier screenshots as final. |

## Saved work and recovery

The private preservation directory is `.handoff/2026-11-30-pause/` in this workspace. It includes the Git history bundle, the entire product source tree including untracked listing drafts, staged/unstaged tracked patch records, the untracked path list, M1 worktree changes, APKs and generated fixture inputs, test evidence, and session-owned auxiliary scripts and logs. Verify `SHA256SUMS` first. The original worktrees, private AVD data and caches remain local. The archive intentionally excludes production credentials, Android debug signing keys and personal account data.

If the original workspace is unavailable, recover in a **new directory**. Clone `repository.bundle`, create a branch at the pin above, apply `product-tracked.patch`, and extract `product-source.tar.gz` over that new checkout. The patch supplies tracked deletions that plain extraction alone cannot reconstruct. Compare the resulting tracked diff with `product-tracked.patch` and the saved manifest. Evidence archives can be extracted separately. To reproduce M1, use a separate checkout at the same pin, then apply `m1-tracked.patch` and extract `m1-untracked.tar.gz`. The original debug key determines whether archived QA APKs can be upgraded in an existing AVD. With a different key, use a fresh test device or fresh test-only state.

The SDK on this host is `/opt/homebrew/share/android-commandlinetools`. JDK is Homebrew OpenJDK 17.0.20.1, wrapper Gradle 9.3.1, AGP 9.1.1, Kotlin 2.4.21 and Ackpine 0.25.4. Install API `37.0` and Build Tools `36.0.0` from approved SDK packages. The default config compiles for 37.0, targets 36 and has minSdk 24. AOSP ARM64 images and AVDs `pureapps_api24`, `pureapps_api30` and `pureapps_api36` are provisioned on this host. The unused API 37 image was removed to recover space. Play-enabled and 16 KB image requirements may need a separately accepted license or a real device. Bundletool 1.18.3 was verified and is installed in `~/.local/share/pureapps-installer-tools/`. CodeGraph 0.9.3 was used for recon. Re-index after resumption if needed.

Persistence has been designed for this local filesystem. A Codex account switch or reboot should preserve local files if the same host and filesystem account can reopen the project. Access from another OS account, machine or workspace authorization was not exercised. Transfer the private preservation directory through an owner-approved channel if needed.

## Original checkpoint execution order

1. Verify the archive as shown above, make sure both latest app and core source files are present, and inspect `git status --short`. Rebuild Debug and unit tests as the first engineering action. Keep lint and R8 separate so their output and failures stay attributable.

   ```sh
   cd "$(git rev-parse --show-toplevel)"
   export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
   ./gradlew --console=plain --max-workers=4 -Pkotlin.compiler.execution.strategy=in-process \
     :app:assembleDebug :app:testDebugUnitTest :core:testDebugUnitTest :app:assembleDebugAndroidTest
   ```

2. Verify the resulting APK with `apksigner`, `apkanalyzer` and `scripts/check-product-manifest.py`. Boot only the emulator needed for each run, confirm serials via ADB, and use the saved signed fixtures under `build/qa-fixtures/`. Repeat the earlier native flows, including Open app, and close the listed APK format, expansion-data, recovery, access and adaptive coverage gaps. Preserve package dumps, journal/UI evidence and the specific APK hash for each row. Verify physical/Play/API/16 KB limits as resources allow.
3. Run `:app:lintDebug :core:lintDebug` on the stable tree, reproduce the `ExperimentalDetector` crash and seek the smallest verified fix. Keep lint enabled. Run `:app:assembleQa :app:bundleQa :app:lintQa` independently, audit packaged manifests and native ELF alignment, verify both signatures, run `bundletool validate` and install bundle-generated APKs on a representative emulator. Confirm `:app:validateReleaseConfiguration` fails closed with absent owner data.
4. Finalize artifacts and checksums in `release/artifacts/`, update actual test results in `docs/TEST_REPORT.md` and release artifact provenance in `docs/RELEASE_HANDOFF.md`, produce matching source under `release/source/`, and fill in actual phone/tablet captures with provenance and verified store claims. Verify output and keep owner gates open wherever evidence is unavailable.
5. Obtain the production identity and signing prerequisites only through the owner's approved process. Keep public distribution, Play submission and publication pending separate approval.


## 14 December 2026 — Installation-first Home

- Implemented the approved installation-first Home layout in native Compose, including themed illustration, outlined Select XAPK file action, compact Select/Review/Install steps, existing storage data and recent downloads.
- Select XAPK file dispatches the same existing BrowseDirectory action; package processing, permission and Android confirmation flows, application ID and signing configuration remain unchanged.
- Standardized format glyphs to one unfilled document outline for APK, XAPK, APKM, APKS and APK+; shared by Home, APKs, Directory and details, preserving real installed-app icons.
- First build was stopped when Gradle attempted to hash stale cloud placeholder files in generated build outputs. A clean temporary output directory was used instead; no existing APK artifacts were overwritten.
- Offline Gradle :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest succeeded (29 unit tests, 0 failures). The new emulator navigation regression passed independently. A full Home regression initially identified startup synchronization and exact-pixel antialiasing assumptions in the older tests; corrected the test synchronization and stroke measurement. Re-run: AndroidJUnitRunner ProductHomeTest reported OK (21 tests reported, 20 passed, 1 fixture-dependent skip, 0 failures).
- Verified native Home screenshot and internal Directory navigation in the local emulator. No release APK exported, signing or publishing performed.


## 14 December 2026 — Merged Library and inset package lettering

- Approved Library design implemented. Outer navigation is Home, Library, History; APKs and Apps are equal inner selectable tabs with separate existing destinations, state, permissions, files and controls. Library defaults to APKs when opened directly, and Home shortcuts still target their respective lists. Header and navigation use the same lightweight books drawable.
- Shared APK/XAPK/APKM/APKS/APK+ vector lettering scaled to 82% around its center, leaving the file outline unchanged and additional whitespace around the text. App icon and install behavior unchanged.
- New UI regression first failed on the prior build (Library did not exist), then passed on the implemented build and the final exported APK.
- Offline Gradle debug and Android test compilation succeeded, with 29 unit tests passing. Home/Library combined suite: 56 passed, 3 skipped on fixture/access assumptions, 2 visual pixel-assertion failures. Both failing checks (spinner arc and divider pixel) were independently reproduced on the previous Home redesign APK, not introduced by Library. History center test passed. Final narrow Library navigation test passed after centering the four-character labels.
- Exported debug APK: output/PureApps-Installer-1.6.1-test-2026-12-14-library.apk. APK signature verified and identity/version/certificate matched the previous Home redesign APK. No production release or distribution performed.


## 14 December 2026 — Compact permission descriptions

- Shortened the file-access and unknown-sources descriptions in English and Arabic. Each card uses one line with adaptive text sizing; permission state, buttons and actions are unchanged. The revised 320 dp emulator test checks one line without visual overflow both before and after permission grants. It failed on the old copy and passed on the updated build; the one-permission variant also passed. Debug and unit test build succeeded, and both updated cards were visually verified on the existing emulator. No distributable APK was exported.


## 14 December 2026 — Compact installed-permission subheadings

- App-details permission identifiers now use 12 sp text with adaptive sizing down to 10 sp and a single line. Extremely long IDs use middle ellipsis; semantics retains the complete name. Permission labels, grant checkmarks and metadata color remain unchanged. The original regression reproduced a two-line identifier on the previous implementation; the focused compact-ID test passed for five example permission names at 320 dp, as did both empty-permission tests. The broader visual checkmark pixel assertion failed on both the previous APK and current build, independently of this text change. Debug build and unit tests succeeded. Updated the existing emulator; no distributable APK exported.


## 14 December 2026 — Grouped Home storage overview

- Approved pale gray-green rounded panel groups Storage overview, the existing white metric cards, and both outlined Browse shortcuts. Spacing is compact, and the side-by-side decision uses the panel’s actual available width and font scale. Installation guide and recent downloads remain on the plain background.
- Added a UI regression assertion for the storage panel hierarchy. Source Kotlin, unit tests (29 passed), and Android-test Kotlin compile succeeded. UI instrumentation was not run and neither the emulator nor APK artifacts changed, per owner request.


## 14 December 2026 — Rating feedback popup

- The Home and Settings rating controls share the new centered PureApps-logo popup with five selectable stars, accessible labels, close control and a single Submit feedback action. Ratings are saved locally, and the acknowledgement explicitly states that they remain on this device until a feedback service exists. All ratings receive the same optional Play Store review link, with no score-dependent redirect or review gating. Android install and permission flows unchanged.
- Debug build, unit tests (29 passed), and Android UI-test Kotlin compilation passed; the new rating UI is not installed on the live emulator, per the owner’s prior instruction. APK integrity, zip alignment, manifest, package metadata and signing certificate verified against the prior Library build. Export: output/PureApps-Installer-1.6.1-test-2026-12-14-rating-dialog.apk.


## 14 December 2026 — Restore side-by-side storage cards

- Restored the original 350 dp viewport-width breakpoint (adjusted for font scale) for the installed-apps and installer-files cards, rather than counting the new panel inset against the breakpoint. The tinted panel remains unchanged. Added a 360 dp UI regression test checking that the cards have equal top positions. Source, unit tests and Android test compilation passed; no APK packaged and no emulator update performed for this change.


## 14 December 2026 — Selected XAPK illustration, compact shortcuts and Delete menu

- Applied approved illustration option 3 (XAPK file to phone with app tiles) as a compact transparent PNG resource; light-gray step icon outlines preserve green step badges and arrows. Browse apps and Browse directory remain equally sized, side by side, with one-line adaptive labels at compact phone widths.
- Styled the long-press Delete file menu with a red outlined trash glyph, rounded surface, subtle border, elevation and existing confirmation. No deletion occurs on long press or until the existing confirmation is accepted.
- Debug build and 29 unit tests passed. Five focused instrumentation tests passed on a separate temporary AVD (compact Browse row, side-by-side storage cards, all rating scores share the same review offer, large-text rating title and long-press delete with cancel). Actual Home and storage screenshots inspected; the live user emulator was not altered. Test AVD stopped.
- APK signature, package/version, manifest and alignment matched the previous build. Export: output/PureApps-Installer-1.6.1-test-2026-12-14-home-illustration.apk.

## 14 December 2026 — Browser-opened package file location

- Resolve the selected Android MediaStore/download item using its exact content URI and provider-authorized path metadata (absolute path or mounted volume plus relative path). Use the actual containing folder in App details and the existing internal-directory action when shared-storage access is granted. No filename matching, new permissions, package identity changes, or changes to the installation source.
- Media picker/provider labels are no longer used as the folder of media/download items when no path is disclosed; the completed review shows “Folder unavailable” in that case.
- Added unit coverage for exact paths, duplicate names in separate directories, relative path validation, and private-directory exclusion; added an Android instrumentation test for an actual MediaStore Downloads row and its directory breadcrumbs. Source and Android-test compilation succeeded; 31 JVM tests passed. Instrumentation was compiled but not run. No APK packaged and no emulator update performed.

## 14 December 2026 — Exclusive Library search and independent filters

- APKs and Apps now share one saveable search session owned by a single tab. Switching tabs alone preserves the previous search, but opening search in the other tab clears the previous session and its query. An inactive tab never filters its results by the other tab's query.
- Opening either filter dropdown no longer hides or resets an open search field. The query, selected format and sort operate together; returning from App details preserves the active search.
- Added an Android UI regression for both directions of tab switching and for Apps sort while searching; updated the APK filter regression to require the search field to stay present and stationary. Debug Kotlin, Android-test Kotlin and all 31 JVM tests passed. UI instrumentation compiled but not run; no APK packaged and no live emulator update.

- Owner-requested debug export for the browser location and Library search changes: output/PureApps-Installer-1.6.1-test-2026-12-14-library-search-location.apk. Build succeeded; APK signature, package ID, version, SDK targets and requested permissions match the previous Home illustration build. APK ZIP integrity and 16 KB alignment verified. All 31 JVM tests have passed; Android instrumentation compiled but not run. No device or live emulator update performed.
- Pre-push verification: :app:testDebugUnitTest (31 passed), :core:testDebugUnitTest (24 passed), and :app:compileDebugAndroidTestKotlin succeeded. No new APK packaged.

## 15 December 2026 — Open Google Play directly from rating submission

- Submit feedback closes the rating dialog and opens the app’s Google Play listing for every selected score. The previous local score save remains in place. Removed the confirmation screen and updated the dialog copy in English and Arabic to name the destination.
- The Home and Settings Android test now expects the Play Store intent from the initial submit action. Android test compilation and the app and core unit-test tasks succeeded. The Android UI test was compiled only.

## 15 December 2026 — Animated PureApps startup logo

- The startup screen uses the approved logo motion. The outline fades in, the green corner slides into position, and the app name is centered under the mark. The opening screen remains up until both the animation and the initial app layout are ready.
- The platform launch window supplies the background for the handoff to the in-app animation. The app launcher icon and restored-activity behavior retain their existing roles.
- App and core unit-test tasks and Android test compilation succeeded. The new startup layout and transition test was compiled only. No APK packaged.

## 15 December 2026 — Home spacing and section hierarchy

- Kept the Home illustration, installation action, guide, storage summaries, Browse shortcuts, and recent downloads. Grouped the installation content, used a light outline around the guide, gave the tinted storage panel more internal spacing, and separated recent downloads with an inset row divider and a section rule.
- App and core unit-test tasks and Android UI-test compilation succeeded. Visual device verification is pending.

## 15 December 2026 — First Library row spacing

- Removed the extra 16 dp top inset above populated Library lists so the first APK or app uses the row’s own balanced vertical padding. Search animation and centered empty states keep their existing layout mechanisms.
- App and core unit-test tasks and Android UI-test compilation succeeded. The new first-row spacing test for both tabs is pending a device run.

## 15 December 2026 — Locate the package in Directory

- The App details folder action now carries the selected file's exact document or shared-storage identity into Directory. It scrolls to the matching row and highlights it, including when folders and a partial results notice appear above the files. If Android only exposes the folder, Directory still opens normally.
- App and core unit-test tasks and Android UI-test compilation succeeded. The focused device tests cover MediaStore resolution, folder navigation and scrolling to a located file. Device execution is pending.

## 15 December 2026 — Muted folders without installer files

- Directory uses the theme's muted text color for folders with no supported installer files directly inside, based on the same check used for the format icons. The folder names stay readable and the rows remain tappable.
- App and core unit-test tasks and Android UI-test compilation succeeded. The existing format-icon test now also checks the different label colors and that both folders remain tappable. Device execution is pending.

## 15 December 2026 — Keep the Directory header visible during search

- Directory keeps the title, back, refresh and filter controls in place when the keyboard opens. The list still adjusts to the keyboard.
- The emulator run exposed a race when locating a file as the list first opened. The scroll now waits for the list to lay out enough items to include the target.
- The app and core unit-test tasks succeeded. Three focused tests passed on the separate Android emulator: keyboard and header visibility, muted folder names, and scrolling to a highlighted file.

## 15 December 2026 — Toggle Directory search from the header

- Added Search after Refresh and before Filter. The search field starts hidden, focuses immediately when opened, and clears its query when closed. The toolbar stays visible and the filter dropdown preserves the open field.
- App and core unit-test tasks succeeded. Seven Directory UI tests passed on the separate Android emulator, covering default visibility, toolbar order, the keyboard, filters, breadcrumbs, type search, and file location.

## 15 December 2026 — Search replaces the toolbar

- Library (Apps and APKs) and Directory use the same in-header search field. The title and regular header controls are replaced by the focused field and a close button. Closing restores the toolbar; Library tabs and Directory breadcrumbs remain accessible.
- App and core unit-test tasks succeeded. Twelve focused UI tests passed on the separate Android emulator, including keyboard visibility, toolbar restoration, filtering, per-tab search ownership, and search state on return from App details.
- Exported the requested debug test APK as output/PureApps-Installer-1.6.1-test-2026-12-15-search-header.apk. Package ID, version, requested permissions, SDK targets and signing certificate match the previous test APK. APK signature, archive integrity and 16 KB alignment verified. The current build passed twelve focused search UI tests on the separate Android emulator.

## 15 December 2026 — Transparent startup mark and visible motion

- Removed the plate behind the startup logo and adjusted outline contrast for dark appearance. The name stays centered underneath.
- The previous emulator capture showed the mark nearly settled when the app first became visible. Startup motion now waits for window focus and the Android splash handoff, with a bounded fallback for launches without a splash callback.
- Debug build and unit-test tasks succeeded. Both focused startup tests passed. Cold-launch frame captures on the separate Android emulator showed the outline fading in, the offset green tile moving into place, and the settled mark on the plain screen background.

## 15 December 2026 — Shorter search field

- Reduced the shared in-header search field from 56 dp to 50 dp at standard text size. The height can grow for larger accessibility text. The toolbar height and search controls stay the same.
- Debug build and unit-test tasks succeeded. Both focused search UI tests passed, including the 50 dp height assertion. Captured the compact field in Directory and Apps on the separate emulator.

## 15 December 2026 — Back arrow inside search

- The shared header search now uses a leading back arrow to close search. The field fills the space previously occupied by the external close button. The internal clear-text action still works when a query is present.
- Debug build and unit-test tasks succeeded. Four focused emulator tests passed, covering arrow placement, closing search, header restoration, and filtering across Library and Directory.

## 15 December 2026 — Visible button press feedback

- Increased the theme's pressed ripple for standard buttons, icon controls, and clickable rows. The bottom navigation highlights its icon pill on press. Disclosure controls that previously suppressed a row highlight respond through their arrow.
- Debug build and unit-test tasks succeeded. Two focused emulator tests passed, including a touch-down screenshot comparison for the outlined action, toolbar icon, and bottom tab.

## 15 December 2026 — Lighter folder labels

- Folders without supported installer files use a lighter gray in light mode and a more muted shade in dark mode. Folder names with installer files keep the standard text color. Label contrast against the Directory background is approximately 4.51:1 in light mode and 6.70:1 in dark mode.
- App and core unit-test tasks and Android UI-test compilation succeeded. The folder UI test now checks both theme colors and is pending a device run.

## 15 December 2026 — Defer XAPK unpacking until Install

- Opening a filename or document identified as XAPK displays the available file metadata and an enabled Install button without staging the package. The browser/file-provider path reads display metadata only before the tap.
- Tapping Install launches the existing verified installation flow and shows Unpacking, Reading, and Installing on the same button. XAPKs with expansion data still require their existing explicit consent. Android supplies the installation confirmation.
- Debug build and app and core unit-test tasks succeeded. Six focused emulator tests passed, including the test proving that opening an XAPK creates no staged files. A synthetic XAPK reached Android's native confirmation after the Install tap. Canceling returned to the Install button.

## 15 December 2026 — Silent successful file deletion

- Successful APK or bundle deletion now refreshes the Library list without showing a success banner. A prior deletion error clears after a successful retry. Deletion errors and the confirmation flow remain available.
- Debug build and unit-test tasks succeeded. Both focused deletion tests passed on the temporary emulator, including removal of the target file and the absence of a banner after success.

## 15 December 2026 — Delete confirmation icon

- Added the matching outlined trash icon in the theme's error color beside the Delete file? heading. The dialog keeps its existing confirmation and cancel actions.
- App and core unit-test tasks and Android UI-test compilation succeeded. The updated deletion UI test checks the icon's alignment and is pending a device run.

## 15 December 2026 — Embedded icons on the APKs tab

- The existing background package scan loads each readable standalone APK's embedded app icon and uses it on the APKs tab. The icon comes from the archive's own resources. Bundles, invalid files and APKs without a readable icon keep their per-format glyphs.
- Small bitmaps are cached in memory for unchanged files. The on-disk scan index contains package metadata only. The debug build, unit-test tasks, and three focused emulator tests succeeded, covering the first-scan icon, default fallbacks and deferred XAPK unpacking.

## 15 December 2026 — Home storage card shortcuts

- Made the entire Installed apps card open Library's Apps tab and the entire Installer files card open the APKs tab. The existing file-access action continues to lead to APKs when permission is needed.
- App and core unit-test tasks and Android UI-test compilation succeeded. Emulator verification is pending APK packaging.

## 15 December 2026 — Directory sorts folders by installer count

- Directory gives priority to folders with the most readable installer files directly inside. Equal counts and folders without installer files are alphabetical. The same background count supplies the format icons and muted labels.
- App and core unit-test tasks and Android UI-test compilation succeeded. The Android tests cover repeated file formats, nested-folder exclusion, and the count and name ordering. Device execution is pending.
- Exported the requested APK as output/PureApps-Installer-1.6.1-test-2026-12-15-library-directory.apk. APK signature, archive integrity, alignment, and consistency with the previous build's identity and permissions were verified. Seven focused tests passed on the separate emulator, covering Home card destinations, APK icons, Directory folder count and ordering, file highlighting, folder label colors, and the delete confirmation.

## 15 December 2026 — More visible startup logo motion

- Added a visible scale and tilt to the outline, then a longer, separately timed slide and rotation for the green corner. The final logo stays visible briefly before Home. The transparent mark and centered name remain in place, and animation duration follows Android's motion settings.
- App and core unit-test tasks and Android UI-test compilation succeeded. The updated startup test measures how far the green corner moves across frames and is pending a device run.

## 15 December 2026 — Swap the Home storage cards

- Installer files appears before Installed apps, on the left in English left-to-right layouts and above Installed apps when the cards stack. Both cards retain their Library destinations.
- App and core unit-test tasks and Android UI-test compilation succeeded. The updated side-by-side assertion is pending a device run.

## 15 December 2026 — Close blank search on tab change

- Changing tabs clears an empty or whitespace-only Library search session. Searches with text keep their query and reopen when returning to their tab. Opening a second search retains the existing single-session behavior.
- App and core unit-test tasks and Android UI-test compilation succeeded. The Library regression covers both empty search and whitespace, and checks that real text still persists. Device execution is pending.

## 15 December 2026 — Keep package folders at the top in Directory

- Directory reads child folder package counts before showing its first list. It sorts by count descending, then by name, and keeps the last sorted listing visible when reopened during a background refresh. Document providers have a bounded time to return folder summaries.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. The updated Android tests cover package count, sort order, and retaining the listing on reopen. Device execution is pending.

## 15 December 2026 — Load XAPK details on browser handoff

- XAPKs opened through Android's Open with and Share flows now load review details on first open, including files handed off with a generic MIME type. These flows use the existing selected-file inspection and still require an explicit Install action. Opening an XAPK inside Directory continues to defer installation preparation.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. The new Android regression covers package metadata from a synthetic XAPK in Downloads. Device execution is pending.

## 15 December 2026 — Default Directory to most recent files

- Directory opens with the newest package files first. Manual sort choices apply until Directory is reopened, and folders retain their package-count order.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. The updated Android test covers the default and reopening after a manual sort. Device execution is pending.

## 15 December 2026 — Reduce the visual gap between package header actions

- Library and Directory use matching 28 dp action glyphs for a tighter visual gap while using the existing Material icon button touch targets.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. On-device visual verification is pending.

## 15 December 2026 — Updated phone test APK

- Exported output/PureApps-Installer-1.6.1-test-2026-12-15-updated.apk from the Debug build. Offline :app:assembleDebug, :app:testDebugUnitTest, and :core:testDebugUnitTest succeeded. The APK passed signature, alignment, archive integrity, and manifest allowlist checks. Its package name, signing certificate, and declared permissions match the previous Library and Directory test APK.

## 15 December 2026 — Return to the top after navigating away

- Library, Home, Directory, and Settings open at the top on return. Library keeps the search text and chosen filters. A Directory jump from a file's location still scrolls to that file.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. The updated Library test covers returning from App details with an active search. Device execution is pending.

## 15 December 2026 — Match Library and Directory header actions to Home

- Library and Directory now share Home's 21 dp header action icon size. Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. On-device visual verification is pending.

## 15 December 2026 — Match App details button heights

- Reinstall, Uninstall, and Open share a minimum height and grow together for longer labels in both the single-row and stacked layouts.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. App details UI tests now compare the action heights in both layouts. Device execution is pending.

## 15 December 2026 — Match destructive drop-down menus

- Clear history shares Delete file's drop-down component, including the rounded corners, width limits, item layout, and delete icon. Each action keeps its existing confirmation.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. On-device visual verification is pending.

## 15 December 2026 — Reuse browser XAPK details after restart

- The installer journal stores verified XAPK review metadata with a regular-file revision and device configuration. Reopening the same unchanged browser download restores the saved label, version, SDK requirement, file details, and certificate without unpacking. A changed or uncheckable source is inspected again. Install still verifies the selected package before Android confirmation.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. The Android regression covers a fresh ViewModel, staging-free reopen, and a same-size replacement at the original URI. Device execution is pending.

## 15 December 2026 — XAPK cache phone test APK

- Exported output/PureApps-Installer-1.6.1-test-2026-12-15-xapk-cache.apk from the Debug build. Offline :app:assembleDebug, :app:testDebugUnitTest, and :core:testDebugUnitTest succeeded. Signature, archive integrity, alignment, and manifest allowlist checks passed. The package name, signing certificate, and declared permissions match the prior test APK. The phone restart scenario is pending a device run.

## 15 December 2026 — Reduce repeated scanning and startup work

- Home and Library navigation reuse a loaded index. Foreground refresh, explicit Reload, and post-install and post-delete checks still scan as needed. Completed rows are published before the optional cache write.
- Warm startup skips the duplicate installed-storage query when the saved index supplies the overview. Later scans reuse labels, icons, and sizes for unchanged installed apps in the same locale while reading current permissions.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. Timing and interaction performance on older hardware are pending a device run.

## 15 December 2026 — Reduce work on older devices

- Library reuses its sorted rows when a search or format filter changes. Storage discovery reads size and timestamps in one metadata call on Android 8 and newer and retains the legacy file API on Android 7. Permission labels without useful text are looked up once per scan.
- Background archive previews use one worker on low-RAM devices or devices with four or fewer reported processors to reduce contention during interaction.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, :app:compileDebugAndroidTestKotlin, and :app:lintDebug succeeded. The JVM test exercises the legacy metadata fallback. Performance timing is pending on older hardware.

## 15 December 2026 — Retest on a constrained emulator

- A fresh JVM rerun passed 56 tests with zero failures or skips. Debug lint passed. Nine focused Android tests passed with zero failures or skips on a disposable two-core Android 16 emulator. Coverage included search, sorting, foreground scan, first scan publication, archive icons, recent downloads, and manual refresh.
- Corrected stale test setup and expectations for the APKs tab, foreground scanning, and keeping downloaded APKs after installation. No production code changes were needed. The emulator was stopped. Older Android versions and physical-device timing remain unverified.

## 15 December 2026 — Apply consistent press feedback

- Shared tap feedback highlights buttons and tappable rows using the navigation highlight strength. Filled buttons darken on contact, and outlined buttons, text buttons, cards, and list rows show a tinted highlight. Presses that turn into scrolling or cancellation do not activate the control.
- Offline Debug builds, app and core unit tests, and Debug lint passed. Four focused tests passed on the disposable two-core Android 16 emulator. The visual test checked Select XAPK file, View all, Home and Library package rows, installed app rows, Settings, Home navigation, Uninstall, Reinstall, and Open. Other tests covered narrow layouts and long-press deletion.

## 15 December 2026 — Press feedback phone test APK

- Exported output/PureApps-Installer-1.6.1-test-2026-12-15-press-feedback.apk from the Debug build. Offline assembly and app and core unit-test tasks succeeded. The package name, signing certificate, and permissions matched the previous test APK. Signature, alignment, archive integrity, and manifest allowlist checks passed.

## 15 December 2026 — Start Directory at Internal storage on every open

- Browse Directory and Select XAPK file both start a fresh Directory session at Internal storage. In the scoped-storage variant, Browse Directory starts at the previously granted folder's root. File location shortcuts still open their specific folder, and returning from a file review still restores the enclosing Directory session.
- Offline :app:testDebugUnitTest, :core:testDebugUnitTest, and :app:compileDebugAndroidTestKotlin succeeded. The updated Android test covers closing from a nested folder and reopening at Internal storage. Device execution is pending.

## 15 December 2026 — Share XAPKs before installation preparation

- Share on a deferred XAPK review now uses the selected original file, including when App details reopens from the browser cache. The existing read-grant check still runs before launching Android’s share chooser.
- Offline Debug assembly, app and core unit tests, and Debug lint passed. Four tests passed on the disposable Android 16 emulator, including capturing the native chooser intent with the original APK and XAPK attachments, sharing an XAPK reopened from the browser cache, and reopening Directory at Internal storage.

## 15 December 2026 — List a browser download only once

- Library and Home merge recalled browser selections with shared-storage scan entries when the system identifies them as the same file. Android provider paths identify supported downloads, and opaque browser grants can match the same local file revision. Older saved records are reconciled on startup when their provider still resolves them. File actions use the original grant or the exact scanned file. Separate copies remain visible.
- Offline Debug assembly, app and core unit tests, and Debug lint passed. Three focused tests passed on the Android 16 emulator, including upgrading a saved download record, retaining a separate copy with the same name and contents, and preserving XAPK sharing and the Home recent list.

## 15 December 2026 — Download fixes phone test APK

- Exported output/PureApps-Installer-1.6.1-test-2026-12-15-download-fixes.apk from Debug. Offline assembly and app and core unit-test tasks succeeded. Signature, alignment, archive integrity, and manifest allowlist checks passed. The package name, signing certificate, and permissions match the prior test APK.

## 16 December 2026 — Google Play launch audit

- Audited the current 1.3.5 working tree in Play mode. The normal release configuration check is blocked on owner identity, public URLs, support and signing. Built the unsigned APK and AAB in an isolated audit directory. Both manifest allowlists, bundle validation and static 16 KB alignment passed. `:app:lintRelease :core:lintRelease` reported zero errors and 17 warnings. The app and core JVM tests passed all 62 tests, and eight focused Android 16 tests passed.
- Reproduced the Home file-selection problem in the Android Downloads folder. An explicitly authorized test subfolder let the Play build hand a benign XAPK to native confirmation and complete installation. Cold process launches measured 403–605 ms on the Android 16 emulator. Physical Android 7 or 8 speed and a 16 KB runtime smoke test remain open.
- See [the launch audit](PLAY_LAUNCH_AUDIT.md) for the submission decision, policy and performance findings, and verification commands.

## 16 December 2026 — Open APKs from the Home install shortcut

- **Select XAPK file** opens the APKs tab. The direct-download edition uses the existing permission setup and background scan. The Play edition automatically opens Android's document picker so the user can select a file from Downloads. **Browse directory** remains the folder entry point.
- Reproduced the old Directory navigation in the updated Home test before changing the shortcut. `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:assembleRelease :app:lintRelease` passed for the local audit build with production signing validation excluded. The Play manifest allowlist passed. Four focused emulator tests passed and the Home test also passed with file access denied. On a local Play-mode APK, selecting a sample XAPK from Downloads opened App details.

## 16 December 2026 — Restore the Settings privacy policy link

- Restored **Privacy policy** in Settings under **About** using the configured HTTPS policy address. The Android intent test confirmed the link opens that address. The release still needs its approved installer-specific policy URL.
- `:app:assembleDebug :app:assembleDebugAndroidTest :app:lintRelease` passed in the local audit build, with release configuration validation excluded. Both focused Settings tests passed on Android 16. Release app lint reported zero errors and 15 warnings.

## 16 December 2026 — Prepare production build 135

- Recorded the approved release identity `com.pureapps.xapkinstaller`, version `1.3.5`, build `135`. The Play and direct release variants require API 26. Debug and QA continue to use the API 24 development floor. The release workflow checks the approved package ID and minimum API in both output manifests.
- `:app:assembleRelease :app:bundleRelease :app:assembleDirect :app:lintRelease :app:testDebugUnitTest :core:testDebugUnitTest` passed in the local unsigned verification build with release configuration validation excluded. All 62 unit tests passed. Bundletool and the packaged manifest checks passed. The universal direct APK contains arm64, armv7, x86 and x86-64 native libraries and passed 16 KB ZIP alignment.
- Production configuration validation requires the verified publisher, monitored support email, public installer privacy and corresponding-source URLs, and owner-controlled signing credentials. No production signing or publication took place. The approved website minimum supported build is `120`. Generate the update record from the signed universal APK's real byte length and SHA-256 before publishing the website feed.

## 16 December 2026 — Sign build 135 for website and Play

- Created separate owner-controlled RSA app-signing and Play upload keys outside the repository. Their generated passwords are stored in macOS Keychain. Signed the universal direct APK with the app-signing key and the Play AAB with the upload key. The release folder `../output/PureApps-APK-Installer-1.3.5-build-135` contains only signed artifacts, public certificates, checksums and the website update manifest.
- Verified the APK with `apksigner verify --verbose --print-certs` and `zipalign -c -P 16 -v 4`. Verified the AAB with `jarsigner -verify`, verified both signed fingerprints against the corresponding public certificates, and checked the AAB with Bundletool. The final APK and AAB manifests passed the build `135`, API 26 and package `com.pureapps.xapkinstaller` checks. The website manifest carries minimum supported build `120` and matches the signed APK's byte length and SHA-256.
- Installed the exact signed website APK on an Android 16 emulator and confirmed Home loaded. Bundletool-generated Play-mode splits signed locally with the same app-signing key then replaced that installation successfully and launched. This checks Android's update compatibility with the shared certificate. Actual Play signing and delivery remain to be verified through Play Console.
- At the owner's direction, the local signed artifacts retain blank publisher, support, privacy and source fields. The regular production metadata validation remains enabled. The website APK, website update manifest and Play bundle have not been uploaded. To preserve cross-channel updates, provision the website app-signing key in Play App Signing and separately register the Play upload key. Confirm the signing certificate that Play delivers before public rollout.

## 16 December 2026 — Re-sign build 135 with the Settings privacy URL

- Set the release privacy URL to [PureApps privacy policy](https://pureapps.com/privacy/). Rebuilt with `:app:assembleDirect :app:bundleRelease` and signed both outputs with the existing keys. Both packaged manifests still identify `com.pureapps.xapkinstaller` version `1.3.5`, build `135`, minimum API 26. The prior and updated public signing certificates match byte for byte.
- The signed AAB contains the configured privacy URL. The updated signed APK installed over the previous build 135 and its Settings button opened the requested page in Android's browser. Bundle validation, APK alignment and release checksums passed. The updated files and regenerated website update manifest are in `../output/PureApps-APK-Installer-1.3.5-build-135-privacy`. No Play Console or website upload was performed.

## 16 December 2026 — Recheck final signed build 135 for Google Play

- Reverified the signed AAB and direct APK with Bundletool, `jarsigner`, `apksigner`, `zipalign` and their release checksums. The signed Play manifest and all four native variants passed the permission and static 16 KB checks. `:app:lintRelease :core:lintRelease :app:testDebugUnitTest :core:testDebugUnitTest` completed with release configuration validation excluded. The reports contain 62 passing unit tests, zero lint errors and 30 warnings.
- Generated local device splits from the final Play AAB and tested an end-to-end synthetic XAPK installation from Downloads on Android 16, including first-use installation permission, Android confirmation and reinstatement of the Reinstall button after cancellation. The live policy still covers the web catalog. Play Console inspection was unavailable because its browser origin check denied access. See the [final signed build recheck](PLAY_LAUNCH_AUDIT.md#final-signed-build-135-recheck) for production prerequisites. No release was submitted.

## 16 December 2026 — Apply the website minimum build to Google Play installs

- The Play and website production variants now use the same update feed for optional and required notices. A build below `minSupportedBuild` shows the existing non-dismissible required dialog and blocks new package installations. Both update actions open the package listing on Google Play. The Play dialog omits the website APK's file size. The Play build's local APK self-update restriction remains in place.
- The build-variant regression test failed before the change and passed afterward. `:app:testDebugUnitTest :core:testDebugUnitTest :app:bundleRelease :app:assembleDirect :app:lintRelease` passed with production signing validation excluded. There were 64 passing unit tests. Bundletool and the Play manifest audit passed, and the feed URL was verified in the newly built AAB. The previously signed build 135 has not been replaced. No live update metadata or signed release was published.
- All three update-dialog tests passed on the Android 16 emulator. They covered Back dismissal, the required and optional dialog actions, and omitting the website APK size for the Play prompt.
- Release the matching build to the applicable Google Play users before raising the minimum. For build 136, a minimum of 136 requires existing builds below 136 to update after their next successful check. Publish the real signed website APK metadata in the shared feed. The example SHA-256 currently served by the live record is rejected by the parser.

## 16 December 2026 — Sign Play build 135 with the shared update feed

- Rebuilt `:app:bundleRelease` and checked the app and core unit tests. Signed the rebuilt AAB with the existing Play upload key. `jarsigner`, Bundletool, the Play manifest audit, and the original certificate comparison passed. Verified package `com.pureapps.xapkinstaller`, version `1.3.5`, build `135`, minimum API 26, target API 36, the Settings privacy URL and the shared update feed in the signed output.
- Local device splits generated from the signed AAB installed and launched on Android 16. Settings showed **Check for updates**. The live feed still serves sample artifact metadata, so this smoke test does not establish a live forced-update rollout.
- The new Play bundle is in `../output/PureApps-APK-Installer-1.3.5-build-135-play-update`. No website APK was generated, the live update JSON was left unchanged, and nothing was uploaded to Play Console.

## 16 December 2026 — First-launch analytics disclosure and signed Play bundle

- Home shows the existing Plausible disclosure once when analytics is configured and the installation has no recorded choice. **Allow analytics** starts reporting in the current visit. **Keep off** or dismissing the prompt records a local choice without enabling reporting. Existing choices are preserved, and a mandatory update retains priority.
- `:app:bundleRelease :app:testDebugUnitTest :core:testDebugUnitTest :app:lintRelease` passed with production metadata validation excluded. All 66 unit tests passed, including the two consent regressions with a fake collector. Release app lint reported zero errors. The AAB passed signature, certificate, bundle and Play manifest validation. The signed bundle retains `com.pureapps.xapkinstaller`, version `1.3.5`, build `135`, the privacy link and the shared update feed.
- Locally signed Play device splits generated from that AAB showed both consent buttons on a fresh Android 16 emulator launch. **Keep off** persisted after a full process restart and the Settings switch stayed off. No production analytics opt-in was performed. The updated AAB is in `../output/PureApps-APK-Installer-1.3.5-build-135-analytics`. No Play Console upload was performed.

## 17 December 2026 — Signed third-party distribution APK

- Rebuilt the direct variant from the current source with the previously approved release identity and metadata configuration. Offline ` :app:assembleDirect :app:testDebugUnitTest :core:testDebugUnitTest` succeeded with production metadata validation excluded as in the previous local signing run. Cached test reports contain 66 tests and zero failures, errors or skips.
- Signed the universal APK with the existing owner-controlled app-signing key. Verified the original certificate fingerprint, v2 APK signature, 16 KB ZIP alignment, archive integrity, four ABIs, manifest allowlist, package ID, version/build, minimum/target SDK, privacy URL and shared update-feed URL. The direct variant retains its user-granted file access and its existing analytics-off configuration.
- Output is in `../output/PureApps-APK-Installer-1.3.5-build-135-third-party` with a SHA-256 checksum. Installation of this exact APK on a device remains unverified. No store submission or update-feed publication was performed.

## 17 December 2026 — Android TV preview

- Added a TV launcher entry, banner and optional Leanback feature, with scoped visibility for TV launch activities. The shared package ID and phone UI remain in place. System appearance defaults to dark on TV; explicit light and dark choices still work.
- Added the TV Home, Library, installed-app list, History, Settings and App details layouts. The icon-only sidebar expands on remote focus and content widths use the expanded rail width as their sizing reference. The existing package glyphs, package selection, permission setup, history, settings controls and install/confirmation/result actions are reused. Directory, help, licences and terms reuse the existing screens.
- Offline debug and direct assembly, debug Android-test assembly, app and core unit tests and release-variant vital lint passed. All 66 JVM tests passed. The targeted ProductTvTest passed in an emulator with TV-mode configuration injected into Compose. It exercised D-pad sidebar focus, library selection and the existing install action. No physical Android TV or dedicated TV emulator run was completed.
- Signed the universal TV test APK with the existing production app-signing certificate. APK signature, 16 KB alignment, archive integrity, scoped manifest, supported ABIs, package/version and TV launcher/banner metadata passed. The signed artifact is in ../output/PureApps-APK-Installer-1.3.5-TV-test. It is a local test artifact with version 1.3.5 and build 135, and has not been submitted to any store.

## 17 December 2026 — TV horizontal navigation

- TV focus now moves between page controls before entering the sidebar. Permission cards explicitly move left from installation access to file access when both are available. The sidebar still focuses the current page.
- Offline `:app:assembleDebugAndroidTest :app:assembleDirect :app:testDebugUnitTest` passed for local preview. All ten `ProductTvTest` instrumentation tests passed on the TV emulator.
- Installed the signed local preview and verified remote navigation on Home: Grant access to Select XAPK file, Browse directory to Browse apps, then Home in the sidebar. No physical TV was tested.

## 17 December 2026 — TV permission spacing

- Moved the two-column permission heading and cards upward by 24 dp, leaving the step indicator and Show APKs button at their previous position. The TV layout retains scrolling when space is limited.
- Offline debug/direct and instrumentation APK assembly and app unit tests succeeded. All ten TV instrumentation tests passed. Verified the card and footer positions visually in the signed TV preview on the emulator.

## 17 December 2026 — TV package ID layout

- Preview fields now measure the label and value against the actual available width, allowing compact labels and a right-aligned single-line value where possible. Oversized IDs use a full-width row below the label. TV App details uses the same available-width rule for package IDs.
- Regression test reproduced the two-line PureApps ID before the fix. Offline debug/direct assembly and app unit tests passed; all eleven TV instrumentation tests passed, covering inline and stacked IDs. Verified `com.pureapps.xapkinstaller` on one line alongside the label in the signed TV emulator preview.

## 17 December 2026 — TV first-installed date verification

- Library and App details already use the shared local-calendar date formatter. Added a TV regression test for Today, Yesterday, and an older formatted date. Debug and Android-test assembly succeeded and the targeted test passed. The signed TV preview showed Today next to First installed for PureApps. No production code change was needed.

## 17 December 2026 — TV App details entry focus

- App details now requests focus on its Back button when opened, keeping the sidebar collapsed. Left from Back continues to open the Library sidebar intentionally.
- Confirmed the original focus regression, then passed the updated test alongside all thirteen TV instrumentation tests. Offline debug/direct assembly and app unit tests also passed. Installed the signed preview and visually confirmed the collapsed sidebar on an installed app details screen.

## 17 December 2026 — TV location popup focus

- File-location dialog actions use the TV target style so the focus background and border cover the same shape. Added pixel checks on each edge of Done and Copy path.
- Reproduced the incomplete highlight, then passed all fourteen TV instrumentation tests. Offline debug/direct assembly and app unit tests passed. Installed the signed preview and confirmed remote focus fills the Copy path button.

## 17 December 2026 — TV technical-details focus order

- Static selectable text, including inline and stacked package IDs, is excluded from TV remote focus within Technical details. The APK location and Permissions controls remain focusable.
- Reproduced the missed first Down press, then passed all fifteen TV instrumentation tests and offline debug/direct assembly plus app unit tests. Verified the signed emulator preview moves directly from Installed APK location to Permissions with a single Down press.

## 17 December 2026 — TV expanded permission scrolling

- Expanded permission disclosure handles remote Up/Down scrolling, and the Technical details focus group reveals remaining content before Up can move focus to the header.
- Reproduced the premature move to the Play Store action. All sixteen TV instrumentation tests passed, including scrolling through ten permissions and returning to the top. Offline debug/direct assembly and app unit tests succeeded. Installed and verified the signed emulator preview with the PureApps permissions expanded.

## 17 December 2026 — TV app statistics alignment

- Centered each line of metric labels and values. App details uses equal-width columns and matching spacing for both rows, so longer version values and dates wrap without shifting left.
- Regression test reproduced the version alignment using `3.0.2 (44-17ea75d)` and verified the center of each wrapped line after the fix. All seventeen TV instrumentation tests passed; offline debug/direct assembly and app unit tests succeeded. Installed the signed TV preview.

## 17 December 2026 — TV App details header

- Removed the Share action from TV App details, retaining the Play Store action for eligible apps. The TV test now checks a shareable app for the absent Share icon and visible Play Store icon.
- Offline debug/direct assembly and app unit tests passed, as did all seventeen TV instrumentation tests. Installed and checked the signed TV preview.

## 17 December 2026 — TV header icon focus

- Shared header icon actions use a full-area rounded TV target with matching focus background and border, including Library, Directory, History and App details. Mobile header icon styling retains the existing Material buttons.
- Added pixel checks for the focus fill on the header icons across those pages. Offline debug/direct assembly and app unit tests succeeded, and all eighteen TV instrumentation tests passed. Installed the signed TV preview.

## 17 December 2026 — TV APK search permission routing

- Search on the APK permission screen focuses the outstanding file or installation permission. When permissions are granted but setup is pending, it focuses Show APKs. Search resumes normally after setup, and open search is cleared if permission setup reappears.
- Offline debug/direct assembly and app unit tests passed. All nineteen TV instrumentation tests passed, including all permission states and normal search. Verified Search focuses Allow file access without showing the text field on the signed TV preview.

## 17 December 2026 — TV search active state and Back

- Library search highlights the active search icon, closes an empty search when the keyboard is dismissed, and restores focus to Search. Nonempty searches remain open when the keyboard closes. Permission routing remains available while APK setup is pending.
- Offline debug/direct assembly and app unit tests passed, and all twenty TV instrumentation tests passed after waiting for the IME transition. Installed the signed preview and verified both empty and nonempty Back behavior on the TV emulator.

## 17 December 2026 — TV Library sort position

- Library sorting and APK format filtering reset the list to item zero and focus the first matching row after the new order is applied. The preview follows that row.
- Reproduced the offscreen first app after sorting by name. Offline debug/direct assembly and app unit tests passed, and all twenty-one TV instrumentation tests passed, including name, size and repeated sorting in a 24-app list. Installed the signed preview and verified Name selects Daily Planner at the top of the emulator app list.

## 17 December 2026 — TV App details spacing

- The app information section uses the available width beside the fixed-width Technical details card. App names use a single adaptive line, with more horizontal space between metrics and increased vertical separation between the title, statistics rows and action buttons.
- Reproduced the two-line PureApps title before the layout change. Offline debug/direct assembly and app unit tests succeeded, and all twenty-two TV instrumentation tests passed, including the title and spacing checks. Installed the signed preview and visually verified PureApps APK Installer fits on one line.

## 17 December 2026 — TV Technical details inline rows

- TV uses compact natural-width labels and right-aligned single-line values for app name, install source and location. Installed APK location displays a short `/data/app/…/base.apk` path, with the original full path retained in the popup. Phone detail layout remains unchanged.
- The inline-row and path-popup regression passed alongside all twenty-three TV instrumentation tests. Offline debug/direct assembly and app unit tests passed. Installed the signed TV preview and verified all requested rows visually.

## 17 December 2026 — TV app title spacing

- Reduced the App details icon-to-title gap from 14 dp to 8 dp. The targeted layout regression and offline debug/direct assembly and app unit tests passed. Installed and checked the signed TV preview.

## 17 December 2026 — TV rating dialog initial focus

- Opening the rating dialog with the TV remote focuses the fifth star, leaving the rating unset until the user presses Select. The targeted instrumentation regression passed, as did offline debug/direct assembly and app unit tests. Verified with D-pad navigation on the signed TV preview.

## 17 December 2026 — TV Help initial focus

- Help now initially focuses Which files can I install? on TV. The targeted Help focus and outline test passed, as did offline debug/direct assembly and app unit tests. Verified the initial selection using the TV remote on the signed preview.

## 17 December 2026 — TV Library active tab background

- The current APKs or Apps tab retains the TV selected background while remote focus moves between controls. The targeted active-tab color regression passed for both tabs, as did offline debug/direct assembly and app unit tests. Installed and visually checked the signed preview.

## 17 December 2026 — TV Settings switch spacing

- Grouped the two app visibility switches with reduced vertical spacing on TV while retaining 56 dp focus targets. The targeted sidebar and Settings layout test, offline debug/direct assembly and app unit tests passed. Installed and visually checked the signed TV preview.

## 17 December 2026 — TV filled button focus outline

- Filled TV buttons now draw a contrasting external outline with a 2 dp gap and 2 dp stroke. The green fill retains its complete height instead of being covered by an inner white border. Shared filled actions use the same TV-only treatment.
- Reproduced the light-theme issue and passed the new pixel regression and all twenty-six TV instrumentation tests. Offline debug/direct assembly and app unit tests passed. Installed the signed preview and visually verified Select XAPK, Allow file access and Open in the light theme.

## 17 December 2026 — Select XAPK permission entry focus

- Select XAPK on TV Home now focuses the next pending permission or Show APKs on arrival in Library. Normal sidebar navigation retains its existing focus behavior. All three targeted TV navigation tests, offline debug/direct assembly and app unit tests passed. Installed the signed preview and verified the Home action focuses Allow file access directly.

## 17 December 2026 — TV Settings viewport fit

- Reduced vertical padding and spacing in TV Settings cards while retaining the existing control heights. The standard Settings page now fits fully within the emulator viewport, with scrolling still available for larger fonts or additional content. The no-scroll regression and sidebar navigation test passed, as did offline debug/direct assembly and app unit tests. Installed and visually verified the signed preview in light theme.

## 17 December 2026 — TV open-source license entry focus

- The GNU General Public License v3 row receives initial TV focus whenever the license overview opens. Both targeted license tests passed, including document scrolling and focus-outline spacing. Offline debug/direct assembly and app unit tests passed. Installed the signed preview and verified initial focus through Settings with the TV remote.

## 17 December 2026 — TV reading page widths

- The Open-source licenses overview and both full license documents use a TV reading width of up to 1080 dp. Help uses the wider reading layout and gives its question column more space. Terms already fills the page. Mobile reading widths remain unchanged. All three targeted Help/license layout and scrolling tests passed, as did offline debug/direct assembly and app unit tests. Installed and visually verified the signed TV preview.

## 17 December 2026 — TV child-page return focus

- Opening a child screen remembers the originating TV control. Back restores that focus, including Library file rows, Home navigation actions, History review actions, Settings links, and Directory entries. The license overview remembers which license was opened. Library selection and ordering are retained for child-screen returns.
- Offline debug/direct assembly and app unit tests passed. All thirty TV instrumentation tests passed, including new app-details and nested-license focus regressions. The signed preview passed signature, manifest, alignment, and ABI checks and was installed on emulator-5586. Verified with remote input that returning from Directory restores focus to Browse directory on Home. Individual Directory file/folder and History return paths remain to be exercised manually.

## 17 December 2026 — TV sidebar title alignment

- Moved the expanded sidebar title 6 dp toward the logo while retaining its two-line centered alignment. Offline direct assembly, signature, manifest, alignment and ABI verification passed. Installed the updated preview on emulator-5586 and confirmed the title shifted 12 pixels left with the same width and height.

## 17 December 2026 — TV Home Down navigation

- Down from Select XAPK file explicitly focuses Browse apps. Right from Browse apps still moves to Browse directory. Reproduced the focus issue in the new remote test before the fix; both the new regression and the existing permission-entry regression passed afterward. Offline debug/direct assembly and signed preview verification passed. Updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV Recent downloads Left navigation

- Left from Recent downloads' Grant access button now focuses Home in the sidebar and expands it. The storage card Grant access still moves left to Select XAPK file. The amended sidebar regression reproduced the issue before the fix and passed afterward, alongside the Home Down regression. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV Directory permission entry focus

- When Directory opens on TV without file access, the Allow Files access button receives initial focus. Verified the amended Home-to-Directory regression failed before the fix and passed after it; the sidebar navigation regression also passed. Offline debug/direct assembly and signed preview verification passed. Updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV Directory permission directional focus

- On the TV Directory permission prompt, Left, Right and Down keep focus on Allow Files access. Up explicitly focuses Back; Down from Back returns to the permission button. The amended regression failed before the fix and passed afterward, alongside the sidebar navigation test. Offline debug/direct assembly and signed preview verification passed. Updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV installed APK path punctuation

- The shortened installed APK location uses three adjacent literal periods between slashes, for example `/data/app/.../base.apk`. The full path remains accessible through the existing location dialog. Both technical-details and location-dialog regressions passed. Offline debug/direct assembly and signed preview verification passed. Updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — Persisted startup appearance

- The first app frame waits for the journal's saved appearance. The startup logo uses that appearance while Home preloads. Android 12+ receives the app-specific night mode, so subsequent platform splash screens match the saved choice; UI-mode changes update the current activity without recreating its navigation. The TV System appearance retains its existing dark default. Android 11 and older skip the system-themed preview window so the app can draw its own themed startup screen.
- The new cold-launch test reproduced the missing Android night-mode synchronization before the fix, then passed for Dark, Light, and TV System on API 36. The existing startup theme and saved-appearance regressions passed, all 31 TV instrumentation tests passed, and offline debug/direct assembly and app unit tests passed. Signed preview verification passed; installed and launched it on emulator-5586. Native splash behavior on API 26–30 has not been exercised on a device.

## 17 December 2026 — TV privacy policy navigation

- TV Settings opens the configured privacy URL in the existing restricted legal-document viewer, avoiding the TV browser placeholder. Back returns to Settings, with focus restoration for the initiating row. Mobile retains its existing external privacy link and Terms retains its existing behavior.
- The TV privacy routing regression failed before the fix and passed afterward, alongside the Terms and Settings return-focus regressions. Offline debug/direct assembly, app unit tests, and signed preview verification passed. Installed the signed preview on emulator-5586, opened Privacy policy and verified that the live page rendered, then returned to Settings.

## 17 December 2026 — TV local app data dialog

- The App data on this device dialog uses a wider, responsive TV layout (up to 740 dp) with remote-scrollable text and the standard TV dialog action. The Done focus background now covers its complete button. Mobile uses the existing dialog width and action.
- The new width regression reproduced the narrow dialog before the fix. Both app-data and location-button focus regressions passed afterward. Offline debug/direct assembly and signed preview verification passed. Installed the preview and visually verified all three paragraphs and the complete Done focus fill in the light theme on emulator-5586.

## 17 December 2026 — TV reading scroll indicators

- The Open-source licenses overview, GNU and Apache documents, Help and the app-data text panel now reuse the existing list scrollbar on TV. It reflects the current vertical position, appears during scrolling and fades shortly after scrolling stops. The existing mobile Apps scrollbar retains the same behavior.
- The license regression detected the absent indicator before the change and passed afterward, capturing a visible thumb during scrolling on all three license screens. Help and app-data dialog regressions also passed. Offline debug/direct assembly and signed preview verification passed; installed and launched the update on emulator-5586.

## 17 December 2026 — TV Settings left navigation

- Left from the app visibility and Help & feedback cards directs focus to Settings in the sidebar, preserving horizontal navigation within the separate Appearance controls. The extended sidebar test reproduced the problem before the fix and passed afterward for Show installed apps, Show system apps, Rate, and Help. The nested license return-focus regression also passed. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV Settings card dividers

- Settings action cards now draw dividers only between their action rows. Help and Terms of Service are the final rows in the default configuration; optional Support or Source becomes the final row when present. Removing the trailing divider and its preceding gap restores equal card edge padding.
- The pixel regression reproduced the trailing line and passed after the change, confirming the middle dividers remain and the cards fit without scrolling. The sidebar navigation regression passed as well. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV hidden installed-apps empty state

- The Apps tab shows “Installed apps are hidden” and “Turn on Show installed apps in Settings.” when the installed-apps setting is off. The state reflects the preference itself, including devices with no indexed apps; when enabled, the normal empty-state message remains.
- The new TV regression failed on the generic empty message before the fix and passed afterward for both hidden and enabled states. Sorting and Settings layout tests, debug/direct assembly, app unit tests and signed preview verification passed. Installed the preview and verified both message lines on emulator-5586 with the existing disabled preference.

## 17 December 2026 — TV main-page exit confirmation

- Back on Home, the Library APKs and Apps tabs, History, and Settings opens a confirmation with Cancel initially focused. Exit closes the app task; Cancel or Back dismisses the confirmation. Child-page and search Back handling retain their existing behavior.
- The new main-page test reproduced the missing confirmation before the fix and passed for all five main-screen states, Cancel, dialog Back, Exit, and child-page Back. The empty-search and nested-license Back regressions also passed. Offline debug/direct assembly, app unit tests and signed preview verification passed. Installed the preview on emulator-5586, verified the Cancel focus and dismissal, selected Exit and confirmed the TV launcher appeared, then relaunched the app.

## 17 December 2026 — TV Directory file-count panel

- Removed the Directory's left-side file-count panel on TV. Breadcrumbs, folders, files and the empty-state message now use the available content width, with the empty message centered. The wider non-TV directory retains its existing layout.
- The extended Directory regression reproduced the redundant count before the change and passed afterward, verifying the empty and populated layouts and existing permission focus. The header focus regression also passed. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV Library certificate preview

- Increased the Library's right preview card from 46% to 56% of the expanded-rail content width, subject to available space, while preserving the existing list width and a minimum 16 dp gap. Reduced preview padding and row spacing. SHA-256 values retain full wrapping; overflow can be reached by moving Right into the preview and scrolling with the remote. Switching selected files resets the preview scroll.
- The new fixture regression reproduced the clipped certificate (22 visible pixels of an 88-pixel text layout), then passed with the complete value visible. An extended fixture verified remote scrolling with multiple certificates; list divider and return-focus regressions also passed. Offline debug/direct assembly and signed preview verification passed. Installed the preview and visually verified the full certificate in the Media Player APK panel on emulator-5586.

## 17 December 2026 — TV App details heading spacing

- Added 10 dp between the focused Back control and the adjacent TV page heading. The header layout regression verifies at least 8 dp of clearance, and both header-focus and collapsed-sidebar entry tests passed. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV file date metric

- For uninstalled APK and bundle details, File date now occupies the fourth metric column after Version, App size and Requires. The separate date row was removed. Missing dates use a blank value, and the existing Today/Yesterday/date formatting is retained.
- The new alignment regression reproduced the separate date row before the change and passed afterward. Installed-app metric spacing and long-version alignment tests passed too. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV App details column gap

- Increased the gap between the left summary/actions and the right technical details card from 32 dp to 52 dp. The weighted left section is correspondingly narrower; the right card keeps its existing width. The four-metric alignment and gap assertion, installed metric spacing, and long-version alignment tests passed. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV folder icon focus fill

- The App details folder button now uses the shared TV icon action, with a full rounded-rectangle focus fill and existing location action. The pixel regression reproduced the incomplete circular fill and passed afterward at all four edges; technical-details layout regression also passed. Offline debug/direct assembly and signed preview verification passed; updated emulator-5586 and the TV preview launcher.

## 17 December 2026 — TV Library file path wrapping

- File location in the right Library preview uses a single line when the full path fits at a readable 13–15 sp size. Longer paths retain wrapping and the exact value. The regression reproduced the unnecessary two-line break and passed after the change, including full certificate visibility and overflow scrolling; list-selection divider regression also passed. Offline debug/direct assembly and signed preview verification passed. Verified the full sample Download path on one line in the signed TV emulator preview.

## 17 December 2026 — Updated signed TV test APK (18:46)

- Delivered `../output/PureApps-APK-Installer-1.3.5-TV-test-2026-12-17-1846.apk`, identical to the latest verified preview with all subsequent TV layout, navigation, focus, startup appearance, privacy and scrolling changes. Package `com.pureapps.xapkinstaller`, version 1.3.5, build 135, min SDK 26, target SDK 36, four ABIs.
- All 36 TV instrumentation tests passed against the latest source. Reverified APK signature and 16 KB alignment, then installed the exact delivered APK and launched it on emulator-5586. SHA-256: `fa97cbd7334f77ef418545e30eeb633fa0985554fcf9945d0f9b064ce48b1413`.

## 17 December 2026 — Fresh TV APK export

- Ran a fresh offline direct build with all 91 tasks executed. Signed and verified the new output, including signature, manifest, 16 KB alignment and four ABIs. Exported `../output/PureApps-TV-1.3.5.apk` with the same package, version, build and signing certificate. The reproducible build produced identical SHA-256 to the previous verified APK. Installed and launched the new export successfully on emulator-5586.

## 17 December 2026 — TV APK transfer diagnostics

- LocalSend reported HTTP 500 on the physical TV. The current APK passed ZIP integrity and signature verification and has the same size as the earlier TV export. Created a byte-identical copy with a unique filename, `../output/PureApps-TV-135-transfer-20261217.apk`, to test possible receiving-file name conflicts. The physical TV is not connected to adb; LocalSend's receiver-side error and successful transfer remain unverified.

## 17 December 2026 — TV file access settings compatibility

- Android's package-specific All files access settings activity may be absent on some TV models. The request now tries the app-specific screen, then the system-wide All files access screen. If both are unavailable, it displays manual instructions and tries the normal Android Settings screen (or app details). Actual file scanning still requires Android's granted permission.
- The new regression simulates missing and inaccessible activities and verifies the fallback order. Both TV permission-entry tests and app unit tests passed. Offline debug/direct assembly and signed preview verification passed. Exported `../output/PureApps-TV-1.3.5-file-access.apk` and installed/launched it on emulator-5586. The physical TV's available settings screens and actual permission grant remain unverified. SHA-256: `f07d8ab0b0ae4a38139f1c9d6081887299de9ca24af085fca393d65df25030c9`.

## 17 December 2026 — TV direct App info fallback

- If neither Android's app-specific nor general All files access activities can open, PureApps now opens its own App info page first, matching the physical TV workflow reported by the user. General Settings remains the final fallback. The direct manifest and Android-granted access checks are unchanged; Files & Media permission on modern scoped-storage apps is not assumed to grant access to all downloaded APKs.
- The amended regression failed on the previous Settings-first order and passed on the App-info-first order. TV permission focus, offline debug/direct assembly and signed preview verification passed. Exported `../output/PureApps-TV-1.3.5-app-info.apk`, installed and launched on emulator-5586. The Android 11 physical TV's permissions UI and grant remain unverified.

## 17 December 2026 — TV picker without All files access

- The TV Directory permission page now offers Choose a file alongside Allow Files access. Down from the permission button selects the new action; the original permission button retains initial focus. The picker requests the Downloads location, using Android's document picker first and a compatible file-manager picker second. It obtains only the selected file read grants; file validation and Android installation confirmation are unchanged. If neither picker exists, the app explains that the user can open the package from a TV file manager.
- The amended Directory regression reproduced the missing action and passed after implementation. The picker regression verified the Downloads URI, read-only grants, fallback order and unavailable-picker result. Main-page exit regression, app unit tests, offline debug/direct assembly and signed preview verification passed. Exported `../output/PureApps-TV-1.3.5-file-picker.apk`; installed and launched on emulator-5586. The emulator has neither native picker handler, so actual picker browsing on the physical TV remains to be tested. SHA-256: `aa35a2807a64a854a06a63fade12d2a28db6f42ece9d76947bc693966239dc39`.

## 17 December 2026 — TV Browse directory launches picker directly

- On TV without All files access, Browse directory now opens the user-selected file picker immediately, with the Directory screen available behind it. On the fallback screen Choose a file is the primary, initially focused action; Allow Files access remains optional. TVs with full file access keep the built-in directory, and mobile browsing retains its existing behavior.
- The new model regression reproduced the previous missing picker effect and passed afterward. The Downloads picker/fallback and Directory focus regressions, app unit tests, offline debug/direct assembly and signed APK verification passed. Exported `../output/PureApps-TV-1.3.5-direct-picker.apk` and installed/launched it on emulator-5586. The physical TV still needs a compatible Android document or file-manager picker; actual browsing there remains unverified. SHA-256: `9ecfd07f73edabf9022742ddbef01a05de22efb04c2a0f9fbcde5f28f09708fe`.

## 17 December 2026 — Android 11 TV Files and media permission entry

- The owner's File Manager+ 3.8.5 screenshots show App info → Permissions → Files and media → Allow all the time, followed by Android's confirmation. Android 11's AOSP `AppPermissionFragment` and `AppPermissionViewModel` confirm that the TV permission group supports the user-granted All files access option. PureApps' direct manifests previously ended `READ_EXTERNAL_STORAGE` at API 29, so the group was missing on API 30. Both direct manifest overlays now declare it through API 30, with the existing `MANAGE_EXTERNAL_STORAGE` declaration and `Environment.isExternalStorageManager()` access check intact. The Play release manifest does not request either broad storage permission.
- Updated the manifest audit, which failed against the previous merged manifest and passed against the rebuilt direct and Play manifests. Offline direct assembly and debug unit tests passed. Verified existing certificate, APK signature, alignment, manifest and four ABIs. Exported `../output/PureApps-TV-1.3.5-android11-files-access.apk`, installed and launched the exact signed APK on API 36 emulator-5586. Physical Android 11 TV permission display, grant and file access still require owner testing. SHA-256: `b650b2771d4a837dbe5adcbc0e8933f70240233ca242909c3f80a392d9b7542a`.

## 17 December 2026 — TV Directory permission instructions

- The owner confirmed the Android 11 Files and media grant works on their TV. Browse directory now opens the in-app permission prompt without launching an individual file picker in device-access builds. Removed Choose a file from that prompt and restored initial D-pad focus to Allow Files access, with Up leading to Back. The centered description and TV-specific settings toast explain the Permissions / Files and media sequence; English and Arabic resources updated.
- The revised TV focus regression failed before the fix and passed afterward. The Directory model and settings fallback regressions also passed (3 tests). Offline debug/direct assembly, debug unit tests and signed-preview checks passed. Installed and launched the signed preview on emulator-5586 and updated the preview launcher. The revised text and flow on the physical TV remain to be verified.

## 17 December 2026 — TV access instructions on permission button press

- All TV Allow Files access actions on Android 11 and later now show the existing Files and media instructions before opening Android settings, including the direct settings route. The fallback emits the instruction only once per press. Mobile fallback behavior is preserved.
- Both the new one-message ordering regression and the existing settings fallback regression passed. Offline debug/direct assembly and debug unit tests passed, signed preview verification passed, and the updated preview was installed and launched on emulator-5586. Physical-TV toast rendering remains to be checked.

## 18 December 2026 — TV Library inline file location

- Library preview no longer forces the File location value below its heading. It fits the full path beside the heading, using the existing readable 13–15 sp range if needed. Longer paths use the full-width row with wrapping, preserving the exact location; certificate layout and scrolling remain intact.
- Added a short Download path alignment assertion to the existing Library preview regression, which reproduced the stacked row before the change and passed afterward. The App details inline row regression also passed (2 TV tests). Offline debug/direct assembly, debug unit tests and signed preview verification passed; installed and launched the updated preview on emulator-5586 and updated the preview launcher.

## 18 December 2026 — TV rating submit focus

- The rating dialog still initially focuses the fifth star. Selecting any star with the TV remote enables and immediately focuses Submit feedback, including when selecting the same rating again. The focus handoff happens after the button has been enabled. Mobile behavior is preserved.
- The amended TV rating test reproduced the missing focus handoff and passed afterward for five stars, four stars, and repeated selection. Offline debug/direct assembly, debug unit tests, signed preview verification and installation/launch on emulator-5586 passed. Updated the TV preview launcher.

## 18 December 2026 — TV Settings horizontal focus

- Help, Rate and Show system apps now route D-pad Right directly to Check for updates when that action is available. D-pad Left from every About control routes to the System appearance option. Left-side navigation to Settings and the existing appearance option navigation are retained.
- Added a TV regression covering all three rightward transitions and six About rows. It reproduced the previous focus failure and passed after the change. Existing Settings layout and sidebar navigation regressions passed (3 tests total). Offline debug/direct assembly and debug unit tests passed, signed preview checks passed, and the updated preview was installed and launched on emulator-5586. Updated the TV preview launcher.

## 18 December 2026 — TV privacy policy remote scrolling

- TV privacy policy uses a WebView that handles Up/Down before internal web link navigation. Each press moves 45% of the visible document height; Up at the top transfers focus to the app's Back button. The original legal URL and WebView security settings remain unchanged, as does mobile scrolling.
- The synthetic long privacy document with a focusable site logo reproduced slow/default key navigation and passed after the WebView dispatch change, including Down from Back, substantial scroll distance, return to the top, and Back focus. Offline debug/direct assembly, debug unit tests and signed preview checks passed. Installed and launched the updated preview on emulator-5586 and updated the TV preview launcher. Physical-TV behavior remains to be checked.

## 18 December 2026 — TV Terms of Service remote scrolling

- Both legal pages now share the same TV document frame and remote scroll handling. Terms of Service advances by 45% of the viewport per Up/Down press and transfers focus to its Back button at the top, preserving its existing website-opening action. Mobile presentation is preserved.
- The new Terms regression reproduced slow scrolling before the shared-frame change. Both legal document regressions passed afterward, including Back focus and each page's distinct Back action. Offline debug/direct assembly, debug unit tests and signed preview verification passed. Installed and launched the updated preview on emulator-5586 and updated the preview launcher.

## 18 December 2026 — TV App details initial action focus

- Opening a package from APKs, Directory or History now focuses Install (Reinstall for matching installed archives) as soon as its action is enabled. Opening an installed app from Apps focuses Open, including archive-backed entries. A temporary inspection layout can safely focus Back while the action is unavailable, and focus transfers to the preferred action after the button is ready. Installed apps without Open retain the Back fallback; return focus from nested pages is preserved.
- New TV regressions reproduced the missing Install focus, then passed for delayed package readiness and both APKs/Apps routes through temporary Play Store inspection. The installed-app sidebar and two App details regressions also passed (5 TV tests). Offline debug/direct assembly, debug unit tests and signed-preview verification passed; installed and launched the updated preview on emulator-5586 and updated the launcher.

## 18 December 2026 — TV expanded permissions bottom focus

- D-pad Down at the end of an expanded Permissions section is consumed by that section, preserving its focus and scroll position. Up scrolls back within the technical details. Other reading areas keep their normal focus behavior.
- Extended the TV permissions test to reproduce focus leaving the section after reaching its bottom, verify three additional Down presses preserve the scroll/focus, and verify Up scrolls back. It and the existing location and Library reading regressions passed (3 tests). Offline debug/direct assembly, debug unit tests and signed-preview verification passed; installed and launched the updated preview on emulator-5586.

## 18 December 2026 — TV choose another file opens Directory

- TV Choose another file actions from package failures, review warnings, and partial receipts route to BrowseDirectory, using the existing native storage permission and internal browser flow in direct builds. The Play edition falls back to its permitted user-selected file access if no granted folder is available. Mobile and the specific Find file/relink action retain the existing picker.
- The new TV regression reproduced the previous ChooseFile action and passed for inline and standalone failures, review warnings, and partial receipts. The existing Directory permission regression passed (2 TV tests). Offline debug/direct assembly, debug unit tests and signed-preview verification passed; installed/launched on emulator-5586 and updated the TV preview launcher.

## 18 December 2026 — TV App details long title wrapping

- The left App details title now allows two lines for longer installed app names and package filenames. It retains the existing autosize range, centered icon alignment and technical-details full value. Shorter names continue to fit on one line.
- New TV regression reproduced the single-line truncation and passed for both a long XAPK filename and installed app name, with no ellipsis in the tested names. The existing one-line title and statistics layout regression also passed. Offline debug/direct assembly, debug unit tests, signed-preview verification, and emulator-5586 installation/launch passed.

## 18 December 2026 — TV file location dialog Done focus

- File location and Installed APK location dialogs now offer one Done button on TV, with initial remote focus on it. Its complete focus fill is preserved and pressing OK dismisses the dialog. Mobile retains Copy path and Done.
- The amended TV dialog regression reproduced the extra Copy path button and passed with Done automatically focused, complete focus fill and remote dismissal. The technical details row regression also passed (2 tests). Offline debug/direct assembly, debug unit tests, signed preview verification and emulator-5586 installation/launch passed.

## 18 December 2026 — TV XAPK split selection and compatibility errors

- Reproduced the missing-files error with a complete, benign XAPK whose base declares required splits and whose only configuration split contains Arabic resources. The English TV previously discarded that resource split. TV now retains available localization splits for the base and present feature modules, while mobile continues to select the device's languages. Native ABI/SDK compatibility is evaluated before required split completeness, so an incompatible device receives the specific compatibility error. Required splits, feature dependencies, package identity, signing certificates, storage and Android confirmation checks remain enforced.
- Added `tv-ar-only.xapk` to the fixture generator. Generate using `scripts/generate-install-fixtures.py` with the installed SDK/build-tools; copy the generated XAPK into the debug application's cache as `tv-ar-only.xapk` on an English TV emulator, then run `ProductStartupTest#tvXapkKeepsAvailableLanguageSplitAndStillRejectsMissingSplits`. That test failed with MISSING_SPLITS before the fix and passed after it, including rejection of the base-only incomplete copy. Regenerated the fixture with the updated script and reran the test successfully. App and core unit tests, offline debug/direct assembly and signed preview checks passed.
- Installed a separately named generated QA XAPK on emulator-5586 through PureApps and the actual Android installer confirmation. Android reported the PureApps installer and both `base.apk` and `split_config.ar.apk`; removed the temporary installed QA app afterward and retained its sample XAPK for retesting. Updated the TV preview launcher. The owner's physical TV and original downloaded XAPKs remain unverified; apps requiring a newer Android version or different native processor still require a compatible distribution.

## 18 December 2026 — Downloads remain visible across restarts

- Reproduced the disappeared-file behavior using real APK/XAPK files in Downloads and a saved index containing previous missing-split flags. APKs and Home's recent downloads now retain readable files even when a previous package inspection failed; incomplete archives are still excluded from representing installed apps in the Apps tab, and installation validation remains in place. Foreground scans publish new and changed package rows from the beginning of the scan even when restoring an existing index. Cached rows remain visible until the live scan completes, at which point missing files are removed and the refreshed index is saved.
- The new restart regression reproduced both hidden cached entries before the change and passed afterward across two model launches, including discovery and persistence of an additional file. Home recent downloads, installed-archive ownership, foreground scanning and early publication regressions passed (5 tests). Offline debug/direct assembly, debug unit tests and signed preview checks passed. Installed the updated signed build on emulator-5586 and verified the synthetic XAPK in APKs before and after a cold app restart; updated the TV preview launcher. The original physical-TV downloads remain unverified.

## 18 December 2026 — TV Recent downloads card widths

- Three equally sized Home Recent downloads cards now divide the available row width with 12 dp gaps. One or two downloads retain the same card width and left alignment. The Install XAPK and Storage overview widths are preserved.
- The new TV regression measured the previous excessive gap and passed with the new card widths and spacing, including two-item behavior. Existing Home permission and navigation tests also passed (3 tests). Offline debug/direct assembly, debug unit tests, signed preview verification and installation/launch on emulator-5586 passed.

## 18 December 2026 — TV unknown-sources permission return recovery

- On the API 36 TV emulator, the existing Android-owned Allow installations screen returned normally, but the owner's Android 11 TV reportedly discarded PureApps and returned to Home. PureApps now saves a private Library permission-return marker before opening Settings. A cold launcher start without saved instance state restores the APKs permission flow, and the marker clears on foreground recovery. A new TV launcher intent also refreshes the actual permission status; a failed settings launch permits another attempt. No installation permission is granted by PureApps itself.
- The regression reproduced the lost Library page after discarding the model and all saved instance state and passed after the change, including clearing the persisted marker after foreground return. On the TV emulator, launched Settings from the app, deliberately stopped the test app, granted its unknown-sources access through Android Settings, and reopened it from a launcher intent. Verified the APKs page displayed both permissions Allowed and the enabled Show APKs button. Home/permission navigation regressions passed on rerun; offline debug/direct assembly, debug unit tests and signed preview verification passed. Installed/launched the signed preview on emulator-5586. The physical Android 11 TV launcher failure has not been reproduced and still needs physical verification.

## 18 December 2026 — TV Android compatibility message

- Package inspection now carries the specific device and required SDK levels when rejecting an incompatible minimum SDK, and distinguishes an outdated target SDK. Android compatibility failures on TV show only an explanation and the App details back navigation. The retry, file chooser, receipt and diagnostic disclosure are removed from this error screen. Other package errors retain their existing actions.
- The supplied Wikipedia XAPK base requires API 32 (Android 12L), so on an Android 11 device the message reads “This app requires Android 12L or later. Your device runs Android 11.” The TV regression asserted that exact message and the absence of extra controls. The existing missing-split retry navigation regression also passed (2 tests). Offline debug/direct assembly and unit tests passed, signed preview manifest/signature/alignment verification passed, and the signed preview was installed and launched on emulator-5586. The owner's physical Android 11 TV has not been retested.

## 18 December 2026 — Default directory focus on TV

- When opening Browse directory, TV focus now waits for the folder list and selects its first sorted folder, or the first APK row if there are no folders. Existing return focus and explicitly located files take precedence. Subsequent list updates do not reapply the default focus. Permission setup retains its existing focus behavior.
- The new TV regression failed before the change and passed afterward, including async loading, sorted order, navigation to the second folder and subsequent list updates. Directory permission and header-focus regressions also passed (3 tests). Offline debug/direct assembly and app unit tests passed. Verified signed preview and installed/launched it on emulator-5586.

## 18 December 2026 — Directory search Back sequence

- Directory search now handles Back locally while it is open. Back first dismisses the visible Android keyboard, then clears and closes search, then follows normal directory Back navigation. On TV closing search restores focus to its header icon. The explicit Close search control uses the same logic.
- The TV regression reproduced the premature exit and passed after the fix using a visible keyboard and typed query. Directory initial focus, permission focus and existing search-header/button tests also passed (4 tests). Offline debug/direct assembly and app unit tests passed. The signed preview was verified and installed/launched on emulator-5586.

## 18 December 2026 — Immediate TV installed-APK actions

- The first App details frame now recognizes same-version APKs using indexed archive identity and a current Android installed-package signing/version comparison, even if the file is not the recorded installation source. An identified match shows the existing installed-app controls while full inspection continues. APKs with a different version, missing/mismatched signer hints, or an alternate archive selection retain their separate behavior. Installation and removal still use full package verification and Android confirmation.
- The new regression using the installed TV planner QA fixture failed before the change and passed afterward. The unverified archive regression and own-app APK/library/directory review regressions passed (3 tests). The latter now explicitly refreshes after creating its fixture and waits for the previously verified cached plan on directory reopen. Offline debug/direct assembly and app unit tests passed. Signed preview manifest, signature and alignment verified; installed and launched on emulator-5586. Physical TV timing has not been measured.

## 18 December 2026 — TV Library header search

- APKs and Apps now reuse the directory's rounded header search field. It replaces the tab labels and header icons while open, uses a name-or-format hint for APKs and a name hint for Apps, and restores the header and search-icon focus when closed. Search opens at the top of the results and remains gated by the APK permission setup. Existing empty-search keyboard dismissal behavior is preserved.
- The new header placement regression failed before implementation and passed on both tabs afterward, including text filtering and clearing results on close. Empty-search Back, permission gating, directory Back sequence and header-icon focus tests passed in the final reruns (5 tests). Offline debug/direct assembly and app unit tests passed. Verified the signed preview and installed/launched it on emulator-5586.

## 18 December 2026 — Stable TV Library details card during search

- The APKs/Apps details preview keeps its pre-search layout height when the keyboard reduces available height. The visible viewport clips the hidden part of the card, preventing its bottom edge from moving up above the keyboard. Normal layout is restored after search, and the preserved height survives filtering to no results and back.
- The regression reproduced the card shrinking from 690 to 240 pixels before the fix using a reduced viewport with the TV emulator keyboard open (the emulator keyboard can float). After the fix it retains its measured height and clips its lower portion, including after result filtering. Header-search and empty-search Back regressions passed (3 tests). Offline debug/direct assembly and app unit tests passed. Signed preview verification and installation/launch on emulator-5586 passed. Docked keyboard appearance on the physical TV remains to be checked.

## 18 December 2026 — TV Library reset after uninstall

- Once Android reports successful removal and the package is no longer installed, TV returns to the originating Library tab after its uninstall progress animation. The screen clears its previous row focus and search, scrolls to the top, and selects the first remaining row under the existing sort/filter. APK files remain in the APKs library. Cancelled or unsuccessful removals do not trigger the reset, and directory-origin reviews keep their own return navigation.
- The TV UI regression verified that both tabs return to the first visible row and its matching details after opening a lower row and simulating removal (including an APK whose file remains). The model regression verified the reset event on the originating tab only, successful-removal detection, and cancellation. Existing sort/reset and uninstall progress checks passed (4 tests across final reruns). Offline debug/direct assembly and app unit tests passed. Signed preview verification and installation/launch on emulator-5586 passed. Actual physical-TV removal was not retested.

## 18 December 2026 — System and Installed Library badges

- Both Library layouts now show System only in Apps, where the existing Show system apps setting controls visibility. APKs use the shared installed-version display predicate so matching APK/XAPK/APKM and other archive formats show Installed even when the file is not the recorded installation source. Older and newer version badges remain independent of system status and installation ownership.
- The TV regression failed before the change and passed afterward, covering matching system/regular archives, an older system archive, an uninstalled archive and the Apps-only System badge. The shared row regression and TV uninstall focus regression passed (3 tests). Offline debug/direct assembly and app unit tests passed. The signed preview was verified and installed/launched on emulator-5586. The phone emulator had a differently signed debug installation; the shared phone row was tested directly on the TV emulator without removing that installation.

## 18 December 2026 — TV About spacing and update-feed error diagnosis

- Added 8 dp above Check for updates within the TV About card. Settings still fits without scrolling in the TV layout regression, and D-pad navigation between About and the left settings controls passed.
- Live HTTPS GET of the published update JSON returned HTTP 200 with build 135/version 1.3.5, but the APK digest is still the known sample `0123456789abcdef` repeated four times. A HEAD request to the published artifact URL returned HTTP 404. The existing manifest validator intentionally rejects the sample digest. Invalid or rolled-back releases now return a distinct InvalidRelease outcome and message instead of the generic unavailable message; the validator, required-update policy, and cache protection are retained. Actual website publishing must replace the sample artifact metadata with the real downloadable release.
- The new placeholder regression passed, as did existing offline/rollback and update policy tests. Offline debug/direct assembly, app unit tests and two TV Settings tests passed. Verified the signed preview, installed it on emulator-5586, and manually opened Settings → Check for updates. Observed the new “Update information is invalid. Please try again later.” toast against the live endpoint. No website changes were made.

## 18 December 2026 — Library sidebar Right focus

- D-pad Right from the TV Library sidebar now targets the first visible list row explicitly. Returning from Home starts the list at index zero, so the first APK receives focus instead of the geometrically nearest second row. The same entry routing applies to Apps, uses the search control when the list is empty, and preserves the pending-permission button route.
- The Home → Library → Home → Library remote-navigation regression reproduced the second-row focus issue and passed after the change. Existing sidebar, permission-entry and Library search regressions passed (4 tests). Offline debug/direct assembly and app unit tests passed. The signed preview was verified and installed/launched on emulator-5586.

## 18 December 2026 — TV installation focus and preparation latency

- The TV Install/Reinstall progress control is focusable while its click action is disabled, so focus stays on Reading/Unpacking/Installing across page transitions. App details retains the Back and Play Store controls in their original positions during installation, disabled when appropriate, and retains the file-location control. Passive package reading keeps the previous default focus behavior.
- Explicit installation now pauses competing device discovery before inspection begins. The private snapshot verification and stale/unresolved Android session checks overlap before creating the new session. APK signature, snapshot, permission, update-policy and native-confirmation checks remain required, including durable operation/session journal writes.
- The TV focus regression failed before the fix and passed afterward, including locked button focus and duplicate-click prevention. The existing ready-install and Apps/APKs focus tests passed, along with the changed staged-payload rejection, unresolved-session handling and matching installed-APK regressions (6 instrumentation tests). Offline debug/direct assembly and app/core unit tests passed. The signed preview was verified and installed/launched on emulator-5586. The synthetic 107 kB Quick Calculator APK reached Android's native installer at approximately 0.2 seconds both before and after the change; the confirmation dialog was observed and canceled both times. The reported five-second delay on the physical TV was not reproduced or measured there.

## 18 December 2026 — Manual Google Play version check

- Settings → Check for updates now requests the published feed and compares its version string directly with BuildConfig.VERSION_NAME. It validates the response's format and app identity, while the manual Google Play action does not depend on an APK URL, size, digest or build number. Matching versions show the existing up-to-date message. Any version difference shows a dismissible Update available dialog with the API version and the existing Google Play button. The automatic required-update flow continues to enforce the validated release policy and cached required notice.
- Unit regressions cover matching versions with a placeholder digest, a different version without artifact metadata, an incorrect app ID, dismissal and preservation of a verified required update. The dialog regression verifies the Google Play action with version-only metadata; all four dialog tests and app unit tests passed. Offline debug/direct assembly and final signed-preview validation passed. The signed build was installed on emulator-5586; the live API's 1.3.5 version produced the “PureApps APK Installer is up to date.” toast. The mismatch case used a synthetic response and tested the Play Store action without changing the live website feed.

## 18 December 2026 — Home Browse directory Right focus

- When installer-file access is pending, D-pad Right from Browse directory explicitly focuses Grant access in the Installer files storage card. The target is enabled only when that button is present; regular spatial navigation continues when access is already granted.
- The Home navigation regression reproduced the incorrect focus before the change and passed afterward. Home permission actions and sidebar navigation regressions also passed (3 tests). Offline debug/direct assembly and app unit tests passed. Verified the signed preview and installed/launched it on emulator-5586.

## 18 December 2026 — TV Home header

- Home now uses the same fixed heading and divider as the other TV pages. Content spacing was adjusted to retain the three Recent downloads cards on the reference viewport. Right from the Home sidebar explicitly focuses Select XAPK file so the header's new height cannot change that navigation. The owner declined the Wi-Fi status feature, so no Wi-Fi or location access was added.
- The Home heading regression failed before the change and passed afterward. Recent download card geometry, Home permission focus, sidebar navigation and Library entry regressions passed (5 tests). Offline debug/direct assembly and app unit tests passed. Signed preview verification and installation/launch on emulator-5586 passed; visually inspected the Home view with the heading and all three download cards visible.

## 18 December 2026 — TV permission return focus

- When either setup permission changes to granted, the TV Library now explicitly requests focus on the first remaining permission action, or Show APKs when both permissions are granted. Previous permission state is retained for saved UI-state restoration so disabling the just-granted button no longer leaves focus on the APKs header.
- The new permission-return regression reproduced the incorrect focus and passed after the change for file access granted first or last, and installation access granted afterward. Existing Home entry, permission-gated search and Library Right focus regressions passed (4 tests). Offline debug/direct assembly and app unit tests passed. Verified the signed preview and installed/launched it on emulator-5586. The callback state changes were simulated in the UI test; physical-TV permission return remains to be checked.

## 18 December 2026 — TV unknown-source Settings return

- TV now opens Android's installation-permission Settings activity directly and observes the actual permission on Activity resume. Mobile continues using its existing activity-result launch. The saved TV setup route survives foreground callbacks and repeated process loss until Show APKs completes setup or the user explicitly leaves the page.
- The repeated cold-launch regression failed before the change and passed after it. The TV permission-focus regression and app unit tests passed, as did offline debug/direct assembly and signed-preview verification. On emulator-5586, toggled the debug app's permission off in Android Settings, opened Allow installations in PureApps, granted the permission in the native Settings panel and pressed Back. PureApps returned to the permission page with both permissions granted and Show APKs available. The process ID remained the same throughout. The signed preview was installed and launched. Android 11 manufacturer's firmware behavior remains unverified on the physical TV.

## 18 December 2026 — TV Library version badges

- APK version badges now use rounded borders, single-line labels and the mobile primary/secondary color palettes (green Installed and amber Old version/Newer version). System labels retain their previous style.
- The TV archive/system badge regression passed, as did offline debug/direct assembly and app unit tests. Verified and installed the signed emulator preview on emulator-5586 and visually checked the bordered Old version badge in the APK list.

## 18 December 2026 — TV APK preparation during review

- For a selected, indexed standalone APK on TV, start creating its verified private snapshot while App details is visible. Install remains enabled and focused while this work runs. One explicit Install press queues the existing installation action and locks the button with Reading/Installing as appropriate. No system session is created by viewing details. XAPK extraction remains deferred until Install; non-indexed APKs retain deferred inspection. Leaving the TV review can cancel an unrequested APK read.
- Prioritize the selected archive over discovery when preparation begins. Source checks, signatures, staged file integrity, durable journal writes, Android session checks and native user confirmation remain in place.
- The enabled Install focus regression failed before the change and passed afterward. The TV readiness, single-tap invalid APK, deferred XAPK and unresolved-session regressions passed (5 tests total), along with app/core unit tests and offline debug/direct assembly. Signed preview verified and installed on emulator-5586. With a disposable signed 101 MB QA APK, the observed click-to-native-dialog time was 0.87 s before and 0.60 s after opening details and allowing preparation to run; each measurement was a single emulator trial and the Android confirmation was canceled. The reported long delay on physical Android 11 TV has not been reproduced or measured here. Removed the temporary test APK from shared storage.

## 18 December 2026 — TV reinstall preparation

- Selecting a known matching installed APK for review now also pauses competing discovery while the selected archive is prepared. The explicit Install/Reinstall path can reuse the existing verified private snapshot of an APK or bundle, subject to the saved file identity, current source revision/read grant, device split configuration and staged integrity checks. A changed or unavailable source must be inspected again. The first bundle extraction still waits for Install, and expansion-data consent is enforced on reused plans.
- TV app-details installation retains its animated spinner without publishing every intermediate byte-copy percentage to the full details layout. The underlying Android session progress, journal and system confirmation remain intact.
- The repeated bundle-inspection regression failed before and passed after the change, including rejection of a changed source and removal of its stale snapshot. The existing installed-archive review, external XAPK source-change, unresolved-session and TV install-focus regressions passed (5 tests), followed by the extended source-change test. Offline debug/direct assembly, app/core unit tests, and signed-preview validation passed. Installed the preview on emulator-5586. With a synthetic 102 MB APK matching an installed test app, the observed Reinstall-to-native-dialog times were 0.49 s before and 0.50 s after (one trial each); canceled both confirmations and removed the temporary APK. The physical Android 11 TV's 5–7 s wait was not reproduced. Ackpine's normal session backend copies the complete staged APK into Android's native installer session and syncs it before Android can display its confirmation.

## 18 December 2026 — TV installed app default Open focus

- App details now chooses Open for every launchable installed app regardless of whether it was opened from APKs, Apps, Home, directory or History. The initial Install focus for uninstalled packages and the locked progress focus are retained. Removed the obsolete distinction between the two Library entry tabs.
- The APK/Apps focus regression reproduced the previous behavior and passed after the change. Existing installed-app sidebar, uninstalled Install focus, locked install progress, and Library return-focus regressions passed (5 tests). Offline debug/direct assembly, app unit tests and signed-preview validation passed. The updated preview was installed and launched on emulator-5586.

## 18 December 2026 — Inline TV Android compatibility notice

- When an APK or bundle fails the Android-version compatibility check with a review available, App details retains its identity, version/size/requirements, technical card and disabled Install or Reinstall button. The specific required Android version and device version appear in compact error text directly beneath that button. Back is available, and the standalone failure explanation remains available for failures without review details.
- The old full-screen message regression failed before the change and passed afterward, including the disabled Install button, message position and retained technical details. The other-error directory action, file-date metrics and installed Open-focus regressions also passed (4 tests). The first combined test run was affected by the emulator being in touch mode; the D-pad-focused tests now explicitly set non-touch mode. Offline debug/direct assembly, app unit tests, signed-preview verification and installation/launch on emulator-5586 passed.

## 18 December 2026 — Preserve TV Library viewport from App details

- Opening a Library row records the first visible item index and pixel offset for that tab. Returning from App details restores both the original viewport and selected row, and uses minimal focus scrolling until the user moves to another row. If the selected row moved outside the restored viewport, it is brought into view. Sorting, starting a search, completing an uninstall, and normal top-level Library entry retain their existing scroll-to-top behavior.
- The regression simulated a scrolled 20-row list with the selected app away from the default TV focus position. Before the fix the selected row moved by 93 px on return; afterward both that row and its preceding row remained at their original positions. The uninstall reset, sorting, sidebar reentry, and Library search tests passed too (5 tests). Offline debug/direct assembly, app unit tests, signed-preview verification and installation/launch on emulator-5586 passed.

## 18 December 2026 — TV Library sidebar remains expanded

- A previously completed uninstall was treated as a new uninstall whenever Library was entered from the sidebar, which requested first-row focus and closed the rail. New Library instances now acknowledge the current uninstall count while returned views still restore their saved count and reset to the first row after a real new uninstall. Sidebar focus is set before navigation, and Library permission/refresh and search focus requests respect an actively focused rail.
- The sidebar reentry regression with a prior uninstall reproduced the unwanted collapse and passed after the fix, including the expanded width and first-row focus only after D-pad Right. Sidebar navigation, actual uninstall resets, permission return, permission entry and details-return scroll/focus regressions passed (6 tests). Offline debug/direct assembly, app unit tests, signed-preview validation and installation/launch on emulator-5586 passed.

## 18 December 2026 — TV History sidebar Right focus

- D-pad Right from the History sidebar explicitly enters the first visible history entry, ignoring non-focusable date headings and the geometrically nearest second row. On a newly opened History this is the first entry. The focus target remains attached to a visible row when the list has been scrolled, and Right retains sidebar focus for empty History.
- The multi-entry History regression reproduced the incorrect second-row focus before the change. The corrected History and empty-list cases, general sidebar navigation, Library entry, details-return scroll and sidebar animation regressions passed (5 tests). Updated the animation test's sidebar-label selector to account for the separate Home heading. Offline debug/direct assembly, app unit tests, signed-preview verification and installation/launch on emulator-5586 passed.

## 18 December 2026 — TV sidebar Enter behavior

- Enter/remote OK on an already selected sidebar item moves focus right into the existing page using its normal D-pad focus routing. Focus leaving the rail collapses it through the existing animation. If navigation is still pending, the Enter action waits for that page before attempting to move focus. Existing page selection is preserved, including the active Library tab. An empty History retains its sidebar focus as it does with Right.
- The four-menu regression previously reproduced the expanded, focused Home rail after Enter. It now passes for Home, Library, History and Settings using both remote OK and keyboard Enter. General sidebar navigation, History/Library right entry, permissions and sidebar animation regressions passed (6 tests). Offline debug/direct assembly, app unit tests, signed-preview verification and installation/launch on emulator-5586 passed.

## 18 December 2026 — TV installed app permissions disclosure

- The TV Permissions section is now focusable and expandable even for apps with zero granted permissions, where the expanded body explains that no permissions have been granted. Granted permissions retain their existing list and count. The installed-only details refresh also reads Android's current permission grants within its existing asynchronous package-info request, so cached empty or stale grants are corrected without blocking the initial page.
- Verified the emulator's synthetic Media Player app has no requested permissions; PureApps itself had three granted permissions and its previous disclosure expanded successfully. The zero-permission TV remote regression and stale-cache refresh regression both failed before the change and passed afterward. Existing long-list scrolling, location-to-permissions navigation and cached detail regressions passed (5 tests). Offline debug/direct assembly, app unit tests and signed-preview validation passed. Installed/launched the preview on emulator-5586 and confirmed the actual Media Player disclosure displays No permissions granted when expanded. Enabled Show installed apps in the test TV's settings for this verification. Optional phone-emulator instrumentation could not be run because its existing debug package uses a different signing certificate; its installation/data were left intact.

## 18 December 2026 — Restore APK/XAPK directory location action

- Use an owned archive URI's actual directory and the exact resolved shared-file parent rather than a cached display-only folder label. Directory navigation keeps using the existing granted-source resolver and canonical shared-storage root checks, and highlights the exact file when resolved. App details exposes the folder action during passive inspection and after an inspection failure, including incompatible Android versions; it remains disabled during an explicitly requested or active installation. Installed-only private APK locations remain displayable through their path popup subject to Android storage access limits.
- The stale-folder-label regression and passive-reading folder-enabled assertion both failed before and passed after the change. The local APK regression verified the exact file is located before and after an inspection failure. TV installation focus, incompatibility notice, installed-archive review and single-tap install tests passed (5 tests), followed by the enhanced compatibility-folder action test. Offline debug/direct assembly, app unit tests, signed-preview verification and installation/launch on emulator-5586 passed. Confirmed the signed preview opens the containing TV sample folder from Media-Player-3.1.0.apk's Folder action.

## 18 December 2026 — TV processor compatibility and installation failures

- Preserve the APK or bundle's incompatible ABI configuration and the TV's Android-reported supported ABIs through package inspection and results. Report friendly processor names with the canonical ABI identifiers beneath the disabled Install or Reinstall button, including the existing Android-version notice. Native Android ABI failure reports use the inspected plan when available; unknown architecture requirements are reported conservatively.
- TV now retains explicit Android rejection results, including downgrade and signature conflicts, and has specific text for timed-out installation. Canceled installations still return to their original review. Package validation and Android confirmation are retained.
- Offline debug/direct and debug instrumentation assembly, app/core unit tests, direct lint and signed preview validation passed. The processor and downgrade UI assertions failed before the final message changes and passed afterward. TV Android-version, processor, missing-package and known installation-failure UI tests passed (4 tests) on emulator-5586. Signed preview installed and launched using the existing application ID/version/certificate. Commands and results: `.android-dev/tv-abi-message-green.log`, `.android-dev/tv-abi-message-ui.log`, `.android-dev/tv-abi-message-sign.log` from the parent workspace. Physical TV architecture and real-device round trip remain unverified.

## 18 December 2026 — TV sidebar navigation after an installation failure

- Completed failure results with App details now enable the sidebar. Left reaches the Library selection, with normal remote navigation to Home, History and Settings. Navigating away cleans up the completed review through its existing Back path; active installation and inspection navigation guards remain in place.
- The TV regression failed before the change because Library was disabled, then passed after the change. Processor/version messages, install-progress focus and direct ViewModel navigation after a synthetic inspection failure also passed (5 instrumentation tests on emulator-5586). Offline debug/direct and Android test assembly, app/core unit tests, direct lint, signed preview verification and installation/launch passed. Logs: `.android-dev/tv-failure-sidebar-green.log`, `.android-dev/tv-failure-sidebar-ui.log`, and `.android-dev/tv-failure-sidebar-sign.log` in the parent workspace. Physical TV verification remains pending.

## 18 December 2026 — TV Home APK wording

- TV Home now uses Install APK files and Select APK file with localized English and Arabic resources. The existing installer-selection action and supported package formats are retained.
- Offline debug/direct and instrumentation assembly, app/core unit tests and direct lint passed. Updated the Home UI assertions, including an ambiguous Home text selector to the sidebar's content description; all four Home, permission and navigation tests passed on emulator-5586. Signed preview verified and installed/launched with the existing application ID/version/certificate. Logs: `.android-dev/tv-apk-home-copy-green.log`, `.android-dev/tv-apk-home-copy-ui-rerun.log` and `.android-dev/tv-apk-home-copy-sign.log` from the parent workspace.

## 18 December 2026 — User-authorized Send to TV / Receive entry points

- Added a mobile Send to TV tab and a TV Receive sidebar tab. Mobile selects a package using Android's document picker, checks the read grant and supported package filename, displays the selected file and delegates sharing to Android's chooser only after the user presses Send file. The TV Receive page links to the existing directory browser for user-selected received packages; existing Android VIEW/SEND handoff and installation confirmation remain in use. Direct LAN discovery, transport, progress and acceptance within PureApps have not been implemented; a compatible installed Wi-Fi sharing provider is required. No new permissions or network listener were added.
- Offline `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:assembleDirect` and direct vital lint passed. Five UI tests passed, covering mobile send selection, receive navigation, and the five-item TV sidebar. Verified on the actual phone emulator that selecting the synthetic Trail-Notes.apk shows its name/size and pressing Send file opens the Android chooser. No actual Wi-Fi transfer occurred; no compatible Wi-Fi sharing provider was observed on the test phone.
- Installed and launched the updated TV preview on emulator-5586. The existing phone emulator installation was signed by its existing local debug certificate; verified that fingerprint and installed a temporary emulator-only build on emulator-5554 preserving its data. Both devices were navigated to the new screens. No distributable release artifact was created. Logs: `.android-dev/tv-share-feature-green.log`, `.android-dev/tv-share-feature-ui.log` and `.android-dev/tv-share-feature-sign.log` in parent workspace.

## 18 December 2026 — 1.3.6 emulator preview

- Local brand configuration, example configuration and fallback version now use 1.3.6 / build 136. Existing app identifiers and emulator signing identities are retained. Offline debug/direct assembly, app/core unit tests and direct vital lint passed; the signed TV preview was verified and both emulator installs succeeded.
- Checked Nearby Connections platform requirements and existing emulator support. The TV emulator has Google Play services, while the current mobile emulator uses a default AOSP system image without Play services. Built-in direct transport is still pending. The current Send/Receive pages delegate to Android's user-authorized sharing flow. No published update feed or Play release was changed. Logs: `.android-dev/transfer-136-preview-build.log`, `.android-dev/transfer-136-preview-sign.log` from the parent workspace.

## 18 December 2026 · Local transfer for phone and TV (1.3.6, build 136)

Supersedes the sharing-provider prototype. Send to TV uses Android's local document picker, DNS-SD for PureApps TVs, and a TLS connection to the selected receiver. Discovery and the listener are scoped to the transfer screen. The TV advertises a fresh certificate fingerprint. Compare the displayed code on both screens before sending. Manual IPv4 entry uses the 12 hexadecimal characters shown on the TV. No Google Play services or external sharing provider is required. The sender waits for acceptance before opening the file stream. TV acceptance only saves a file. The user can then review it, press Install and respond to Android.

Limits and storage
- One supported APK, XAPK, APKM, APK+ or APKS document with known size up to 8 GiB. A pending offer expires after 60 seconds. Keep both screens open. The receiver compares the streamed SHA-256 and exact length before publishing.
- Android 10+ saves into Download/PureApps with a pending MediaStore row. Earlier Android versions use a private received folder with only the latest completed transfer retained. The non-exported received file provider grants URI access only for that folder. No new Android permissions. No upload to a server, no automatic install, and no change to the published feed.
- Check the privacy policy and Play declarations for local network and user-initiated sharing before publishing.

Verification
- Ran offline Gradle tasks :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:assembleDirect -x :app:validateReleaseConfiguration with the existing isolated preview build root. 49 app and 27 core unit tests passed. Direct vital lint and the signed preview manifest allowlist, alignment and signature checks passed. No release was submitted.
- Ran am instrument on emulator-5586 for TransferTlsTest and ProductTvTest mobile send, TV receive, five-page Enter and arrow navigation. Six tests passed including Android Keystore TLS and registration/discovery/resolution on one Android system. A device regression test caught the Android TLS prehashed-signature requirement and passed after it was corrected.
- Updated only the local emulator previews (emulator-5554 and emulator-5586) with existing corresponding signers. These networks are isolated. Used adb -s emulator-5586 forward tcp:42836 tcp:42836 and the phone emulator host alias 10.0.2.2 to test the encrypted manual route. Trail-Notes.apk arrived after TV approval. sha256sum matched on both devices (8ca53724dda0418b747218191bb74affb0dfde2abdd457eac7f7feb53d9449e1). Review opened App details and Install opened Android's package installer. Canceled installation. Declining Focus-Timer.xapk saved no file. Evidence is in the parent workspace .android-dev/wifi-proof.
- Outstanding testing includes real Wi-Fi discovery between two physical devices, older Android TV versions, large files, poor connections, and Android 7–9 private storage. Emulator manual connection is separate from the real LAN discovery test.

### 1.3.6 phone and TV test handoff
- Local output `../output/PureApps-1.3.6-WiFi-Phone-TV.apk` is the universal signed Wi-Fi preview, build 136. SHA-256 `e72ccd8e6108fe716b0daaed4f87314b56733f4c1761973bd2bf74bfb46e7532`.
- Offline Gradle assembleDirect, app and core testDebugUnitTest succeeded with the preview build root and release configuration task excluded. Compared the signed payload with the current unsigned build. Verified ZIP integrity, app signing with apksigner, zipalign and the manifest allowlist. Physical same-network discovery and transfers remain for device testing.

### 18 December 2026 · Send and Receive visual refresh (1.3.6)
- Applied the approved two-column TV Receive layout and mobile circular device cards with clearer same-network instructions, refresh controls and selected-device styling. Included English and Arabic strings and retained the existing device verification codes and explicit receiver approval.
- Offline Gradle debug/direct assembly, app and core unit tests, direct vital lint and the two focused ProductTvTest transfer-screen instrumentation tests passed. Signed using the existing app-signing key. Manifest identity, signature, ZIP integrity, 16 KB alignment and all four native ABIs verified.
- Test APKs in the parent output directory: PureApps-APK-Installer-1.3.6-Mobile-Transfer-Design.apk and PureApps-APK-Installer-1.3.6-TV-Transfer-Design.apk. Both are copies of the same universal app with application ID com.pureapps.xapkinstaller, version 1.3.6 and build 136. SHA-256 f89031e09dfd509c3cebc6144cccb6b65e356ed0204d489b27a89e76a66630e4.
- Physical phone-to-TV Wi-Fi transfer still requires real-device testing. Logs: ../.android-dev/transfer-design-136-build.log and ../.android-dev/transfer-design-136-ui-test.log.

### 18 December 2026 · Transfer redesign visual correction
- Replaced the mobile device rows with paired circular TV choices, selected ring/check, compact file card, Wi-Fi instructions and refresh icon. Discovery-empty state uses the matching TV icon. Existing verification, acceptance, and send actions are reused.
- Offline debug/direct assembly, 49 app and 27 core tests, direct vital lint, and both focused transfer UI tests passed. Regression assertions verify two device choices sit side by side, selected semantics, and the TV ready instructions/status. The owner-signed universal APK retains the same application ID, build, version, and certificate as the previous Wi-Fi preview. SHA-256: c7261be4206a5cdcb5c3aa8a7ec8edd5d92b4a5559aa80745182396e88cfa499.
- Installed the signed APK on emulator-5586 and confirmed its installed SHA-256 and actual Receive screen. Phone emulator-5554 rejected both existing build variants because its package certificates differ; preserved its app data. Emulator-5590 is API 22, below the supported minimum API 26. The mobile layout passed the focused Compose test with phone configuration. Physical-device testing remains outstanding.
- Artifact: ../output/PureApps-APK-Installer-1.3.6-Transfer-Redesign.apk. Logs: ../.android-dev/transfer-design-136-corrected-build.log and ../.android-dev/transfer-design-136-regression-test.log.

### 18 December 2026 · Compact Send to TV controls
- Replaced the Wi-Fi glyph with two numbered green instructions styled like the Home walkthrough. Added question-mark header help, reduced default vertical spacing, centered refresh animation, and automatic scroll to the manual Send control.
- The manual form displays the existing fixed port as a read-only value. The TV shows the same port beside its address. The verification code continues to be required for receiver identity and user-confirmed transfer.
- Offline debug assembly, app/core unit tests, and both focused transfer interface tests passed. Expanded assertions cover the help dialog and manual port/code visibility and automatic scroll to the disabled Send button before valid connection data is provided. Logs: ../.android-dev/transfer-compact-136-build.log and ../.android-dev/transfer-compact-136-ui-test.log. No new signed distribution APK was produced.

### 18 December 2026 · Internal directory selection for Send to TV
- Choose a file / Change on the phone's Send to TV screen reuses the existing internal package directory and its scope/access checks. Directory entries remain navigable and unrelated files are excluded by the existing package-format filter. A selected file is validated through the existing transfer metadata/read-grant path and returns to Send to TV without opening the installation review or starting a transfer. Back preserves the previously selected file. In the Play configuration, Android's folder grant is used when a folder has not yet been authorized; the existing single-document fallback selects a transfer file.
- Offline Gradle debug assembly and app/core unit tests passed. Three focused device tests passed on emulator-5586, including the new phone-configuration directory selection test covering APK/XAPK filtering, selection and Back, existing directory navigation, and the existing Send UI. Logs: ../.android-dev/transfer-picker-136-test-build.log and ../.android-dev/transfer-picker-136-ui-test.log. No new signed distribution APK was produced.

### 18 December 2026 · Updated universal 1.3.6 test APK
- Built and signed `../output/PureApps-APK-Installer-1.3.6-Transfer-Directory.apk` with the existing app-signing certificate, application ID com.pureapps.xapkinstaller and build 136. Includes the compact Send controls and internal directory selection.
- Offline direct assembly, app/core unit tests, direct vital lint, manifest allowlist, ZIP integrity, signature, 16 KB alignment and four ABIs passed. Three focused transfer/directory device tests had passed on the current code. SHA-256: 3f7e90f60e5a3c0b10a686204937c4757014cdc97450dcccaa2a617cb8bfb35a. Build log: ../.android-dev/transfer-picker-136-signed-build.log.

- Send to TV spacing: added 8 dp above the Available TVs section beneath the file selection card. Debug Kotlin compilation and diff check passed (`../.android-dev/transfer-section-spacing-136.log`). Saved for the next APK.

### 18 December 2026 · Compact manual connection form
- The manual form now shows the TV address, existing fixed port and Connect. Connect opens receiver verification. A discovered TV can be confirmed by comparing the displayed code without typing it; when discovery has no matching receiver, the existing verification code is entered in the dialog. Selecting the receiver does not send or install a package. The existing authenticated transport is unchanged.
- Offline debug assembly, app/core unit tests and two focused transfer UI tests passed, including confirming a discovered TV and keeping confirmation disabled for an undiscovered TV without verification. Logs: ../.android-dev/transfer-manual-form-136-build.log and ../.android-dev/transfer-manual-form-136-ui-test.log. Saved for the next APK.

- Send to TV reload overlay now displays only the centered animated spinner. Debug Kotlin compilation and diff check passed (`../.android-dev/transfer-refresh-spinner-only.log`). Saved for the next APK.

- Aligned the numbered Send to TV instructions and Help popup badges to the first text baseline, including wrapped instructions. Debug Kotlin compilation and diff check passed (`../.android-dev/transfer-instruction-alignment.log`). Saved for the next APK.

- Updated the shared mobile Send to TV and Help instruction to name the Receive page in PureApps APK Installer on the TV, with Arabic localization. Resource processing and diff check passed (`../.android-dev/transfer-receive-copy.log`). Saved for the next APK.

- Simplified the third Help instruction to select a TV, send the file, and follow the on-screen confirmation. Resource processing and diff check passed (`../.android-dev/transfer-help-copy.log`). Saved for the next APK.

- Update available popup now uses the generic Google Play improvement message for manual and manifest-driven optional notices. Direct-build download size remains available without the release number; required and unsupported update behavior retains its existing text and controls. Offline debug assembly, app/core unit tests, and all four ProductUpdateDialogTest device tests passed (`../.android-dev/update-popup-copy-136-build.log`, `../.android-dev/update-popup-copy-136-test.log`). Saved for the next APK.

- Send to TV file card displays selected long package filenames on one line with middle ellipsis. Debug Kotlin compilation and diff check passed (`../.android-dev/transfer-filename-ellipsis.log`). Saved for the next APK.

### 18 December 2026 · Updated universal transfer UI APK
- Built and signed `../output/PureApps-APK-Installer-1.3.6-Transfer-Updated.apk` with the existing owner certificate, package com.pureapps.xapkinstaller, version 1.3.6, build 136. Includes spacing, manual receiver verification popup, spinner-only reload, aligned instructions, updated help/update copy and filename middle ellipsis.
- Offline direct assembly, app/core unit tests, direct vital lint, signature, manifest allowlist, ZIP integrity, 16 KB alignment and four ABIs passed. The preceding manual transfer and update popup UI tests passed. SHA-256: 6f4c3d19c561eef539bcfd76b51caeab330e16b06cc6ccb546a83784d3ce64b3. Build log: ../.android-dev/transfer-final-ui-136-build.log.

- Aligned numbered Send to TV instructions with the Available TVs heading by removing their extra horizontal inset. Debug Kotlin compilation and diff check passed (`../.android-dev/transfer-heading-alignment.log`). Saved for the next APK.

- Send to TV file selection card now has a 16 dp top inset to match the 16 dp section gap below it. Debug Kotlin compilation and diff check passed (`../.android-dev/transfer-file-card-spacing.log`). Saved for the next APK.

- Increased the gap below instruction 2 and above the TV illustration/choices by 8 dp. Debug Kotlin compilation and diff check passed (`../.android-dev/transfer-tv-icon-gap.log`). Saved for the next APK.

### 18 December 2026 · Latest universal spacing test APK
- Built and signed `../output/PureApps-APK-Installer-1.3.6-Transfer-Spacing.apk` with the existing certificate and application ID com.pureapps.xapkinstaller, version 1.3.6, build 136. Includes all previous changes and the three latest spacing/alignment adjustments.
- Offline direct assembly, app/core unit tests, direct vital lint, signature, manifest allowlist, ZIP integrity, 16 KB alignment and all four ABIs passed. SHA-256: 052580226d2bc8b725768d1266b7fa401b70de34c01333161eb1add6d363c093. Build log: ../.android-dev/transfer-spacing-136-build.log.

### 23 December 2026 · Play-compatible installer library and storage card (1.3.6)
- Verified all four saved Play build 135 AAB manifests omit broad storage permissions. The latest Play-compatible build restores the installer files card from readable, user-selected entries, labels its recent section according to selected files, and exposes the Android document picker on the APKs tab in both phone and TV layouts. The device-wide direct-build access flow remains available in that configuration. All previously committed 1.3.6 features, including user-approved phone-to-TV transfer, are included.
- Offline release assembly, debug instrumentation assembly, 76 app/core JVM tests and release vital lint passed. Added focused UI assertions for the scoped installer storage card and file selection; these compile but have not yet been run on a device. Signed with the existing app-signing certificate; manifest allowlist, archive, signature, 16 KB alignment, all four ABIs, application ID and version/build passed. Artifact: ../output/PureApps-APK-Installer-1.3.6-Play-Compatible-Test.apk; SHA-256 20f2f3addea2b56588ccd3695dc04b1d1279e44b83e3844b5922cb6f9faa8003. Build log: ../.android-dev/scoped-play-136-build.log. No Play submission was performed.

### 23 December 2026 · Release variant with declared file access (1.3.6, build 136)
- Owner chose to restore automatic package discovery in the Play variant and submit the All files access permission declaration at production review. Release now uses the existing device-access manifest overlay with analytics consent, so the APKs tab displays both Files access and Unknown sources and Home displays installer storage. A user who declines broad access can still choose an individual file from the permission setup. The Play self-update prohibition is now keyed to the release build type independently of storage access. Release CI manifest audits now expect the device-access permissions. Google Play permission approval remains pending; no submission performed.
- Offline release assembly, debug instrumentation compilation, 76 JVM tests and release vital lint passed. Added a focused UI test for the permission setup and document fallback; device execution remains pending. Signed `../output/PureApps-APK-Installer-1.3.6-Play-File-Access-Test.apk` using existing app-signing certificate. Verified the declared storage permissions, app ID, version/build, target/min SDK, four ABIs, archive, signature, 16 KB alignment, and updated manifest allowlist. SHA-256: 03c48b2c33a81a7c5c71df1009172a9659692ab40719a49c03ddc9d6ff4aa77d. Build log: ../.android-dev/play-file-access-136-build.log.

- Home's How it works card now has a close control. The dismissal is saved in the local journal (existing installations default to showing the card). A 250 ms collapsing transition includes the card's spacing so Storage overview moves up. Debug unit tests and UI-test compilation passed; device animation verification remains pending (`../.android-dev/home-dismiss-how-it-works.log`). Saved for the next APK.

- TV Receive now keeps the TV verification code behind the connection details information icon and reserves identical address, port and status-indicator layout space during receiver startup. The pending incoming-file approval retains sender verification. Manual connection instructions refer to Connection details. Debug app/core unit tests and UI test compilation passed; the updated device test asserts the port keeps the same position across receiver initialization and that verification details open on demand, but has not been run on an emulator (`../.android-dev/tv-receive-stability.log`). Saved for the next APK.

- Replaced the TV Receive refresh button with the animated Preparing receiver / Waiting for your file status. The connection details icon is now the remote-focus entry target and remains available during initialization. Debug app/core tests and UI test compilation passed; updated remote-focus and receive assertions await device execution (`../.android-dev/tv-receive-waiting-status.log`). Saved for the next APK.

- Fixed a sender lifecycle issue: opening the internal package directory no longer disposes the active Send to TV discovery session and clears the selected receiver. Sending remains disabled unless a valid file and receiver are selected; the screen now explains when the receiver is missing. The action also checks that the picker is closed and file validation succeeded. Debug unit tests and UI-test compilation passed; physical Wi-Fi flow verification remains pending (`../.android-dev/transfer-picker-keep-tv.log`). Saved for the next APK.

- Removed user-visible TV verification codes, matching prompts and code-entry dialogs from Send to TV, Receive and help. Device selection uses the existing discovered receiver identity; manual IP selection is available when a unique discovered TV has that address. Undiscovered addresses cannot initiate a transfer. TLS now requires the entire advertised certificate fingerprint rather than a shortened code. The TV still independently approves incoming files and Android still confirms installations. Debug unit tests and UI-test compilation passed; added assertions for code-free selection, rejected undiscovered addresses and rejection of shortened TLS fingerprints. Real-device discovery and transfer tests remain pending (`../.android-dev/transfer-code-free-ui.log`). Saved for the next APK.

- Removed the Share usage analytics toggle from phone and TV Settings. The first-launch explicit choice remains persisted across restarts, and opted-in users can withdraw from the existing App data on this device dialog. The disclosure names that location. Declined users receive no repeat prompt or settings toggle. Debug unit tests and UI-test compilation passed; added consent/withdrawal UI assertions await device execution (`../.android-dev/analytics-first-choice-only.log`). Saved for the next APK.

- TV Settings now keeps the Appearance and Help column stationary while navigating the About buttons. Both columns scroll independently only when needed, and remote focus on a visible control no longer triggers automatic repositioning. Debug app/core unit tests and UI-test compilation passed; the regression test checks that both headings remain in place during About navigation and still awaits device execution (`../.android-dev/tv-settings-about-focus.log`). Saved for the next APK.

- Removed the optional Choose a file button beneath Show APKs from the shared permission setup screen on mobile and TV. The two permission controls and the Show APKs gate remain. Debug app/core unit tests and UI-test compilation passed; mobile and TV permission-screen assertions await device execution (`../.android-dev/permission-remove-choose-file.log`). Saved for the next APK.

- TV file access now shows the approved instruction dialog before opening Android settings, on both Library and Directory. The three permission steps are shown, Open app settings receives initial remote focus, and Cancel leaves the permission unchanged. Older Android TVs receive instructions for the runtime permission dialog. Removed the duplicate TV permission toast and retained the existing system settings fallback. Debug app/core unit tests and UI-test compilation passed; TV focus, cancellation and settings-action assertions await device execution (`../.android-dev/tv-file-access-dialog.log`). Saved for the next APK.

- TV APKs now show the centered scanning indicator during the initial permission-triggered scan and a centered progress indicator during an explicit refresh. Rows are withheld until metadata and installed-package comparison are complete, so Installed and Old version badges appear with the list. APK search/refresh/sort controls wait for the completed scan while navigation remains accessible. Debug app/core unit tests and UI-test compilation passed; the regression assertion simulates partial filenames followed by the fully classified list and awaits device execution (`../.android-dev/tv-apk-complete-scan.log`). Saved for the next APK.

- Moved the idle TV Receive instruction section and TV details card to the top of the content area, matching the spacing under other TV page headers. Active transfer and approval cards retain their centered presentation. Debug app/core unit tests and UI-test compilation passed; the receive layout spacing assertion awaits device execution (`../.android-dev/tv-receive-top-alignment.log`). Saved for the next APK.

- Built the updated universal mobile/TV release APK `../output/PureApps-APK-Installer-1.3.6-Updated.apk`, application ID `com.pureapps.xapkinstaller`, version 1.3.6, build 136, min SDK 26, target SDK 36. Signed using the same app-signing certificate as the prior Play File Access test APK (SHA-256 certificate fingerprint `0f49ee49f7ec0932a0d150bdf3979f1296bffc6c4f2b9a9a89bbc2465846f17c`). Verified signature, archive integrity, 16 KB alignment, four native ABIs and unchanged manifest permissions. Release assembly, vital lint, app/core JVM tests and debug instrumentation compilation succeeded (`../.android-dev/current-136-apk-build.log`); device tests remain pending. APK SHA-256 `03e592a488efcb2a9d0d3d52ee7b6fdb806eeaff0fb43ef6c0fc442b8276e235`.

- Widened the first-launch analytics consent dialog on TV to a maximum of 720 dp and reserved a 24 dp margin above and below, with existing scrolling for smaller screens. The consent disclosure, choices and phone layout are retained. Debug app/core unit tests and UI-test compilation passed; physical TV layout verification remains pending (`../.android-dev/tv-analytics-dialog-width.log`). Saved for the next APK.

- TV Unknown sources now uses the Android activity-result launcher with a resume-time permission check. Regranting access marks setup incomplete until Show APKs is pressed. Offline assembleDebug, assembleDebugAndroidTest and app/core testDebugUnitTest passed. On emulator-5586 (API 36), the debug app returned from native Settings via Back to the APKs permission page with 2 of 2 complete and the same PID. Three focused instrumentation tests passed for remote focus and cold-start recovery with access granted and denied. The original Android 11 TV exit was not reproduced. Physical-device verification remains pending.

- Send to TV automatically selects the sole discovered receiver. If more TVs appear, an automatic selection is cleared and the user is prompted to select a TV; an explicit selection is retained while that device is available. The Send action atomically checks and captures the selected receiver. Offline app/core unit tests and debug UI-test compilation passed, including the new discovery selection regression. Updated mobile UI assertions await device execution (`../.android-dev/single-tv-auto-selection.log`). Saved for the next APK.

- Mobile Send to TV now retains the selected file, receiver list and original layout throughout connection, approval and transfer. Send file becomes Cancel while active, with a centered animated connection/approval status and transfer progress below it. Receiver discovery changes no longer move the selected TV during a transfer, and file/receiver controls are disabled until the transfer finishes or is canceled. Offline app/core unit tests and debug UI-test compilation passed. The expanded mobile regression for inline approval and cancellation awaits device execution (`../.android-dev/mobile-inline-transfer-status.log`). Saved for the next APK.

- Declined or expired offers continue to display Transfer declined or timed out beneath Try again on the mobile Send to TV screen. A timeout during approval uses the same inline outcome. The TV automatically restarts its listening session after rejection, expiry or sender cancellation, without showing a declined page. Receiver restarts are tied to the original active Receive session so leaving the page cancels recovery. Offline app/core unit tests, debug assembly and UI-test compilation passed. On emulator-5586, the mobile inline-status regression and the TLS receiver regression (two successive declined offers followed by Ready) both passed (`../.android-dev/transfer-decline-return.log`). The full 60-second timeout was not waited out on a physical device. Saved for the next APK.

- Large APKM and other split archives now overlap checksums with staging using two bounded buffers per active member, start larger members first and batch directory reads. Offline app/core unit tests and debug Android test compilation passed (../.android-dev/tv-apkm-speed.log), including multi-window directory parsing, digest accuracy and CRC rejection. A synthetic 24 MiB desktop extraction averaged 93 ms before and 83 ms after the checksum change across four runs each. Physical TV timing with the reported APKM remains unverified. Saved for the next APK.

- TV install/reinstall button progress now uses Android view redraw frames for the spinner, so it can continue when the Compose lifecycle frame clock pauses during the system install confirmation. Mobile retains the existing Compose spinner. The APKM `AwaitingConfirmation` regression failed with the original code and passed after the fix; the two existing TV install-focus tests also passed on emulator-5586 (API 36). The debug build and instrumentation compilation succeeded using fresh temporary Gradle build directories (`../.android-dev/tv-apkm-spinner-green-build.log`, `../.android-dev/tv-apkm-spinner-green-test.log`). A real synthetic Audio Toolkit APKM opened the native Android installation confirmation and Cancel restored the Install button without installing the package. The API 36 popup covered the spinner itself, so its motion under that actual popup and on the owner's physical TV remains unverified. Saved for the next APK.

### Android TV installation confirmation recovery — 2026-12-23

- Added a TV-only PackageManager check alongside Ackpine after confirmation starts. Require a fresh update timestamp, matching version and signing identities. Back can background the task while Android completes installation.
- Isolated debug build with Gradle `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest` passed, including TvInstallCheckTest. Merged debug manifest checked for REQUEST_INSTALL_PACKAGES. No manifest edits.
- On emulator-5586, ProductTvTest spinner and locked progress/header checks passed via am instrument. Confirmed Audio-Toolkit-1.5.0.apkm using Android's Install dialog and observed Reinstall, Uninstall and Open on the same details screen. Did not reproduce the physical TV delay or simulate a lost platform callback.

- Exported updated signed universal APK `../output/PureApps-APK-Installer-1.3.6-APKM-Speed.apk` with all current source changes. Release assembly, vital lint and app/core unit tests passed (`../.android-dev/updated-136-apkm-release.log`). Verified package com.pureapps.xapkinstaller, version 1.3.6 (136), min SDK 26, target SDK 36, four ABIs, unchanged packaged permissions, original signing certificate, 16 KB alignment and ZIP integrity. SHA-256: bf639f3291c7a30ef7e960e92b5d7ef055ef49502e7e395bcc2b4776066c6ff2. Physical TV timing remains to be tested.

### TV Receive focus after declining a file — 2026-12-23

- Reproduced missing focus on Receiver status after D-pad Decline, Starting and Ready. Restored focus once when the pending controls disappear.
- Isolated Gradle :app:assembleDebug :app:assembleDebugAndroidTest, then adb shell am instrument on emulator-5586. ProductTvTest#tvReceivePageUsesUserSelectedReceivedFiles failed before the fix and passed afterward, including collapsed navigation and accepting a subsequent simulated request. No manifest changes. Physical TV transfer remains unverified.

### Android 11 TV unknown sources return

- On API 30 TVs, open the installation Settings panel with FLAG_ACTIVITY_NEW_TASK and refresh the grant on resume. The saved Library setup route remains available across process loss.
- Offline :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest passed (../.android-dev/tv-android11-permission.log). ProductTvTest#tvPermissionReturnFocusesNextPendingPermissionOrShowApks passed on API 30 using the TV layout. Separately, on the temporary API 30 default image, launched the native panel via am start with the same flag, confirmed separate tasks 12 and 13, enabled the grant and pressed Back. PureApps resumed in task 12 with PID 2795 (previously 2675), with an empty crash buffer. The manufacturer's TV Settings and end-to-end return to the precise Library screen still need device verification.

### Large bundle extraction — 2026-12-23

- Reused one ordered checksum worker per large member and coalesced short inflater reads into two reusable blocks (512 KiB each for members >=16 MiB). Added checks for declared sizes above/below actual output.
- Offline :core:testDebugUnitTest :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :core:assembleDebugAndroidTest passed. No manifest or install confirmation changes.
- emulator-5586, am instrument -e bundleMiB 280 -e class app.pwhs.core.install.BundleExtractionTest. Synthetic single-member extraction only, elapsed ms stored/deflated before 985/714, after 482/586 and 537/622. No claims about full installation time or physical TV speed. Still need timings with the reported APKM on the target hardware.

### TV prompt latency — 2026-12-23

- Skip asynchronous per-session state subscriptions for completed/canceled Ackpine sessions. Pending, unresolved and Android-owned sessions still checked. No manifest changes.
- Offline :core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest passed. ProductStartupTest staging tamper rejection and seekable XAPK tests passed on emulator-5586.
- Synthetic debug-signed no-code APKM with 280 MiB random asset, Android ActivityTaskManager displayed confirmation after 2.852 s before and 2.167 s after (one prepared tap per build, including system rendering, excluding review processing). Both prompts canceled. Physical TV latency not reproduced. No release exported.

### TV spinner during Android installation — 2026-12-23

- Replaced TV-only per-frame View invalidation with a platform animated vector and skipped the document grant query when returning to a confirming TV install. No manifest changes.
- The busy-main-thread screen capture test failed before the change and passed after it. Offline :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest passed. On emulator-5586 all four selected tests passed (busy main thread, paused Compose clock, locked install focus/header and unresolved session recovery).
- Reinstalled Audio-Toolkit-1.5.0.apkm through Android Update on the emulator and verified the return to Reinstall, Uninstall and Open. The physical TV's 18-second stall has not been measured. No release exported.

- Exported signed universal PureApps-1.3.6-TV11-Return.apk (136). Offline assembleRelease, lintVitalRelease and app/core testDebugUnitTest passed with release configuration validation excluded for local testing. Verified package, TV launcher, permissions, original certificate, archive and 16 KB alignment. Physical Android 11 TV return remains pending.

### Skip unusable CPU splits while unpacking — 2026-12-23

- A bundle member named `…config.<abi>.apk` is no longer extracted when a sibling for the device's preferred CPU type exists. The retained sibling must parse as the ABI split its name claims. Otherwise every member is extracted as before. A bundle with no usable CPU split still extracts all members so the existing ABI mismatch is reported. No manifest, session or confirmation changes.
- Offline `:core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :core:assembleDebugAndroidTest` passed, including the new name-matching regression in `PackageRequirementsTest`. Five `ProductStartupTest` bundle tests passed on emulator-5586 (API 36, arm64-v8a): TV language splits and missing splits, seekable XAPK, APKM staging tamper rejection, uninstall verification and deferred staging.
- emulator-5586, temporary `PackageInspector.inspectLocalBundle` timing with a synthetic debug-signed APKM (base, 8 MiB arm64-v8a, 8 MiB armeabi-v7a, 200 MiB x86_64). Correctly named: 8.0 MiB staged instead of 216 MiB, 16–203 ms. Same members with swapped names: all four staged, the real arm64-v8a split selected, 282–290 ms.
- Phase timing for a single-APK 280 MiB synthetic APKM on the same emulator: unpack 503–711 ms, signature and remaining checks 387–968 ms, staged-plan verification 0–1 ms. The reported 20–30 s phases on the Android 11 TV are therefore dominated by its storage and CPU. Each install still writes the selected APKs twice (private staging, then Android's session) and Android performs the final step. The reported APKM's member list and physical TV timing remain unverified. A bundle with a single CPU type gains nothing from this change.
- Exported `../output/PureApps-APK-Installer-1.3.6-QA-CPU-Split-Skip.apk` from the `qa` build type (R8-optimized, debug-signed, installs beside the release app). Offline `:app:assembleQa :app:lintVitalQa :core:testDebugUnitTest :app:testDebugUnitTest` passed (`../.android-dev/apkm-abi-skip-qa.log`). Verified package com.pureapps.xapkinstaller.qa, version 1.3.6-qa (136), target SDK 36, four ABIs, the same six packaged permissions, v2 signature, 16 KB alignment and ZIP integrity. Installed and launched on emulator-5586 with an empty crash buffer. SHA-256: c8e55d50c3368aa537228532431cd37753d15edc069558d2bc612b78e0b5ef50. Not signed with the owner key, so it does not update the installed release app. Physical TV timing remains to be tested.

### Android 11 TV exit after allowing unknown sources — 2026-12-23

- Cause: Android 11 kills the app when REQUEST_INSTALL_PACKAGES changes. Under a translucent Settings panel MainActivity is only paused, so no state is saved and Android discards the activity and its task. MainActivity now declares `android:stateNotNeeded="true"`, so Android keeps it and restarts it. The existing journal marker reopens the permission page. No other manifest change.
- Reproduced on emulator-5590 (API 30 default image): app open, translucent system ResolverActivity above it, `appops set … REQUEST_INSTALL_PACKAGES allow`. Before: `Killing … REQUEST_INSTALL_PACKAGES changed`, `Force removing ActivityRecord … MainActivity: app died, no saved state`, task gone. After: the process restarted for MainActivity behind the overlay, Back resumed MainActivity, crash buffer empty. Pressing Home still stopped the activity with `mHaveState=true`.
- Offline `:app:assembleQa :app:lintVitalQa :app:assembleDebug :app:assembleDebugAndroidTest :core:testDebugUnitTest :app:testDebugUnitTest` passed (`../.android-dev/tv11-unknown-sources-state.log`). The merged QA manifest passed `scripts/check-product-manifest.py --device-access`. On emulator-5586 (API 36 TV), `tvInstallPermissionSetupSurvivesAColdLaunch` passed with install access cleared for the run, and `tvPermissionReturnFocusesNextPendingPermissionOrShowApks` passed.
- Exported `../output/PureApps-APK-Installer-1.3.6-QA-TV11-Unknown-Sources.apk` (qa build type, debug-signed, com.pureapps.xapkinstaller.qa, 1.3.6-qa (136), six packaged permissions, signature, 16 KB alignment and ZIP integrity verified). Includes the CPU split change. SHA-256: 05a66ac9d7f59b501dffa7a32eb496e9da06fe8145f54f9347a992cf19d887b2.
- Not verified: the TV layout on API 30, the manufacturer's real Settings panel and the return on the owner's Android 11 TV.

### TV initial APK list — 2026-12-23

- After permissions and Show APKs, TV now displays and allows navigation of partial results. Preview batches update APK icons and version badges in the background. Manual refresh and phone gating remain unchanged.
- Restored ProductTvTest from Git and reconstructed uncommitted edits from saved changes and compiled tests after an accidental overwrite. Compared compiled method and assertion coverage. The early-list test failed on the old spinner behavior. Final TV emulator-5586 run passed all 13 targeted tests, including permission gating, scan results, remote focus, transfer and spinner checks.
- Offline app/core debug unit tests, debug Android test assembly, release assembly and vital lint passed. For this private test APK the publisher configuration validation task was excluded because publisher, source URL and support email are blank. Signed externally with the existing app key. Verified package com.pureapps.xapkinstaller 1.3.6 (136), min 26, target 36, four ABIs, matching packaged permissions, certificate, ZIP and alignment. Output ../output/PureApps-APK-Installer-1.3.6-TV-Fast-List.apk SHA-256 0041674993088965ab62d5c80cfdd5c3f838431d846c37a26b2662329429f7b2. Physical TV timings remain unmeasured.

### TV APK details focus — 2026-12-23

- Remember the clicked library row by ID, retain already discovered rows while inspection or install pauses the first TV scan, and restart discovery when canceling inspection. Keep focus on the APKs header if a returning row is temporarily absent and restore the row when it reappears.
- Offline debug assembly, Android test APK assembly and app unit tests passed. On emulator-5586, six focused TV UI tests passed, and a final four-test run passed including initial scan publishing and return-to-row navigation. Existing Android 11 permission recovery manifest attribute remains present. No manifest changes or release APK exported. Physical TV focus remains to be confirmed.

### TV Library cache on return from details — 2026-12-23

- Ordinary Back or cancellation from TV details now returns using the current Library snapshot and resumes only unfinished discovery. Completed installations still trigger a refresh, and explicit Reload and foreground scans retain their existing behavior. Resumed first scans reuse per-file metadata already read before inspection interrupted the scan.
- Regression tvReturningFromApkDetailsReusesCompletedLibraryScan failed before the fix (Back discovered a newly created file) and passed afterward (Back kept the same rows and explicit Reload discovered the file). Offline debug assembly, Android test assembly, and app unit tests passed. Four selected UI/model tests passed on emulator-5586 including initial discovery and focus restoration. No release APK generated.

- Exported updated signed universal test APK `../output/PureApps-APK-Installer-1.3.6-TV-Library-Updated.apk` with the current TV scanning, return focus, cached Library, installation status, spinner, and Android 11 unknown-sources recovery changes. Release assembly, vital lint and app/core unit tests passed (`../.android-dev/tv-library-cache-release.log`). For this private test build, publisher configuration validation was excluded because the publisher, source URL and support email are blank. Verified version 1.3.6 (136), com.pureapps.xapkinstaller, min SDK 26, target SDK 36, TV launcher, four ABIs, identical permissions to the previous TV11 release, stateNotNeeded manifest attribute, original signing certificate, 16 KB alignment and ZIP integrity. SHA-256 1a4488391ae431a670a19bfa9ea82f53c85a9bde0290fc77b2f040bdf86ef60f. Physical TV performance and focus remain to be tested.

### Android 5.1 and Fire OS compatibility — 2026-12-23

- Lowered debug, QA, direct and release minimum SDK to 22, retaining target SDK 36 and the existing package identity. Adjusted CI manifest checks. Pinned API-21-compatible AndroidX/Compose releases, adapted locale and storage APIs, legacy install permissions, list scroll indicators, status-bar resources and old vector path syntax. Detect Fire TV via Amazon's documented `amazon.hardware.fire_tv` feature, even when its reported configuration is normal.
- Legacy encrypted transfer uses an AndroidKeyStore RSA identity and TLS 1.2 on API 22, with the same certificate-fingerprint trust check. Kept modern EC handling. API 22 loopback encrypted handshake and decline/restart tests passed.
- The pinned apksig 9.3.1 verifier required narrower Java reflection compatibility and basic Base64 support on Lollipop. The build adapts the verified call sites and preserves the ASN.1 metadata required by v1 verification in R8. No signature or package validation was removed. Base64 JVM equivalence/rejection tests, APKM staging tamper rejection and v1 signature verification passed.
- Offline debug and Android-test assembly, app/core unit tests, app/core debug lint, optimized QA/release assembly and vital lint passed (`../.android-dev/api22-compat-validation.log`, `api22-release-compat.log`, `api22-r8-signature.log`). Release configuration validation was excluded for the internal unsigned build because publisher/source/support fields remain blank. Packaged release manifest reports min SDK 22, target 36, com.pureapps.xapkinstaller 1.3.6 (136), four native ABIs and TV launcher.
- API 22 emulator-5590: mounted a temporary SD card, launched debug and optimized QA builds, discovered benign APK/APKM/XAPK files, installed the APKM and two-part XAPK through native confirmation, and verified base plus language split with PackageManager. Optimized QA initially failed v1 verification after shrinking, then passed the same native XAPK reinstall after adding the reflection keep rules. No AndroidRuntime crash was observed in these completed installs.
- Final emulator-5590 legacy suite passed 8 tests (`api22-final-regression.log`), including mocked TV layout focus, returning from details, archive badges, transfer decline and TLS, and package verification. The Android 16 TV emulator-5586 regression suite passed 8 tests (`api22-modern-tv-tests.log`). One legacy focus test initially had a timing-sensitive remote click, then passed with explicit synchronization. API 22 image reports phone UI mode; TV Compose tests select the TV configuration. Physical Fire OS 5/6 devices, OEM permissions, LAN transfers and Amazon-specific distribution/update links remain to be checked before claiming physical-device support. No new signed production APK exported.

### Second-pass audit, fixes and regression — 2026-12-23

Full report: `docs/INSTALLER_AUDIT_REVIEW.md`. All device results below are emulator runs. No physical device was used.

- Scans: `gitleaks git . --redact` (805 commits, 9 matches in removed upstream files, no usable secret) and `gitleaks dir . --redact` (1 prose match in `docs/INSTALLER_AUDIT.md`). `semgrep scan --metrics=off` with p/kotlin, p/java, p/security-audit, p/secrets, p/owasp-top-ten, p/mobsfscan and `scripts/semgrep-android.yml`: 17 findings and 1 parse error before and after the fixes, none confirmed as a vulnerability, none suppressed. OSV query of 121 release dependencies and apksig 9.3.1 returned 0 advisories. Promptfoo not run: the app has no AI feature.
- Fixed: Library delete compared a whole-second scan time with a millisecond file time and always failed on Android 14 and 16 (`sameModifiedTime`, `PackageFileDeletion.matchesFile`). `deletingAnArchiveChecksItHasNotChangedAndRemovesOnlyThatFile` failed before and passes after on the Android 16 TV emulator, and passes on the Android 16 phone and Android 11 emulators. It is skipped on Android 7.1.
- Fixed: `UpdateHttpClient.fetch` converts unchecked request failures to `IOException` so an update check cannot crash on resume. Unit test added.
- Changed: the screen stays on while a Send to TV transfer is Connecting, Pending or Moving. Rotation and leaving the app still end a transfer. Not run with two devices.
- Changed: on Android 8.1 and later the staging SHA-256 is skipped where the read-only file stamp is already what `verify` checks. Older releases and unstamped files keep the hash. `apkmInstallRejectsChangesToTheVerifiedStagingFile` passes on Android 7.1, 11 and 16. On emulators a 280 MiB member unpacks in 0.2 to 1.9 s with or without the hash, so no gain is measurable there. The real Android 11 TV is not measured. On the Android 11 emulator the final QA build installed a 227 MB APKM with a 200 MiB split after one Cancel at the prompt, and updated it again from Library.
- Changed: `PackageInspector.prune` removes staging folders left by an earlier process (one day on Android 5.1 and 6). Cached review copies are limited to 256 MiB beyond the newest. On the Android 16 TV emulator the copy left by an install was still present after a force stop and gone after the next start. The size limit has no dedicated test.
- Docs corrected: minimum API 22, TV interface, Internet permission, ZIP64 and staging retention.
- Build: offline `:core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :core:assembleDebugAndroidTest :app:assembleQa :app:lintVitalQa :app:lintDebug :core:lintDebug` passed. Core 32 and app 56 unit tests, 0 failures. Lint 0 errors. Merged QA and debug manifests passed `scripts/check-product-manifest.py --device-access --min-sdk 22`.
- Instrumented, final debug build: Android 7.1 (1 GB) mobile set 222 run, 0 failures, with the shared-storage tests skipped, core 2 of 2. Android 11 mobile set passes except four `ProductStartupTest` model tests (two runs with different grants). Android 16 phone (read-only emulator session): 207 passed, 11 skipped, the same four failed. Android 16 TV: `ProductTvTest` 64 of 65 in a combined run, the remaining test is intermittent. Android 14 TV: 62 of 65 in a combined run under load, two of the three passed twice alone.
- Known failing tests, not product defects: `installFromAppsShowsInstallingWhileInspectingThePackage`, `sharingDiscoveredArchivesFromTheListsPreservesTheFileAndName`, `returningToAppsRefreshesInTheBackground` and on Android 11 `reviewAgainQueuesInstallWhileCheckingTheSavedFile` build the view model without an activity. With a saved index no scan starts. Without one they act while the first scan still blocks list actions. Three of them fail the same way on a build of 0a76cb74. The fourth passes only while no index is saved. By hand on Android 11 a file added while details were open appeared 1 s after Back. `mobileSendPageRequiresFileSelectionAndUserAction` fails now and then at line 239, cause not established. `tvLibrarySearchReplacesHeaderOnBothTabsAndRestoresItOnClose` fails on Android 14 TV only, the screen works by hand.
- Manual, final QA build on Android 11: XAPK with a language split installed through the system prompt (`splits=[base, config.en]`). Earlier in the pass on the same image: first-time Library setup through real Settings, APK install, cancel, update and wrong-signer block.
- Exported `../output/PureApps-APK-Installer-1.3.6-QA-Audit-Fixes.apk` (qa build type, debug-signed, `com.pureapps.xapkinstaller.qa`, 1.3.6-qa (136), 2,383,648 bytes, SHA-256 `693d116bc9e9bc04e1d45740de8a927e07638fcc5ea95b5e1aa4c6504d622397`, six permissions, 16 KB alignment passed).
- Remaining verification: physical phone and TV, the reported Android 11 TV timings, two-device transfer, Android 6, 7.0, 8 to 10, 12, 13 and 15, an owner-signed release build, and the open items listed in the report. The update feed still links to a missing APK. Nothing was committed, signed for release or distributed.

### Review restore after an app kill and Back during a package check — 2026-12-23

Emulator runs only.

- Reproduced on the Android 11 emulator with the debug build: open an APK through a granted `content://media/external/downloads/<id>` VIEW intent, tap Install, allow "Install unknown apps" (ActivityManager logs `Killing … REQUEST_INSTALL_PACKAGES changed`), press Back. The app returned to Home and the review was gone.
- Fixed: `restoreSession` now accepts a saved review file whose read grant Android still holds and records it again (`regainsReadGrant`). Repeating the same steps returned to the file's details with Install, and the install completed through the system prompt.
- Fixed: cancelling a package check releases the busy state at once, and a cancelled check can no longer release the busy state of a later one (`busyInspection`). Before, the next selection was ignored until the uninterruptible signature check ended.
- Tests added to `ProductStartupTest`: `reviewOpenedFromAnotherAppReturnsAfterTheProcessIsRecreated` and `backDuringAPackageCheckAcceptsTheNextSelectionAtOnce`. Both fail on a build without the fixes and pass with them on the Android 11 emulator (status code 0, not skipped).
- Offline `:core:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleQa :app:lintVitalQa :app:lintDebug` passed: core 32 and app 56 unit tests, lint 0 errors. Merged QA manifest passed the allowlist. Semgrep and Gitleaks results are unchanged.
- Exported `../output/PureApps-APK-Installer-1.3.6-QA-Audit-Fixes.apk` again (debug-signed qa build, 2,384,149 bytes, SHA-256 `2cfb6ab5cf23711c1a090e6f976ae5c724e9c95564d99d0c6ad8ee67f6c3a266`).
- Regression with these fixes, debug build. Android 11 phone emulator, portrait 1080×1920: 224 run, 207 passed, 11 skipped, 6 failed. Four are the known state-dependent `ProductStartupTest` cases. Two failed with harness errors (touch injection, activity not launched) while another emulator was under load, and passed twice when run alone. A first run in the image's default landscape size is discarded: 26 phone layout tests fail there for that reason. Android 16 TV emulator, `ProductTvTest` and `ProductStartupTest`: 125 run, 119 passed, 3 skipped, 3 failed, the same known cases. All 65 TV tests passed.
- Remaining verification: the wait after Back was not timed on a slow device. Physical devices, the Android 11 TV timings and an owner-signed release build are still open.

## TV Receive another focus · 23 December 2026

The Receive screen now marks the receiver's waiting row for focus restoration before resetting a completed transfer. This also covers Cancel and Retry, which share the reset action. The existing decline behavior and the initial entry focus are preserved. Expanded `ProductTvTest.tvReceivePageUsesUserSelectedReceivedFiles` to exercise Receive another with D-pad and OK, check focus during Starting and Ready, and confirm the sidebar stays collapsed. `git diff --check` passed. The Android regression remains to be run with the next TV build.

## Mobile transfer confirmation timeout · 23 December 2026

The Send to TV screen hides the File sent confirmation after three seconds, while keeping Send another available. The timeout is scoped to the completed transfer state and resets when the transfer phase changes. The mobile send regression in `ProductTvTest.mobileSendPageRequiresFileSelectionAndUserAction` now checks the confirmation disappears and the send button remains available. `git diff --check` passed. Android regression execution is pending.

## Mobile Send another selection · 23 December 2026

Send another now uses a dedicated action that clears the selected file and its source URI before restarting phone discovery. Cancel, Retry and manual refresh continue using the regular reset action. The mobile send UI test verifies the action, and the transfer-directory state test covers retaining the selected file on ordinary reset and removing it after Send another, including leaving and returning to the page. The source diff passed `git diff --check`. Both Android regressions await execution.

## Library refresh responsiveness · 23 December 2026

Manual refresh preserves the previous rows in the model, presents the centered animated indicator on both Library tabs and publishes one completed inventory. Archive discovery batches no longer rebuild the visible installed-app list. Saved package identities are collected on the IO dispatcher. A recoverable scan failure clears the loading lock and reports a retry message. Phone list and TV focus reset to the first row on completion.

The TV regression initially failed because the installed-app tab only exposed the loading input lock, with no visible spinner. The updated test passed on Android TV 16. On Android 11 mobile, repeated installed-app refreshes passed with and without shared storage access. The final five mobile checks also covered spinner rotation, blocking input during refresh and the new-file badge/scroll reset. Three TV checks covered the new spinner, active tab and uninstall focus. The final isolated Gradle run of `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` succeeded (56 app and 32 core unit tests, zero failures, 0 lint errors and 60 existing warnings). Logs are in `.android-dev/refresh-final-*.log` at the workspace root. Real-device timing remains unmeasured.

Exported the refreshed QA build to `../output/PureApps-1.3.6-Refresh-Fix-Phone-TV.apk`. SHA-256 `68be87dd77122caea57955f6c2c5260d4e0d1e9d26497e7d20a5304ad6191022`. The optimized QA build and 88 unit tests passed. The merged manifest, archive, alignment and signature passed verification. The signer matches the previous phone/TV QA APK. Package `com.pureapps.xapkinstaller.qa`, version 1.3.6-qa (136), minimum API 22, phone and Leanback launchers.

## Faster APK refresh and background previews · 23 December 2026

Manual APK refresh now publishes the authoritative file inventory and releases the centered refresh indicator before MediaStore date enrichment, package identity/signature display hints and archive icon extraction. New and deleted file detection still enumerates shared storage. Cached metadata is reused when the path, size and modification timestamp agree. The existing inspection concurrency limit is retained. Background previews publish in small batches, preserve completed work if interrupted and checkpoint long scans. A private bounded icon cache holds up to 512 entries and uses the same revision key. Installation continues to validate the selected archive through the existing path.

The deterministic regression held an archive preview open and reproduced the former 15-second timeout. With the fix, the list became available during that blocked read, the new row opened in details, the removed row disappeared, and only the new and modified fixture files were inspected. A second refresh reused both results. The icon regression verified reuse across cache instances and invalidation after a revision change. An existing return-to-Library test was updated to exercise the current deferred APK review behavior with an isolated index.

Verification used `:app:assembleDebug :app:assembleDebugAndroidTest :app:assembleQa :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` with offline isolated Gradle output. Nine targeted Android 11 phone and six Android 16 TV checks passed, including refresh, background metadata and icon reuse. All 88 JVM tests passed, lint reported zero errors and 60 warnings. The exported QA APK installed and launched on the phone emulator. No physical-device scan timings were measured. The file inventory stage can still depend on storage size and speed.

Exported `../output/PureApps-1.3.6-Faster-APK-Refresh-Phone-TV.apk`, SHA-256 `5be8fb2ac3955d887fa06180057bf8ca072ada8b3de63920cba50c2a99602d5f`. Manifest, signing certificate continuity, archive integrity, alignment, phone and Leanback entries verified. Package `com.pureapps.xapkinstaller.qa`, version 1.3.6-qa (136), minimum API 22. Logs in workspace `.android-dev/quick-refresh-*`.

## Matching installed APK review · 23 December 2026

The standalone APK badge now uses installed signing certificates and signing history collected during the background package scan. Unknown or conflicting APK certificates do not qualify for the Installed badge. A live Android-confirmed same-version reinstall can show installed-app actions even if another archive was the recorded installation source. The original archive association used for the Apps list stays intact, and full package inspection and system installation confirmation still apply. Added signer comparison and badge regressions. Extended `ProductStartupTest.matchingInstalledArchiveShowsActionsInFirstReview` with a second copy referenced by the installation journal. `git diff --check` passed. Unit and Android execution remain pending.

## Faster installed-app Library loading · 23 December 2026

The Apps tab now enumerates launchers using lightweight package information and publishes the available names and revision information before reading full details, sizes and icons. Manual refresh unlocks when the installed-app list is ready while the existing archive scan continues in the background. Previous details and icons are reused for matching package revisions and locale, with a bounded 96-pixel installed-icon disk cache. Changed or newly installed packages receive fresh details. Live granted permissions are still queried when the user opens App details. Installed metadata persists independently of shared storage permission, and cached archive paths and non-launcher records are discarded when that permission is absent. Home retains its previously available storage summary while new launcher sizes are populated.

The new regression reproduced a 15-second timeout on the old pipeline with one blocked full-detail lookup. After the change, the list appeared while that lookup remained blocked. The unchanged package reused its details on refresh, and a simulated updated timestamp caused a fresh inspection. Icon caching was checked across instances, including invalidation and retry after a missing icon. The final isolated Gradle build, 57 app and 32 core unit tests, and lint passed (0 errors, 60 warnings). Eight targeted Android 7.1 phone checks and six Android 16 TV checks passed, including no-storage-permission access, live permission checks, Home summary and existing APK refresh. Logs are in workspace `.android-dev/apps-fast-complete-*`. Actual physical-device loading time remains unmeasured.

Exported the optimized QA build `../output/PureApps-1.3.6-Faster-Apps-and-APKs-Phone-TV.apk`, SHA-256 `d197ca7fa560b2a5eb3556071c084d8c41069bcc210c70c3e3832916e16fa628`. Build and all 89 JVM tests passed. Manifest, alignment, archive integrity and signature verification passed. The signer matches the preceding Faster APK Refresh build. The APK updated the installed QA package and launched on the Android 16 TV emulator. Version 1.3.6-qa (136), minimum API 22, universal phone and TV entry points.

## Production Play bundle 136 and policy review · 23 December 2026

Owner requested version 1.3.6 and explicitly chose to retain automatic APK discovery and declare All files access. Compared with the previous 135 Play AAB, the 136 release adds MANAGE_EXTERNAL_STORAGE and READ_EXTERNAL_STORAGE (max SDK 30). Reviewed current Google Play restricted-permission, privacy, target SDK and TV requirements. Clarified All files access, the TV settings instructions and analytics disclosure in English and Arabic. The public website privacy policy does not currently describe the installer, so prepared INSTALLER_PRIVACY_ADDENDUM.md for owner publication. PLAY_SUBMISSION_136.md documents the required declarations and supporting review video. No website or Play Console configuration was changed.

The offline `:app:bundleRelease :app:lintVitalRelease :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug` build succeeded, excluding only the release metadata validator in accordance with the previously approved blank metadata. Used the existing owner-controlled Play upload key via macOS Keychain; the certificate matches build 135. Jarsigner, Bundletool validation, manifest allowlist, API 22 minimum/API 36 target, four processor architectures, 16 KB native ELF and bundle alignment, APK ZIP alignment and 320×180 TV banner verified. Four permission and analytics UI checks completed successfully. The generated local test APK from the final AAB launched on the Android 7.1 emulator and reached Home after the emulator's transient package update lock cleared.

Exported the signed AAB, corresponding working-tree source archive, checksums, declaration guide and public policy draft to `../output/PureApps-APK-Installer-1.3.6-build-136-play/`. AAB SHA-256 `8790bc3b6e4d3c1cf87a98eba77679efb274c2e95d1c1b77c9bd47f419df969e`. Source archive hashes verified for all 336 entries. Publish the installer-specific privacy text and provide corresponding source access before public distribution. Google review and actual physical-device/Play pre-launch results remain pending.

## Production website and third-party APK 136 · 23 December 2026

Built the universal direct APK with `:app:assembleDirect :app:lintVitalDirect :app:testDebugUnitTest :core:testDebugUnitTest` offline, excluding the previously approved release metadata validator. The build and verification tasks succeeded. Signed with the existing app-signing certificate from build 135. Verified APK signing schemes v1, v2 and v3, manifest allowlist (direct analytics off, device access enabled), version 1.3.6 (136), minimum API 22, target API 36, four ABIs, TV launcher metadata, 16 KB ZIP/ELF alignment and archive integrity. Exported `../output/PureApps-APK-Installer-1.3.6-build-136-third-party/PureApps-APK-Installer-1.3.6-build-136-universal.apk`, SHA-256 `ce04e52c6572eaf507b57a44ba55cedcd3a3e0cc99afc29da93aea98e754d0db`. This exact signed APK has not been installed on a device or uploaded to a store or website.
