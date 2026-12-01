# PureApps Installer test report

Latest verification was 1 December 2026 (Asia/Karachi). Engineering used self-owned Pocket Notes fixtures on local AOSP Android emulators. The Play policy and public launch gates are in [Release handoff](RELEASE_HANDOFF.md).

The following results describe runs on the maintainer’s test systems. Raw logs under `build/evidence/`, archived test binaries and source packages under `release/` are local QA records. A fresh clone includes the [listing screenshots](../release/store-listing/screenshots/phone/) and the source and scripts needed to build and test your own copy.

## Shared website and Android analytics destination

The owner-supplied public tracker returned HTTP 200 and specified the site `pureapps.com` and endpoint `https://analytics.softsynk.com/api/event`. The collector's health endpoint returned HTTP 200. Dashboard administration and production ingestion were not verified.

The Gradle wrapper assembled Debug and both default and separately configured minified QA variants. QA bundles built, both modules passed all 40 JVM tests (20 app and 20 core), and app Debug/QA and core Debug lint passed. The analytics tests verified the exact string property `xapk-installer-app="true"` and namespaced URLs across all 25 named events and 12 screen paths. The generated release configuration and merged manifest matched the shared site, endpoint and Internet permission. Debug/QA default to an offline build, and test configuration rejected the production site even with a different collector. Release metadata verification did not sign or publish an artifact.

On Android 16, the isolated HTTPS collector received 32 app requests. Each carried the marker and a URL on the test site's `/android/installer/` path. Two foreground visits produced two opens. Canceling Android confirmation and retrying produced one canceled and one successful XAPK result, with Android recording the base and English split. Fresh-launch, declined-consent and post-opt-out checks recorded zero new events. The local receipts are in `build/evidence/shared-plausible/`. [Dashboard setup](ANALYTICS.md)

## Optional Plausible analytics, 1.6.0 (10)

Local evidence is under `build/evidence/analytics/`. All network tests used a local receiver. Hosted ingestion, production signing and physical-device testing remain open.

| Check | Observed result |
| --- | --- |
| Build and JVM | The project wrapper completed `:app:assembleDebug :app:assembleDebugAndroidTest :core:assembleDebugAndroidTest :app:assembleQa :app:bundleQa :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :app:lintQa :core:lintDebug`. All 19 app and 20 core JVM tests passed, including seven transport and six visit/measurement tests. Debug and QA app lint each reported 28 warnings. Core Debug lint reported three. All three completed with zero errors. See `final-build.log`. |
| Configuration and packaging | Unconfigured minified QA has no Internet permission. QA APK and AAB built with a test site have Internet permission and pass the enabled manifest audit. Each deliberately mismatched expectation failed. Release-only settings left Debug's site blank. Duplicate release/test destinations and cleartext origins failed configuration. The unconfigured QA APK passed Android signature verification. |
| Consent and accessibility | On Android 7 an isolated, configured build displayed the English choice at 320 dp and 200% font. Decline, acceptance, restart persistence and withdrawal in Settings were exercised. The consent UI test passed. The app provides English and Arabic disclosures. See `api24/`. |
| Installation and wire events | A Debug build with matching app Kotlin sources used a temporary test-only trust anchor for the loopback HTTPS collector. On Android 16 a fresh launch, Help usage and decline produced zero events. After opt-in a synthetic signed XAPK reached native confirmation, was canceled, then installed on retry with the base and English split. The collector received 32 events, including exactly two opens across two foreground visits, a canceled and a successful install, and one first-visit activation. File picker and Android confirmation round trips added zero opens. After withdrawal and relaunch, Help generated no further traffic. Raw receipts are in `api36/verified-events.jsonl`, `final-journey.log` and `native-result.txt`. |
| Preparation failure | In the debuggable app’s private staging directory, QA changed a temporary part of the synthetic fixture after review. The collector observed `Install Requested`, `Install Preparation Failed` with `reason=file_changed`, and a result pageview. No session started. See `api36/preflight-events.jsonl`. |
| Installer regression | On Android 16 the unconfigured final Debug build passed 34 app instrumentation tests and one core instrumentation test. See `api36/app-final-tests.txt` and `api36/core-final-tests.txt`. |

The [event catalog and activation guide](ANALYTICS.md) lists the 25 named custom goals and 12 screen paths. The observed journeys exercise representative events. The tests for the sender include payload allowlisting, consent lifetime, offline/failure handling and redirect refusal.

## Offline Help and FAQs, 1.5.2-qa (9)

The archived internal QA APK had SHA-256 `3ad304f825b6b9b789def6c0b0e1ed1c3ab5bd097601278b35c724286734d8e4`. [Help on a phone](../release/store-listing/screenshots/phone/07-help.png) · [Help on a tablet](../release/store-listing/screenshots/tablet/08-help.png)

| Check | Observed result |
| --- | --- |
| Build | The project wrapper produced both APKs, both Android test APKs and the QA AAB. All 26 JVM tests passed. Debug and QA app lint each reported 34 warnings, core lint reported 3, and all three reported zero errors. Build log (`build/evidence/help/gradle.log`) |
| Navigation and disclosure | On Android 7 and 16, each final Debug installation passed all 33 app tests plus the core historical-session test. Tests opened Help through the real Welcome, Home and Settings entry points. Selecting a second question collapsed the first, tapping the active one closed it and activity recreation preserved the open answer. The Back actions returned to the originating screen, including first-run Welcome. Android 7 (`build/evidence/help/api24/app-instrumentation.txt`) · Android 16 (`build/evidence/help/api36/app-instrumentation.txt`) |
| Minified QA | Verified the installed APK hash. On Android 7 the legacy permission answer explained the device-wide Unknown sources setting. Both file actions and Help stayed on screen at 320 dp width and 200% text. On Android 16 reviewed the guide, file types, split APKs, troubleshooting and history, as well as dark, Arabic RTL, 200% text and tablet layouts. The eight phone and eight tablet listing PNGs preserve the original device RGB pixels. Android 7 findings (`build/evidence/help/api24/verification.json`) · Android 16 raw screenshots and UI hierarchies (`build/evidence/help/api36/`) |
| Install regression | The QA app opened a synthetic signed XAPK from the system picker. The emulator test tapped Install in Android’s confirmation dialog. Android recorded both the base and the English split and PureApps QA as the installer. A subsequent update also reached Android’s confirmation and a successful receipt. Package manager record (`build/evidence/help/api36/native-install.txt`) |
| Packaging | APK and bundle manifest allowlists, APK signatures, matching APK/AAB QA signer, ZIP/ELF alignment and bundle validation passed. Bundletool generated the device APK sets for API 24 and 36. Audit log (`build/evidence/help/artifact-checks.log`) |

Build the same variants from a fresh clone with the SDK and JDK in the [setup guide](../README.md).

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :core:assembleDebugAndroidTest \
  :app:assembleQa :app:bundleQa :app:testDebugUnitTest :core:testDebugUnitTest \
  :app:lintQa :app:lintDebug :core:lintDebug
```

Gradle writes the QA APK to `app/build/outputs/apk/qa/app-qa.apk` and the bundle to `app/build/outputs/bundle/qa/app-qa.aab`. To run both instrumentation suites, connect a test device or emulator and run `./gradlew :app:connectedDebugAndroidTest :core:connectedDebugAndroidTest`. The maintainer’s archived checksum list is at `release/help-1.5.2/SHA256SUMS`.

These checks used emulators. Human TalkBack usability, physical OEM devices and public Play release remain external qualification steps.

## Illustration, icons and interaction states, 1.5.1-qa (8)

The QA APK (`release/illustrated-1.5.1/pureapps-installer-qa.apk`) has SHA-256 `5caa7cb174248831a5015592048d0f5df25d10db6a66cc8b2c078644e63d76ca`. The overview (`release/illustrated-1.5.1/screenshots/overview.png`) and 4.7-second emulator recording (`release/illustrated-1.5.1/technical-details.mp4`) show the delivered UI.

| Check | Observed result |
| --- | --- |
| Build and JVM | The project wrapper assembled Debug, minified QA, the QA bundle and both instrumentation APKs. All 6 app and 20 core JVM tests passed. Lint reported 34 warnings in each app variant and 3 in core, with zero errors. Gradle output (`build/evidence/illustration/gradle-shipped.log`) |
| Instrumentation | Android 7 and 16 each passed 31 app tests and the core historical-session test. Android 11 passed 31 app tests with animations enabled, then all 19 UI tests with Android’s three animation scales at zero. The review regression asserts the localizable expanded/collapsed state, disappearance of hidden content, and absence of an installation callback. Android 7 (`build/evidence/illustration/api24/app-instrumentation.txt`) · Android 11 reduced motion (`build/evidence/illustration/api30/shipped/instrumentation-reduced.txt`) · Android 16 (`build/evidence/illustration/api36/shipped/app-instrumentation.txt`) |
| Interaction and contrast | The first candidate rendered white on a lighter focused green at 3.92:1 on Android 7. The revised light primary measured 6.23:1 at rest and 4.97:1 with keyboard focus on Android 7 and 11. The Android 16 sampled held state measured 5.19:1. Canceling a held touch returned the button to its original pixels. Android 7 Enter activated the focused chooser with motion off. Android 11’s minified QA build opened a signed XAPK in DocumentsUI, expanded details and collapsed them with motion disabled. Android 7 (`build/evidence/illustration/api24/visual-verification.json`) · Android 11 (`build/evidence/illustration/api30/shipped/measured-contrast.json`) · Android 16 (`build/evidence/illustration/api36/shipped/action-contrast.txt`) |
| Adaptive screenshots | Both entry actions were visible on a narrow phone at 200% text. The decorative art was omitted there. The tablet-size layout uses two centered columns. Reviewed dark, Arabic right-to-left, Files, History, file and folder rows, Review, and native confirmation. The final 14 Play listing images preserve the RGB pixels from the installed QA build. Original PNGs and UI hierarchies (`build/evidence/illustration/api36/shipped/`) |
| Native install | Using Android’s picker, the final QA build opened a signed XAPK, displayed its metadata and reached Android’s Install prompt. The package manager recorded version 1.2, the base and English split, and PureApps QA as the installer. A later tablet-size run reached the native Update prompt and an installed receipt. During an earlier pass the emulator held a differently signed synthetic fixture, which correctly produced a signer-conflict receipt. The successful final fresh-install run began with that synthetic fixture removed. Package manager evidence (`build/evidence/illustration/api36/shipped/native-install.txt`) |
| Packaged files | APK signatures, ZIP and ELF alignment, manifest allowlists and matching QA APK/AAB certificate passed. Bundletool validated the QA bundle and generated deployable APK sets for API 24 and 36. Artifact checks (`build/evidence/illustration/artifact-checks-shipped.log`) |

Reproduce from the project root with the configured Android SDK and JDK 17.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :core:assembleDebugAndroidTest \
  :app:assembleQa :app:bundleQa :app:testDebugUnitTest :core:testDebugUnitTest \
  :app:lintQa :app:lintDebug :core:lintDebug
(cd release/illustrated-1.5.1 && shasum -a 256 -c SHA256SUMS)
```

The device checks used emulators. Physical-device motion performance, a human TalkBack run, the original third-party XAPK and Google Play acceptance remain external checks.

## Package compatibility and recovery, 1.5.0-qa (7)

The QA APK (`release/compatibility-1.5.0/pureapps-installer-qa.apk`) has SHA-256 `7b2b6e0bbcdd775007dd7876ea9343c92bd676484048f6fe174971cb611ddbc4`. The [photo review](INSTALLER_COMPATIBILITY_REVIEW.md) and screenshots (`release/compatibility-1.5.0/screenshots/review-overview.png`) document the changes.

| Check | Observed result |
| --- | --- |
| Gradle and lint | Assembled Debug, minified QA, the QA AAB and both Android test APKs. Passed 6 app and 20 core JVM tests. Lint reported zero errors or fatal findings, with 34 app warnings per Debug/QA variant and 3 core warnings. |
| Instrumentation | The final Debug and test APKs passed all 31 app tests and the separate historical Ackpine recovery test on both Android 7 and 16. Instrumentation used Debug. Manual installation and visual checks used the minified QA APK. Android 7 (`build/evidence/compatibility/legacy/verification.json`) · Android 16 app (`build/evidence/compatibility/shipped/app-instrumentation.txt`) · Android 16 core (`build/evidence/compatibility/shipped/core-instrumentation.txt`) |
| Packaged artifacts | Verified APK signatures, ZIP alignment, ELF load alignment, QA APK/AAB signer agreement, bundled manifests and bundletool validation. Generated and inspected device APK sets for API 24 and 36. Production signing is owner-controlled. |
| Signed case-sensitive XAPK | Prior QA builds showed `inspect_invalid` for real case-distinct assets. The updated installer read the file, showed native Android confirmation and installed the signed base and English split. The Android 7 verification receipt (`build/evidence/compatibility/legacy/verification.json`) identifies the signed fixture and outcome. |
| Language and native splits | Android 16 recorded English and Arabic splits for the bilingual fixture. The mixed-native fixture placed an x86_64 ELF in the base and an ARM64 ELF in the English split. Android accepted the full package on ARM64 and reported `primaryCpuAbi=arm64-v8a`. |
| Loose APK selection | Selected a base and split in Android’s multi-select UI. Android 7 and 16 accepted the group. On Android 16, canceling the native prompt allowed immediate review of the same selection. Choosing two bases stopped before confirmation and explained how to select a matching set. |
| Standalone and containers | On Android 16, the final APK installed a signed standalone APK and then submitted signed APKS and APKM fixtures for a native update. Android recorded the QA installer and both split names. A fixture containing OBB data required explicit APK-only consent and produced the partial-data receipt. Android 16 receipt (`build/evidence/compatibility/shipped/08-expansion.png`) |
| Android outcome | A signed test-only APK on Android 7 and a valid package requiring an unavailable system library on Android 11 reached native confirmation. Both reported the specific Android failure. No failure message included the original raw OS exception. |
| Compact design | Android 11 compact review kept the full long filename visible. The missing-library receipt showed the recovery action and Technical details without scrolling. The final compact screenshots (`build/evidence/compatibility/visual/delivery/README.md`) identify the delivered APK. The preceding build also exercised dark mode at 200% text, native confirmation and cancellation. Large-text iteration (`build/evidence/compatibility/visual/shipped/README.md`) |

Build using the project wrapper, JDK 17 and the pinned SDK:

```sh
./gradlew :app:assembleQa :app:assembleDebug :app:assembleDebugAndroidTest \
  :core:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest \
  :app:bundleQa :app:lintQa :app:lintDebug :core:lintDebug
```

The build log (`build/evidence/compatibility/tools/delivery-build.log`), packaged-artifact audit (`build/evidence/compatibility/artifacts/delivery-audit.log`) and [fixture recipe](../scripts/generate-install-fixtures.py) identify the maintainer’s local run and the published fixture source. All handset reproductions here use local AOSP emulators and self-owned packages. The exact third-party XAPK, physical OEM behavior, production identity, signing and Play review remain unverified.

## Refined installer, 1.4.0-qa (6)

The review APK (`release/refined-1.4.0/pureapps-installer-qa.apk`) has SHA-256 `0180b401be10b2778bf15c37840a73443bcdffb8ac72222698b575131ed48073`. The [design review](REFINED_EXPERIENCE.md) records all 16 findings, screenshot iterations and remaining human qualification. The release files and matching source (`release/refined-1.4.0/README.md`) identify the tested internal build.

| Check | Observed result |
| --- | --- |
| Build and JVM | The final integrated build completed the integrated Gradle tasks including Debug, QA, QA bundle, test APK and lint. All 18 JVM cases passed, 6 in app and 12 in core, with zero skipped. |
| Device tests | All 26 app instrumentation tests passed on API 24 and API 36. The separate core test passed on both devices. It exercised a sanitized record from the earlier minified app, active and unknown states committed to the SQLite WAL, an empty store and a mismatched schema. The final test harness includes the AndroidX runner and the optional platform test libraries its Android 7 run needs. |
| Lint and translations | Zero lint errors. Each app variant reported 36 warnings, core reported 3. Remaining warnings include dependency versions, optional Kotlin extensions, target guidance and the previously reviewed inbound-intent flow. All 201 translatable English/Arabic names matched, as did format arguments in corresponding strings and shared plural quantities. |
| API 36 phone | The minified QA build selected a signed XAPK directly from Download, displayed its source, passed through native confirmation, installed base and config.en, and opened the fixture activity. A standalone APK also installed from Download. A five-file folder narrowed to two XAPKs. The same two results and query returned from inspecting a package. |
| API 30 permission and outcomes | Tested scrolled Review with Android access left off and then enabled. The granted return recreated the QA process and restored the same package identity at its original position. Partial installation required fresh unchecked consent. An Android cancel, full success and app-only partial success had distinct receipts. |
| Access and recovery across iterations | On API 24 a real 1.3 upgrade consolidated duplicate provider records and retained access. A blocked install kept its Security action in History. On API 30 an actual 105-file directory produced a scoped no-match message. After a share without a read grant, cancel returned to the explanation and reselecting Package-000.apk opened Review from the correct folder. |
| Adaptive UI across iterations | A 2560 × 1440 landscape emulator at 240 dpi exercised folder comparison, two-pane Files and native update confirmation. A 320 dp / 200% dark configuration kept a result visible above the keyboard and distinguished mixed Arabic/Latin filenames. A screenshot sample measured 6.62:1 between the focused button border and adjacent fill. |
| Packaged files | APK signatures, zip alignment, ELF LOAD alignment, all three distributable manifests, AAB configuration, bundletool validation and ARM64 API 24/36 split manifests passed. An independent JarFile reader authenticated 108 AAB payload entries against the QA certificate. Jarsigner reported a self-signed test certificate, no timestamp, unprotected ZIP attributes and a streaming order warning. |
| Legacy runtime upgrade | An installed minified build had a terminal Ackpine record whose serialized failure was incompatible after upgrade. On API 24 the new QA APK opened the same unmodified history. Its next native-confirmed install completed across actual process death and retained its result on cold relaunch. On incompatible data the guard requires only known terminal states and an empty Android installer session list before allowing a new install. |
| Production guard | The release validator stopped on the absent owner identity, approved version, privacy/source/support values and external upload signing. This delivery uses the internal ID and local QA certificate. |

From the project root, using the documented JDK 17 and installed SDK:

```sh
./gradlew --offline :app:assembleDebug :app:assembleQa :app:bundleQa \
  :app:assembleDebugAndroidTest :core:assembleDebugAndroidTest :app:testDebugUnitTest :core:testDebugUnitTest \
  :app:lintDebug :app:lintQa :core:lintDebug
```

API 24 app suite (`build/evidence/refined/legacy/r7-app-instrumentation.txt`) · API 24 core regression (`build/evidence/refined/legacy/r7-core-instrumentation.txt`) · API 36 app suite (`build/evidence/refined/tablet/final-instrumentation.txt`) · API 36 core regression (`build/evidence/refined/tablet/final-core-instrumentation.txt`) · Build log (`build/evidence/refined/final-build.log`) · Test, lint and resource counts (`build/evidence/refined/static-checks.json`) · Device receipts (`build/evidence/refined/`) · Source rebuild (`release/refined-1.4.0/REBUILD.md`)

## PureApps package picker, 1.3.0-qa (5)

The universal internal QA APK is `c6cdea8b287ca1b1de382d28ecc9739dd35ecf5ec3e6070f6da9b50b78eba940`. The [picker walkthrough](PACKAGE_PICKER.md) contains live app screenshots and explains the two OS access routes. Internal release and checksums (`release/picker-1.3.0/README.md`)

| Check | Observed result |
| --- | --- |
| Gradle and static checks | Built Debug, minified QA, QA bundle and the instrumentation APK. All 17 JVM tests passed. App lint reported 33 warnings per variant, including a new optional URI Kotlin extension suggestion, and core reported three. Zero lint errors. All 203 translatable English/Arabic string keys and their format placeholders match. |
| Android tests | 23 of 23 passed on Android 7 (API 24) and 23 of 23 on Android 16 (API 36). The new tests cover picker startup, Back and recreation, current-tree membership, child-byte selection, optional metadata, enumeration limits, cancellation and a provider that ignores cancellation. The test harness uses a synthetic provider and optional platform test libraries on older Android. |
| File access | The app displayed four package formats under a system-granted directory. A non-package file and a nested package were absent. Searching APK returned the ordinary APK, and tapping an XAPK entered Review. A native single-document choice supported later recent-file selection. Expired folder-file access led to Android reauthorization. |
| Installation | On the API 36 phone the folder-selected signed XAPK reached Android confirmation, installed its base and English split, and launched the fixture. Android 7 exercised the single-document route and the signed bundle-derived QA installation. |
| Appearance | Standard phone, landscape tablet, dark mode, Arabic right-to-left and 320 dp/200% text were exercised on emulators. Actual Android picker and confirmation screens use the device theme. Human TalkBack, real cloud-provider accounts and physical OEM devices remain open. |
| Packaged artifacts | Signatures, final manifests, ZIP/ELF alignment, QA bundle and device split manifests checked. The package adds no broad storage, media or network permission. The production validator rejected missing owner identity/signing information. |

The commands and receipts are under `build/evidence/picker/`. The main entries are `final-build.log`, `legacy-test-manifest.log`, `static-checks.json`, `artifacts/api24-final-instrumentation.txt`, `tablet/final/instrumentation.txt`, `phone/journey.txt`, `phone/adaptive.txt`, and the per-device screenshot directories. The rebuild receipt (`release/picker-1.3.0/REBUILD.md`) records the comparison of archive and working-tree build products.

## Mobile design family, 1.2.0-qa (4)

The final universal QA APK is `ddc6bc694ee0e7ab86822d63d69d194af8cc42a5d7608eecb1b41dccb2cc9141`. The [design audit and screenshot review](SITE_FAMILY_REVIEW.md) compares the live site with the native app. Internal release files and checksums (`release/family-1.2.0/README.md`)

| Check | Observed result |
| --- | --- |
| Build | The project wrapper completed Debug, minified QA, QA bundle, Debug test APK, app and core JVM tasks and lint. 17 JVM cases passed, comprising 5 journal and 12 package-processing cases. |
| Android tests | All 16 Debug instrumentation cases passed on API 24 and all 16 passed on API 36. The added case verifies that repeated top-level tab changes return to Home with a single Back, while a contextual history link returns to Settings. |
| Native install | The minified universal QA build on an API 36 phone requested Android confirmation for a signed synthetic XAPK, installed base and config.en, and opened the fixture. The API 36 landscape tablet completed a native update. The API 24 QA bundle installation completed a real split update and opened the fixture. |
| Bundle delivery | Bundletool validated the bundle. The artifact audit checked APK signatures, 108 signed AAB payload entries, packaged manifests, ZIP and ELF alignment. English ARM64 APK sets installed on API 24 and 36. A separate Arabic-and-English API 36 profile produced a config.ar split. After installing that set the tablet displayed Arabic Home and switched back to English. |
| Accessibility and resources | Local checks found 185 English and 185 Arabic translatable strings, with identical keys and argument formats. Visual and interaction results appear in the design audit. Human Arabic and physical TalkBack reviews remain open. |
| Lint | Zero errors, 32 warnings in each app variant and 3 in core. The first family pass introduced a Compose modifier-order warning. Reordering the optional modifier resolved it in the final build. Existing URI-intake data-flow and dependency findings are discussed below. |
| Production guard | The release validator rejected absent production identity and signing configuration as expected. The review APK and AAB use the internal identity and test key. |

Evidence under `build/evidence/family/` includes `final-build.log`, `translation-parity.txt`, `artifacts/api24-final-instrumentation.txt`, `tablet/shipped-instrumentation.txt`, `tablet/shipped-split-smoke.txt`, `tablet/arabic-split-smoke.txt`, `artifacts/production-guard.log` and screenshot/interaction sets in `phone/final/`, `library/final/` and `tablet/`. The earlier English-only bundle profile omitted the optional Arabic resources. This was verified by requesting Arabic on that installation and then repeating with the correct language split. An English-only offline sideload cannot acquire a missing language split without a new delivery.

## Visual refinement, 1.1.1-qa (3)

The [visual review](UI_REFINEMENT.md) records build-specific screenshots and observations. The final Gradle build completed the two APK variants, QA bundle, native test APK, all 17 JVM tests and lint. Lint recorded zero errors, 32 warnings in each app variant and three in core. The checks include parity of 181 translatable English and Arabic resource names and placeholder formats. All 15 instrumentation tests passed on Android 7 and all 15 passed on Android 16 using the final Debug and test APKs. The device receipts are `build/evidence/polish/artifacts/api24-final-instrumentation.txt` and `build/evidence/polish/tablet/shipped-instrumentation.txt`. Android 7 confirmed a real split-package update through the QA bundle installation and launched the fixture afterward. The final API 36 phone passed a real install and launch. See the current release folder (`release/polish-1.1.1/README.md`) for package identity, hashes and signers.

## Earlier redesign, 1.1.0-qa (2)

The [redesign review](REDESIGN_REVIEW.md) records the current screenshot rounds, accessibility measurements and device scenarios. The exact minified APK is identified by delivery checksums (`release/artifacts/SHA256SUMS`). The build produced both APK variants and the QA AAB. The 17 JVM tests passed (5 app journal, 12 core). Lint reported zero errors with 32 warnings per app variant and 3 core warnings. The app warnings include 3 URI-intake dataflow warnings. MainActivity extracts a typed content URI, checks its read-grant flag and Android permission, and constructs its own outgoing intents. Native missing-grant and valid-share paths were exercised. Other warnings cover dependency versions, target selection and Kotlin extensions.

The final Debug instrumentation suite passed all 15 cases on API 24 and all 15 on API 36, including unknown-relation wording, explicit consent, permission explanations, cancellation, startup and session recovery. Receipts are in `build/evidence/redesign/legacy/final-instrumentation.txt` and `build/evidence/redesign/tablet/shipped-instrumentation.txt`. The final minified QA APK was exercised separately through real Android install and update prompts. In compact portrait at 200% on API 36, Tab focused both permission dialog controls in sequence. Enter activated each independently. The keyboard receipt is `build/evidence/redesign/tablet/keyboard.txt`.

Bundletool validated the QA bundle, and the artifact audit checked packaged permissions and components, APK/Bundled signer agreement, device APK sets for API 24 and 36, APK ZIP alignment and the native libraries' ELF load alignment. The production guard returned the expected missing identity, URLs, version and signing configuration. The generated ARM64 split APKs were installed over QA and launched successfully on API 24 and API 36. Android 7 also confirmed both installed split hashes matched the generated files. Runtime on a real 16 KB device and owner-signed production qualification remain open.

### Historical qualification of version 1.0.0

The following run used the preceding build. Use its evidence for the scenarios and binaries identified there.

## Environment and reproducibility

- Universal Installer fork point is v2.0.2 at `1c85b809e3820546120a62286957bcd380bc901d`. See [upstream baseline](UPSTREAM_BASELINE.md).
- Apple Silicon macOS, OpenJDK 17.0.20.1, Gradle 9.3.1, AGP 9.1.1, Kotlin 2.4.21, Build Tools 36.0.0, platform 37.0, minSdk 24, targetSdk 36, and Ackpine 0.25.4. Bundletool 1.18.3 generates the device APK set.
- Device inputs were generated by `scripts/generate-install-fixtures.py`. The plain fixture starts at v1.0, the alternate signer APK is v1.1, and the signed archive fixtures contain v3 and the English configuration split. The fixture records its first launched version to detect data loss across updates.
- Verification outputs are local under `build/evidence/product/` and `build/qa-evidence/`. The shipped QA files and their source manifest are linked in the [release handoff](RELEASE_HANDOFF.md).

## Automated checks

| Check | Result | Evidence |
| --- | --- | --- |
| Build Debug APK and Android test APK | Passed | `build/evidence/product/final-launch-qualification.txt` |
| App and core JVM suites | 14 passed, zero failures | App 3 journal tests and core 11 archive and package requirement tests. Gradle XML in each module's `build/test-results/testDebugUnitTest/`. |
| Android UI and startup regression | 6 passed on API 24 and 6 on API 36 | `engine-api24/delivery-instrumentation.txt` and `final-api36/delivery-instrumentation.txt` record the delivered Debug build. A rerun with a populated library exposed an empty-list assumption in the welcome test. The fixed test checks welcome persistence with a populated or empty library. Includes a reproduced quick-tap startup regression, welcome persistence, explicit extra-data consent, permission explanation, partial outcome and status recovery. |
| Lint | No errors in the latest recorded Debug, core and QA lint runs | `final-launch-qualification.txt` and the modules' `build/reports/` lint reports. Reports include dependency update advisories, intentional target API selection and KTX suggestions. Lint also reports a taint warning on typed external URI intake. The referenced sink checks Android’s URI permission. The entry point does not relaunch an inbound intent. The manifest audit independently checks the deferred-notification permission exclusion. |
| Android manifest allowlist | Passed for the audited build variants | Release artifact manifest files and audit log. The AndroidX signature permission and request-install permission are the complete list. |
| Release configuration with missing owner inputs | Blocks protected release build | `qa-tooling-rehearsal/` contains separate direct assemble and bundle failure logs. See release handoff for the exact local commands. |

## Device scenarios

| Scenario | Result and evidence |
| --- | --- |
| Offline Android 16 phone, APK flow | Installed v1 with a single base. Before install, permission denial returned to review and left the fixture absent. Granting permission also returned to review without installing. Native cancel left no installed package. On retry, Android confirmed and PureApps launched Pocket Notes via **Open app**. See `brand-api36/permission-{denied,granted}.txt`, `fixture-after-cancel.txt`, `single-package.txt`, and `fixture-launch.txt`. |
| Android 16, XAPK update and process death | Android session 1147458375 stayed active across a process kill. Android's explicit update produced v3 with `[base, config.en]`. The restored PureApps result reported success. The journal had one matching terminal record, no active operation, and no staged files. Opening the fixture showed installed version 3 and first launch version 1. See `brand-api36/06-xapk-review.*` through `08-fixture-retained-state.*`, the three Android session dumps and the journal. |
| Android 16, required extra data | Review warned that OBB data would be left out. After explicit consent and Android confirmation, `10-obb-partial.*` shows the partial outcome with no Open app action. The system dump confirms v3 with `[base, config.en]`. Source-file SHA-256 manifests before and after match. |
| Android 16, conflicting update | Android refused the alternate-signer v1.1 update over v3. The app showed a generic restricted-update message. Android still reported v3 with the original signer and both splits. Because the fixture combines a lower version and different signer, this run does not isolate the cause of the platform refusal. |
| Android 7 (API 24), APK, XAPK and APKS | A branded Debug build used native confirmation to install v1, update to v3 with `[base, config.en]`, retain the fixture’s original first launch version, and perform a separate APKS fresh install. See `engine-api24/RESULTS.md` for the binary SHA and detailed evidence. |
| Android 7 persisted document grants | On the synthetic journal crash window, startup removed the orphaned APK grant, preserved the valid XAPK grant, and retained source hashes. See `engine-api24/12–15`. |
| Android 11 (API 30), APK and XAPK | The earlier APK flow installed v1 through Android. A minified build then installed XAPK v3 with `[base, config.en]`. Android 11 could not resolve the package-scoped launch intent. After the fix, the delivered minified QA APK confirmed the XAPK through Android and **Open app** resumed `FixtureActivity`. See `build/qa-evidence/product-api30/16-apk-system.txt`, `brand-api30/xapk-qa-package.txt`, `final-xapk-open-apk.sha256` and `final-xapk-open-activity.txt`. |
| Android 16, APKM on minified QA | Native Android confirmation installed the self-owned APKM, reported v3 with `[base, config.en]`, and **Open app** resumed the fixture. See `delivery-api36/apkm-package.txt` and `fixture-launch.txt`. The final rebuilt QA AAB was installed and cold-launched again. |
| Android 16, Files and history | Android exported a byte-identical copy, opened Sharesheet with the original APKM, removed a library reference without changing either file, and cleared the local history. See `final-api36/export-source-and-copy.sha256`, `after-remove-from-list.sha256`, `15-sharesheet.*`, and `16-history-cleared.*`. |
| Android 16, incoming package grants | The delivered minified QA app sent a selected APKM through Android Sharesheet to the delivered Debug app. With Android’s read grant, Debug opened package review and the OS had no active install session. A VIEW intent for the same test URI without the grant showed Home and created no session. See `delivery-api36/inbound-share-review.*` and `no-grant-inbound-*.txt`. |
| QA artifact install | Bundletool-generated APKs installed and launched on API 24 and 36. The standalone minified APK installed and opened on API 30. See `final-release/api24-bundle-install.txt`, `api36-bundle-install.txt`, and `api30-standalone-qa-install.txt`. |
| Tablet flows | Pixel Tablet AVD used the native picker, returned to review when permission was granted, installed v1/base and XAPK v3/base + config.en, opened the fixture, and updated the Files detail pane when selection changed. Normal-scale captures use the exact-logo Debug APK identified in the [tablet provenance](../release/store-listing/screenshots/tablet/README.md). |
| Dark, 320 dp and 200% text | Initial layout put the first action below the fold. The compact welcome retained both actions and **Choose file** opened the actual picker. See `final-api36/01-welcome-dark-320dp-200percent.png`, `02-welcome-dark-320dp-200percent-fixed.png` and `display-320dp.txt`. |
| Emulator timing | On the API 30 AOSP phone emulator, 20 cold launches of the minified exact-logo QA build reported Android TotalTime median 238 ms, nearest-rank p95 386 ms, max 479 ms. This is a local first-frame sample. See `final-release/api30-cold-starts.txt`. |

## Qualification still required for public launch

- Run Android in a verified 16 KB environment. The installed ARM64 phone image reports 4096 byte pages. SDK Manager did not install the Play-enabled 16 KB API 36 image because its additional license has not been accepted. Static APK alignment, ELF segment alignment and AAB alignment metadata can be checked without that image.
- Test physical devices from two OEM families, a certified Play device, representative ISAs and legacy-to-recent API levels beyond the emulator sample. Exercise messaging and cloud document providers, SD card where available, TalkBack, keyboard focus, foldable posture and resized/multi-window interactions.
- Perform novice usability sessions and performance testing on a representative mid-range phone. Local AOSP timing and screen captures provide development evidence only.
- Confirm public policy, upload-key and Play Console review outcomes against the owner-signed build. The supported APK-only outcome for OBB requires owner approval. OBB placement has no successful path in this build.
