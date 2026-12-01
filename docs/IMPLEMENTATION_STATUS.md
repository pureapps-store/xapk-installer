# PureApps Installer implementation status and resumption handoff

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
