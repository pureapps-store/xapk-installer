# PureApps Installer release handoff

## 1.6.0 analytics configuration

Version 1.6.0 (version code 10) routes opt-in release events to the existing `pureapps.com` Plausible site at `https://analytics.softsynk.com/api/event`. Previous branding files may contain overrides. Confirm the resolved site and origin before signing. Debug and QA builds have analytics disabled by default. Use the dashboard property filter `xapk-installer-app=true` to verify consented release activity after rollout. [Event catalog and shared-site setup](ANALYTICS.md)

## 1.5.2 reviewed candidate

The internally reviewed version was **1.5.2** (version code **9**). The minified QA candidate was exercised on Android 7 and 16 emulators. Production distribution still requires owner-approved release identity and signing, physical-device qualification, and Play approval for the installation permission. Android presents its own confirmation for each installation.

| Build from this checkout | File Gradle produces | Purpose |
| --- | --- | --- |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` | Development and debugging, default ID `com.example.installer.debug` |
| Minified QA APK | `app/build/outputs/apk/qa/app-qa.apk` | Internal device review, default ID `com.example.installer.qa`, version `1.5.2-qa` |
| QA app bundle | `app/build/outputs/bundle/qa/app-qa.aab` | Internal bundle validation with the QA identity and a local test key |

The repository includes the [phone screenshots](../release/store-listing/screenshots/phone/), [tablet screenshots](../release/store-listing/screenshots/tablet/) and [Play listing draft](../release/store-listing/README.md). The [test report](TEST_REPORT.md) records the candidate's automated checks, emulator scenarios and remaining launch work.

## Build and verify locally

Configure JDK 17 and the SDK packages listed in the [README](../README.md). Run the following commands from the repository root.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :core:assembleDebugAndroidTest \
  :app:testDebugUnitTest :core:testDebugUnitTest :core:lintDebug :app:lintDebug \
  :app:assembleQa :app:bundleQa :app:lintQa
```

To exercise the QA build, start a clean emulator or connect an authorized test device and install the APK produced by Gradle.

```sh
adb install -r app/build/outputs/apk/qa/app-qa.apk
```

Android signs development builds with the builder’s local debug key. Updating an existing QA installation requires the same signing identity.

The original internal review bundle remains in the maintainer’s workspace under `release/help-1.5.2/`. It contains archived APKs, the QA AAB, three manifest audits, the corresponding-source archive and `SHA256SUMS`. The tested QA APK SHA-256 was `3ad304f825b6b9b789def6c0b0e1ed1c3ab5bd097601278b35c724286734d8e4`. Its test certificate had SHA-256 fingerprint `f977c6ba072e833288dc83c1e7fb777dfce70c7d9d8e3fb3bdefe5a3f90549b0`. These identify that archived build. A fresh checkout regenerates binaries using the local signing key and Git metadata.

Local verification receipts for 1.5.2 are under `build/evidence/help/`, including `gradle.log`, `artifact-checks.log` and the `api24/` and `api36/` device results. R8 writes internal mapping data to `app/build/outputs/mapping/qa/`. The [compatibility review](INSTALLER_COMPATIBILITY_REVIEW.md) documents the earlier 1.5.0 installation regression. The project retains upstream Universal Installer v2.0.2 at `1c85b809e3820546120a62286957bcd380bc901d`.

## Owner-controlled launch sequence

1. Confirm the permanent app ID, publisher, monitored support address and version assignment. Use the supplied PureApps Portal artwork. Approve the APK-only behavior for OBB packages and the source-distribution plan. The current PureApps web privacy policy covers the catalog, site and portal. Host and verify the installer-specific policy and corresponding source pages separately. [PureApps web privacy scope](https://pureapps.com/privacy/)
2. Finish physical OEM coverage, certified Android and 16 KB runtime, accessibility and real-provider checks in the [test report](TEST_REPORT.md). Revalidate with the exact owner-signed binary. Google Play imposes 16 KB support for relevant native code. [Android 16 KB documentation](https://developer.android.com/guide/practices/page-sizes)
3. Place the approved version, publisher, package ID and public contact URLs in the ignored `brand.properties`. Keep the upload keystore and passwords outside source control. Set `INSTALLER_KEY_PROPERTIES_FILE` to the external properties file with absolute `storeFile`, or use the ignored `key.properties` fallback. Use [identity template](../brand.example.properties) and [key template](../key.example.properties).
4. Run `./gradlew :app:validateReleaseConfiguration`. With approval and credentials, run `./gradlew :app:assembleRelease :app:bundleRelease :app:lintRelease :core:lintRelease`. Confirm both signers, exact application ID, min/target SDK, version, 16 KB alignment, device usability and source hashes. The protected manual CI workflow verifies tagged source, builds and packages evidence without uploading to Play. [CI workflow](../.github/workflows/release-candidate.yml)
5. Publish approved matching GPL source and notices through the owner-approved channel. Complete Play App Signing, account-specific testing, Data safety, privacy, and the `REQUEST_INSTALL_PACKAGES` declaration. Submit only after owner approval and use the staged rollout process if the listing is accepted. [Play install permission policy](https://support.google.com/googleplay/android-developer/answer/12085295)

The native build and basic Play target requirement were checked locally. Actual account state, Play review, production signing and distribution require the owner workflow.
