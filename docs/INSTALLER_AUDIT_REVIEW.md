# PureApps APK Installer: second-pass audit review

23 December 2026 • Version 1.3.6 (136) • Uncommitted working tree on 0a76cb74

This is an independent second pass. `docs/INSTALLER_AUDIT.md` (issues PA01 to PA21) was written earlier the same day by another session and is not replaced. This review rechecked its main claims on the current tree, looked for what it missed, fixed what could be confirmed and reran the regression.

Evidence labels used below:

- **[run]** observed in this pass on the named emulator.
- **[code]** traced in source only. Not reproduced on a device.
- **[prior]** taken from the earlier audit or status log. Not rerun here.

**Every device result in this document comes from an emulator. No physical phone, TV or Fire TV was available.**

## 1. Executive summary

**Recommendation: not ready for production.** The reasons are in section 12.

What this pass changed:

| Result | Detail |
|---|---|
| 1 High bug fixed | SA04: deleting a package file from Library always failed on Android 14 and 16. |
| 1 crash path closed | N2: an unchecked network exception in the update check could crash the app on resume. |
| Storage leak reduced | I1: private install copies left by earlier runs are now removed at the next start. |
| 1 unpack step removed | P1: Android 8.1 and later no longer hash every unpacked byte a second time. No speed gain could be measured on emulators. |
| Transfer reliability | N1 (partial): the phone screen stays on while a Send to TV transfer is active. |
| Review survives an app kill | B1: a file opened from another app comes back after Android stops the app, for example when unknown sources is allowed on Android 11. |
| No ignored taps after Back | I2: leaving a package check no longer blocks the next selection until the old check ends. |

What is still open and matters most:

1. The slow install reported on a real Android 11 TV (20 to 30 s per step for a 280 MB APKM) is **not explained and not measured**. Emulators unpack 280 MiB in under 2 s, so they cannot reproduce it.
2. PA04: the update feed still points to an APK that returns HTTP 404.
3. PA11: no owner-signed release build exists, so the shipped artifact has never been tested.
4. No physical device run, no two-device Wi-Fi transfer run.

Security scans found no confirmed vulnerability and no usable secret. Nothing was suppressed.

### Scope

One Kotlin and Compose project, modules `:app` and `:core`. One exported activity serves phone and TV. There is no catalog, no URL downloader, no backend of its own and no AI feature. Network use is limited to phone-to-TV transfer on the local network (pinned TLS), the update metadata feed, optional Plausible analytics after opt-in and the legal pages.

## 2. Mobile audit

| Check | Device | Result |
|---|---|---|
| Mobile instrumented set (all classes except `ProductTvTest`) | Android 7.1, 1 GB, 1080×1920 @480 | [run] 222 run, 0 failures, final build. The shared-storage tests are skipped there, because the test cannot create files in Downloads on that image |
| Same set | Android 11, 2 GB, 1080×1920 @420 | [run] Final build, portrait: 224 run, 207 passed, 11 skipped, 6 failed. 4 are the model tests explained in SA05. 2 hit harness errors under load and passed twice alone |
| Same set | Android 16 phone, 2.5 GB | [run] 222 run: 207 passed, 11 skipped, 4 failed (SA05) |
| First-time Library setup through real Settings | Android 11, QA build | [run] All files access, then Install unknown apps. Android killed the app on the second toggle, Back reopened it on Library with "2 of 2 complete". No crash |
| Install APK | Android 11, QA build | [run] System prompt shown. Cancel returns to details. Install succeeds |
| Update 1.0 to 1.1 | Android 11, QA build | [run] System update prompt, version 1.1 installed |
| Wrong signer | Android 11, QA build | [run] Blocked before install with "This update doesn't match the installed app" |
| XAPK with a language split | Android 11, final QA build | [run] Installed as 1.2 with `splits=[base, config.en]`, installer recorded as the app |
| 227 MB APKM with a 200 MiB split | Android 11, final QA build | [run] Install, Cancel at the prompt, Install again, confirm: installed with `splits=[base, config.arm64_v8a]`. Installing it again from Library updated it. No false "file changed" refusal |
| New file while details are open | Android 11, QA build | [run] The file appeared in Library 1 s after Back, without Refresh |
| Open an APK from another app, tap Install, allow unknown sources, Back | Android 11, debug build | [run] Before the fix the app returned to Home and the review was gone. After the fix the file's details return with Install, and the install completes through the system prompt |

Not run on mobile: open-with from another app (shell cannot grant a document URI), real Wi-Fi send to a TV, rotation during a transfer, gesture and three-button navigation differences, tablets and foldables.

## 3. TV audit

| Check | Device | Result |
|---|---|---|
| `ProductTvTest` (65 tests) | Android 16 TV, 2 GB | [run] 65 of 65 passed on the final build. One earlier combined run had 1 intermittent failure (SA06) |
| `ProductTvTest` | Android 14 TV | [run] 62 of 65 in a combined run under load. 2 of the 3 passed twice when run alone. 1 is SA07 |
| D-pad install, debug build | Android 16 TV | [run] New APK listed 4 s after cold launch. Install opens the system prompt in 251 ms with focus on Cancel. Cancel returns to details. Left then OK installs. Result shows Reinstall, Uninstall, Open |
| Leftover staging cleanup | Android 16 TV | [run] After an install 1 private copy remained, also after a force stop. It was gone after the next start. 8 older folders (about 575 MiB) from earlier runs were gone as well once the final build had started |

Not run on TV: Android 11 TV (the reported device), Fire TV, a real remote, overscan on a real panel, the system Settings panel that Android TV shows for unknown sources, receive from a real phone.

D-pad focus, Back handling and row focus restore are covered by `ProductTvTest` only. That is Compose test evidence, not a remote in a hand.

## 4. Compatibility matrix

| Android | API | Form | Evidence | Result |
|---|---|---|---|---|
| 5.1 | 22 | phone image | [prior] | 8 legacy tests and native APKM, XAPK installs recorded earlier today |
| 6.0 | 23 | - | not run | - |
| 7.0 | 24 | - | not run | - |
| 7.1 | 25 | phone, 1 GB | [run] | Mobile set 222 run, 0 failures, shared-storage tests skipped. Core 2 of 2 |
| 8.0 to 10 | 26 to 29 | - | not run | AVDs for 27 and 28 exist |
| 11 | 30 | phone, 2 GB | [run] | Mobile set 207 passed, 11 skipped, 4 SA05 failures, 2 harness failures that pass alone. Manual install, update, signer and XAPK flows pass on the QA build |
| 11 | 30 | TV | not run | The reported slow device class |
| 12 to 13 | 31 to 33 | - | not run | - |
| 14 | 34 | TV | [run] | See section 3 |
| 15 | 35 | - | not run | - |
| 16 | 36 | TV, 2 GB | [run] | See section 3 |
| 16 | 36 | phone, 2.5 GB | [run] | Mobile set 207 passed, 11 skipped, 4 failed (SA05). Core 2 of 2 |

Build facts [run]: minSdk 22, targetSdk 36, compileSdk 37, four ABIs (arm64-v8a, armeabi-v7a, x86, x86_64), 16 KB page alignment passes.

## 5. Bug report

Severity is this review's judgement. IDs: SA = found by this pass, N = network review, B = storage boundary review, I and P = install pipeline review, PA = earlier audit.

### Fixed in this pass

| ID | Severity | Area | Problem | Verification |
|---|---|---|---|---|
| SA04 | High | Mobile and TV, Android 14 and 16 | Delete from Library always answered "Couldn't delete the file". The scan stored the file time in whole seconds, the delete check compared it with milliseconds | [run] Model test red before, green after on Android 16 TV. Passes on the Android 16 phone and on Android 11. Skipped on 7.1. Unit test added |
| N2 | Medium | Both | An unchecked exception from the update request escaped and could crash on every resume | Unit test added and passing. The failing state before the fix was not run |
| I1 | Medium | Both | Private copies of installed packages stayed until they were a day old | [run] A copy left after an install is removed at the next start. A 256 MiB limit on cached copies was added and has no test of its own. Copies are still kept while the app runs |
| P1 | Performance | Both, Android 8.1+ | Each unpacked APK was hashed with SHA-256 while unpacking, although the install step relies on the read-only file stamp | [run] Tamper test passes on 7.1 (hash path), 11 and 16 (stamp path). A 227 MB bundle installs, cancels and reinstalls on the final QA build |
| SA02, N8 | Low | Docs | Minimum API, TV support, Internet permission, ZIP64 and staging retention were described wrongly | Text corrected |
| SA03 | Low | Test | Badge alignment test failed by 1 px at 480 dpi on Android 7.1 | Tolerance raised by 1 px. Passes |
| B1 | Medium | Mobile | A review opened from another app was lost when Android stopped the app. The read access was tracked in memory only | [run] Reproduced on Android 11, then fixed and repeated by hand. Model test fails without the fix and passes with it |
| I2 | Medium | Both | Back during a package check left the app busy until the signature check ended, so the next tap was ignored | [run] Model test fails without the fix and passes with it. Not timed on a slow device |

### Partly fixed

| ID | Severity | Area | Problem | State |
|---|---|---|---|---|
| N1 | High | Send to TV | A transfer ends whenever the activity stops, so a sleeping screen killed long transfers | Screen now stays on during Connecting, Pending and Moving. Instrumented test passes. Rotation and switching apps still end the transfer. Not run with two devices |

### Open

| ID | Severity | Area | Problem | Evidence |
|---|---|---|---|---|
| PA04 | High | Update | Feed lists build 136 with a `/135/installer.apk` link that returns 404 | [run] |
| PA11 | High | Release | No owner-signed build. Release validation stops before signing | [prior] |
| SA01 | High | Build environment | The project sits in an iCloud-synced Documents folder. iCloud creates "name 2.ext" copies in build folders. This broke one build and doubled test counts | [run] |
| N3 | Medium | Send to TV | "Connect manually" only selects a TV that discovery already found. It cannot help on networks that block discovery | [code] |
| N4 | Medium | Update | A corrected artifact for the same build number is rejected by clients. The PA04 fix must ship under a higher build number | [code] |
| I3 | Medium | TV | After the TV fallback confirms success, the install session may stay open and block the next install | [code], unconfirmed |
| I4 | Medium to Low | Both | The app's ZIP screening and the ZIP library can read different directories of a crafted file. A crash is possible. No path to installing unverified bytes was found | [code] |
| B2 | Medium | Mobile | Incoming files need both the intent read flag and a URI permission. Some legitimate senders may be refused | [code], unconfirmed |
| SA05 | Low | Tests | 4 `ProductStartupTest` model tests fail on Android 11 and 16 phones, 3 of them on both TVs. They are skipped on 7.1, so no device shows them passing | [run], explained below |
| SA06 | Low | Tests | `mobileSendPageRequiresFileSelectionAndUserAction` fails now and then at line 239 on 7.1, 14 and 16 | [run], cause not established |
| SA07 | Low | Tests | `tvLibrarySearchReplacesHeaderOnBothTabsAndRestoresItOnClose` fails on Android 14 TV only. The screen works by hand | [run] |
| N5 to N7, B3 to B7, I5 | Low | Mixed | Listed in section 11 | [code] |

**SA05 in detail.** The tests are `installFromAppsShowsInstallingWhileInspectingThePackage`, `returningToAppsRefreshesInTheBackground`, `reviewAgainQueuesInstallWhileCheckingTheSavedFile` and `sharingDiscoveredArchivesFromTheListsPreservesTheFileAndName`. They build the view model without an activity. What was observed:

1. The first three fail the same way on a build of the last commit (0a76cb74), run on Android 11. Today's uncommitted work did not break them.
2. The fourth passes when no saved file index exists and fails on every run after an index is saved. With an index and no foreground event the model never rescans, so a new file never appears.
3. Without an index, a row appears while the first scan still runs. The app ignores list actions during that scan by design, and the phone shows only a spinner then.
4. By hand on Android 11 the real app does what the tests expect: a file added while details are open appears 1 s after Back, and install from details works.

Conclusion: the tests depend on device state and on timing. No product defect was found behind them. They still need repair, because they hide real regressions in this area.

## 6. Performance report

### Measured [run]

| Metric | Android 16 TV, QA build | Android 7.1 phone 1 GB, QA build |
|---|---|---|
| Cold start to first frame, 5 runs | 97 to 144 ms | 100 to 115 ms |
| Warm start, 5 runs | 19 to 43 ms | 49 to 67 ms |
| Memory (PSS) on Home | 34.6 MB | 26.5 MB |
| QA APK size | 2.38 MB | same file |

Unpacking a synthetic 280 MiB member on emulators took 0.2 to 1.9 s with and without the removed hash. The spread between repeats is larger than the saving, so **P1 shows no measurable gain on emulators**. The host CPU hashes far faster than a TV chip. On the Android 11 emulator a 227 MB bundle reached the system prompt 3 to 4 s after the Install tap.

### The reported slow TV install

Per installed byte the app did 3 reads, 2 writes, 2 SHA-256 passes, 1 CRC32 and 1 inflate. The system then verifies and optimizes the app after the prompt.

| Step the user sees | What runs | Changed here |
|---|---|---|
| Unpack (reported > 20 s) | Inflate, CRC32, SHA-256, write, then signature check | One SHA-256 pass removed (P1). CPU splits another split replaces are skipped (earlier today) |
| Install tap to system prompt (> 30 s) | The install library copies every byte into the system session with an 8 KiB buffer and syncs each file | Not changed. Library code |
| Confirm to done (about 20 s) | Android verifies, extracts and optimizes | Not under app control |

Not measured: frame times, scrolling smoothness, memory during a large install, battery, storage speed, anything on real hardware. The saving from P1 on a slow TV is an estimate from code reading (5 to 12 CPU-seconds for 700 MB), not a measurement. For large files that hash ran on a second thread next to the unpacking, so the saving in waiting time is smaller than the CPU time and may be close to zero on a multi-core TV.

Larger options left for the owner (section 11): copy fewer splits, check the base signature while other parts unpack, and prepare the system session during review.

## 7. Security report

### Tools [run]

| Tool | Version | Scope | Result |
|---|---|---|---|
| Gitleaks | 8.30.1 | 805 commits | 9 matches, all in removed upstream test files and an old roadmap. No usable secret |
| Gitleaks | 8.30.1 | Working tree | 1 match, prose in `docs/INSTALLER_AUDIT.md:119` |
| Semgrep | 1.190.0 | 6 rule packs and the local Android rules, metrics off | 17 findings, 1 parse error (`ProductInstallFlow.kt:192`). Same 17 before and after the fixes |
| OSV | API query | 121 release dependencies and apksig 9.3.1 | 0 advisories |

`brand.properties`, `key.properties` and `local.properties` are ignored by Git and untracked.

### Semgrep findings

| Count | Finding | Disposition |
|---|---|---|
| 2 | Exported `MainActivity` | By design. It is the launcher and the open-with target |
| 6 | Permission and permission-label hits | Expected for an installer |
| 1 | Custom trust manager in `TransferTls.kt` | Accepts only the pinned certificate fingerprint. Review found no bypass |
| 1 | Raw SQL query in `SystemInstallGateway.kt:91` | Constant query on a read-only database. No injection path |
| 1 | XML parser in a local build script | Bounded local tool |
| 6 | Test code only | Not shipped |

No finding was added to an ignore file.

### Permissions [run]

The QA build declares six: `MANAGE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE` (up to Android 11), `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES` and the library's private receiver permission. The merged QA and debug manifests pass `scripts/check-product-manifest.py --device-access --min-sdk 22`.

### Review notes [code]

- Every install goes through the system prompt. No silent install path was found.
- Staged package copies stay in app-private storage. P1 keeps tamper rejection: a staged file that changed after review is refused on both the stamp path and the hash path.
- Transfer: consent before any file is written, bounded sizes, pinned TLS. No gap found.
- Update client reads metadata only and does not download or install an APK.

Not done: dynamic traffic interception, review of a release build's obfuscation, testing against a hostile ZIP corpus (I4), penetration of the TV receive socket from a second device.

## 8. Promptfoo report

Not applicable. The app has no AI, LLM, prompt or chatbot feature. Promptfoo was not on the path in this session and was not run. Nothing was invented to make this section pass.

## 9. Code changes

All changes are uncommitted. Changes from this pass:

| File | Change |
|---|---|
| `app/.../state/DevicePackageFiles.kt` | `sameModifiedTime` compares file times at one-second precision |
| `app/.../state/PackageFileDeletion.kt`, `ProductViewModel.kt` | Use it for delete and incomplete-archive checks (SA04). Limit cached review copies to 256 MiB beyond the newest (I1). Pick up a still-valid read grant when a review is restored (B1). Release the busy state at once when a package check is cancelled, and stop a cancelled check from releasing a later one (I2) |
| `app/.../updates/AndroidUpdateFeed.kt` | Unchecked request failures become `IOException` (N2) |
| `app/.../presentation/product/ProductScreen.kt` | Keep the screen on during an active transfer (N1) |
| `core/.../install/PackageInspector.kt` | Skip the staging SHA-256 where the read-only stamp is used (P1). Prune leftovers from earlier processes (I1) |
| `core/.../install/PackageArchive.kt` | `extract` takes a `hash` flag. CRC32 is always checked |
| `docs/THREAT_MODEL.md`, `COMPATIBILITY.md`, `ARCHITECTURE.md` | Corrected stale statements |
| Tests | 2 new unit tests, 1 extended unit test, 3 new instrumented tests, 1 tolerance fix, benchmark times both hash modes |

Earlier the same day in this session: redundant CPU splits are skipped during unpack, and `android:stateNotNeeded="true"` on `MainActivity` fixes the exit after allowing unknown sources.

Not changed: package ID, signing, version, permissions, design or branding.

## 10. Build and release status

| Item | Result |
|---|---|
| Offline Gradle build, debug, test APKs and QA | [run] Successful |
| Unit tests | [run] Core 32, app 56. 0 failures |
| Lint | [run] 0 errors. 48 app warnings, 1 core warning |
| Manifest allowlist | [run] Passed for QA and debug |
| QA APK | [run] `com.pureapps.xapkinstaller.qa`, 1.3.6-qa (136), debug certificate, 2,384,149 bytes, SHA-256 `2cfb6ab5cf23711c1a090e6f976ae5c724e9c95564d99d0c6ad8ee67f6c3a266` |
| Exported copy | `../output/PureApps-APK-Installer-1.3.6-QA-Audit-Fixes.apk` |
| Release build | Not built. Needs the owner's signing key and approval |
| Commit | None made |

The QA APK is signed with the Android debug certificate. It is for testing only and cannot update a store install.

## 11. Outstanding issues

### Needs the owner

1. Measure the three install steps on the real Android 11 TV with the exported QA APK.
2. Fix the update feed (PA04) under a build number above 136 (N4).
3. Provide signing access and release details so a release build can be made and tested (PA11).
4. Move the project out of the iCloud-synced folder (SA01).
5. Decide on preparing the system install session during review (P4). It changes when Android sees the package.

### Needs hardware

Physical phone and TV runs, Fire TV, a real remote, two-device transfer, low-storage and slow-storage behaviour.

### Open code items

- Medium: B2, I3, I4, N3, N1 rotation.
- Low: N5 receiver read has no total deadline. N6 manual update check compares version text. N7 legal page blocks redirects and has no certificate-error page (unconfirmed). B3 a stale open-with intent can replay after a restart. B4 export target is not checked for write access. B5 storage permission "don't ask again" dead end on Android 6 to 9. B6 delete catches only four exception types. B7 a full storage walk starts on every resume. I5 one error path restores the session outside the guarded block.
- Performance: P2 copy fewer splits, P3 check the base signature while other parts unpack.
- Tests: SA05, SA06, SA07.

### Not covered by this pass

Android 6, 7.0, 8 to 10, 12, 13 and 15. Android 5.1 was not rerun. Frame timing and accessibility with a screen reader were not measured.

## 12. Final release recommendation

**Not ready for production.**

This is about evidence, not about the code that was tested. On emulators the install path behaves correctly where it was exercised: by hand on Android 11 (phone) and Android 16 (TV), and through the instrumented suites on Android 7.1, 11, 14 and 16. Four things block a production claim:

1. The artifact that would ship (owner-signed release) does not exist and was never tested.
2. The update feed is broken for every installed copy.
3. Nothing was run on a physical device, and the one field report (slow install on an Android 11 TV) is unexplained.
4. Medium issues I3, I4, B2 and N3 are traced in code but neither reproduced nor fixed.

Fastest route to "ready after minor fixes": run the QA APK on the real TV and record the three timings, fix the feed, then make and test one signed release build.
