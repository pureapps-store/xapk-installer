# PureApps Installer 1.5.0 device review

## The four handset photos

The review photos identify a Yalla Ludo XAPK for `com.yalla.yallagames`. Its name and certificate had been read by the time the review appeared. Another photo shows the Android handoff. The last photo displays `inspect_invalid`. In both the archived 1.0 source and the 1.4 source, that code belongs to local inspection before a native session starts. The stills provide no session ID, Android rejection reason or archive bytes that tie the final error to a specific package attempt.

A signed synthetic XAPK reproduced the exact old diagnostic. Two valid assets in its base APK differ only by letter case. Earlier code folded both paths to the same name. The identical archive was accepted by the updated app and installed by Android. This establishes a real false rejection. Confirming whether it explains Yalla Ludo requires the original file and device conditions.

## What changed for the person installing an app

| Observation | Change |
| --- | --- |
| The action, trust warning and status panel on the photographed Review screen repeated the decision. Long filenames and the certificate competed for attention. | The current review leads with the app, version and full source name. One short trust cue sits beside **Continue in Android**. Technical details disclose the selected APK count, Android requirement, package ID and grouped, copyable fingerprint. |
| The handoff could look like another installation decision. | The waiting state describes what happens in Android. A recovery action appears when the app can reopen confirmation. Android still presents the native approval dialog. |
| The same generic message could be used for a damaged input or Android rejecting a package that PureApps had already read. Retrying the same incompatible file gave little help. | Local diagnostics identify the archive, manifest, APK-set identity, or signature stage. Android outcomes preserve known official codes and show a reason-specific next action. Missing libraries, developer test builds, missing parts, SDK or CPU mismatches, signer conflicts, downgrades and storage errors have separate handling. Unknown vendor messages stay private. |
| The primary action in a failed receipt drew attention to repeating a permanent failure. | A permanent failure offers a replacement file. A canceled group can be reviewed again while read access lasts. The failure screen keeps the filename, explanation and expandable, copyable diagnostic together. |

The [review, native prompt, successful installation and rejection screenshots](../release/compatibility-1.5.0/screenshots/review-overview.png) were captured from Android. On the compact Android 11 screen, the first pass left the diagnostics disclosure below the fold. Reducing the spacing around the error summary brought it into view while preserving the action sizes. [Compact verification](../build/evidence/compatibility/visual/delivery/README.md)

## Installation compatibility

- Android asset and resource names can differ by ASCII letter case inside signed APKs. The reader still rejects exact duplicate names, unsafe paths, ambiguous wrapper entries and unsupported encryption. Package identity, signer integrity and bounded private staging remain enforced.
- A user can long-press separate APKs in Android’s document picker and select a base plus matching splits for one normal install session. The app verifies explicit read grants, groups the complete selection and explains when the selected APKs belong to different builds or contain more than one base. Groups are one-time selections. A single archive remains convenient for reopening, sharing and exporting from Files.
- Device language matching uses Android’s system preferences and keeps matching translations for selected modules. Native-library payloads are evaluated across the selected APKs. Explicit architecture configuration splits still need a match for their module. The platform decides the final outcome. Android uses different APK deliveries for different configurations. [Android bundletool documentation](https://developer.android.com/tools/bundletool)
- Supported inputs include signed standalone APKs and compatible, unencrypted XAPK, APKS and APKM sets. Arbitrary multi-variant archives, encrypted wrappers, publishing AABs and missing required splits can require another delivery from the publisher. Expansion data remains a separate, explicit APK-only choice. Hardware, platform policy, update signing and storage can still prevent installation.

## Reproduce with synthetic files

The fixture generator uses a disposable signer and compiles a real APK with AAPT2. It produces a case-distinct base, configuration splits, a multilingual XAPK and a valid APK requiring an absent system library. Use one generated directory for every build in a before-and-after comparison because generating it again creates a new signer.

```sh
python3 scripts/generate-install-fixtures.py build/compat-fixtures --build-tools 36.0.0
(cd build/compat-fixtures && shasum -a 256 -c SHA256SUMS)
adb push build/compat-fixtures/pocket-notes.xapk /sdcard/Download/
adb install -r release/compatibility-1.5.0/pureapps-installer-qa.apk
```

Open PureApps, choose the XAPK in Downloads, continue in Android and confirm. After completion, inspect `adb shell dumpsys package com.example.installer.fixture` for the installer identity and split list. The [test report](TEST_REPORT.md) and [release files](../release/compatibility-1.5.0/README.md) identify the shipped build and verification evidence.

## Remaining device-specific question

Retest the exact Yalla Ludo XAPK on the affected phone. If it still fails, capture the phone model, Android version, PureApps version and the text from **Technical details → Copy technical details**. No private filenames or raw OEM exception messages are added to that diagnostic.
