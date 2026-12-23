# PureApps APK Installer engineering audit

23 December 2026 • Version 1.3.6 (136) • Local work based on 0a76cb7

## 1. Executive summary

**Not ready for production.** Local installation worked with native Android confirmation on both a phone and a TV emulator. The most serious reproduced defect deleted previously received files on Android 5.1 through 9 when another transfer completed. The fix preserves those files. Other changes address TV focus, legacy discovery, WebView controls, search, list position and cache memory. The [pre-fix issue log](INSTALLER_AUDIT_BASELINE.md) records the findings and follow-ups before the corresponding edits.

Two distribution blockers remain. Normal production validation requires verified owner information and signing access. The website advertises a package that could not be fetched. Rendering performance and device coverage also fall short of the requested proof. This was emulator testing. No live users, production telemetry, real devices or signed release rollout were used.

### Architecture and scope

The application is one Kotlin Android project. The app module hosts a single exported MainActivity, Compose navigation, Home, Library, History, Settings, local transfer and saved state. Mobile uses compact and wide layouts with hinge handling. TV uses a separate remote-driven layout with shared detail controls. The core module inspects archives, validates and stages selected files, checks signing identity and compatibility, and manages Android installation sessions. Android UI mode and the Amazon Fire TV feature determine TV routing. There is no remote catalogue to filter and no generic internet APK downloader. The APK list describes local files, which do not necessarily declare a TV launcher or remote controls.

Inventory included main and variant manifests, resources, pinned dependency catalogue, Gradle configuration, core and app source sets, tests, CI and fixture scripts. Persistent data includes the private installer journal, device index, received-file references, consent and update preferences, and Ackpine session storage. The saved device index is optional and rebuilt from device data. No origin for specific code can reliably be inferred from style. The large ViewModel and TV composable combine many responsibilities. Avoid rewriting them during a compatibility release. Separate transfer and package state changes incrementally under existing tests.

## 2. Mobile audit

- The optimized QA app ran through startup, Home, Library setup, file access, local APK review, Android installation, app status and History on Android 11. Used synthetic Pocket Notes packages. Canceled the first Android prompt, confirmed the next one, reinstalled 1.0, tried a conflicting signer and installed the two-part 1.2 XAPK. PackageManager reported the base and language split. The signer conflict produced a specific error. A subsequent downgrade was refused and the installed version remained 1.2. History showed the cancellation, successful operations and downgrade failure.
- Instrumentation exercised app launch and appearance, storage choices, consent, incoming intents, installed apps, search, filter, sort, scrolling, technical details, permissions, delete confirmation, help, update prompts, review state, retry, restart and journal handling. Some actions are asserted as outbound intents or model transitions. They do not establish that another app completed a store, email, uninstall or sharing action.
- The Library now holds the unfiltered list position across review, progress and result. Switching tabs requests the top. Search keeps a separate list. Long titles on older text engines use measured overflow when the platform misses middle ellipsis. The older mobile search editor uses the compatible value-based input path and preserves the shared query and cursor. The regression switches repeatedly between empty, blank, and populated searches.
- Wide layouts show a preview alongside the selected row. The original landscape runs had many phone-only assumptions about unique labels, width and horizontal scrolling. The search and press checks now target actionable rows. Other wide-layout assertions still need an adaptive test pass. A successful portrait run cannot close those findings.

## 3. TV audit

- Both dedicated Android TV images reported television and Leanback features, 1920 × 1080 at 320 dpi. The same app showed the sidebar, Receive and remote controls. Phone mode presented Send to TV. The TV suite includes a phone-mode control, so its total is not a count of distinct TV-only screens.
- On API 34 the QA flow used D-pad and OK through app settings, the installation permission, Show APKs, package selection and the system installer. A synthetic XAPK installed with its language split. Focus landed on Open. Back returned to the selected file with the Installed badge. A second exercise repeated sidebar changes and reopened details, then verified focus returned to the same row.
- Rate waits for dialog window focus. The Library intercepts Back for a blank field before the keyboard can consume it. Directory checks the current window IME state on Back. Both full TV reruns finished with no reported failures. Focus tests also cover permissions, restored selection, navigation, Help, licenses, history, action buttons and dialogs.
- Older Android images ran selected TV composables with a TV configuration. They do not emulate the system TV launcher, physical remote, OEM installer or Amazon services. Actual viewing-distance readability, overscan, hardware Menu and long presses on every control remain unverified.

## 4. Compatibility matrix

All rows are emulators. RAM is approximate guest capacity. Counts are AndroidJUnitRunner totals. Tests with unmet assumptions may be skipped by the runner. Results describe the named run, including intermediate failures below. Neither skipped assertions nor stopped runs are counted as independent passes.

| Environment | RAM | Evidence and limits |
|---|---:|---|
| Android 5.1, API 22 | 2 GB | 13 selected app tests and 2 core tests passed after the initial fixes. A final 13-test mixed run passed, including receipt order, search, keyboard and selected TV layouts. See PA08 and PA18. |
| Android 7.1, API 25 | 1 GB | 13 selected app and 2 core checks passed. The initial full wide run had 41 failures in 218. The extra forced TV run was stopped under host pressure. A later 13-test mixed run passed. At phone width, one test failed on an Android 8-only method. After PA21 the full 221-test rerun reported zero failures. Both core checks passed. |
| Android 8.1, API 27 | 1.5 GB | Initial portrait suite had 12 failures in 218. A later run still had three failures in 220. Final portrait run completed 221 app and 2 core checks without failures. Eight selected TV layout checks passed in landscape. |
| Android 9, API 28 | 2 GB | Initial portrait suite had 12 failures in 218. Final portrait run completed 221 app and 2 core checks without failures. |
| Android 11, API 30 | 2 GB | 220 mobile and 2 core checks completed without reported failures at phone width. Initial landscape run had 33 failures in 218. System UI logged a finalizer timeout under host pressure. Its process was com.android.systemui. |
| Android 14 TV, API 34 | 2 GB | Initial 73 with 2 failures. Intermediate 75 with 3 failures including PixelCopy and Espresso idle timeouts. Full rerun 76 with zero failures. Core 2 passed. |
| Android 16 mobile, API 36 | 3 GB | Initial 219 with 5 failures. Rerun 220 with zero failures and 2 core checks passed. |
| Android 16 TV, API 36 | 2 GB | Initial 73 with 1 failure. Intermediate 75 with 1 intermittent search failure. Full rerun 76 with zero failures. Core 2 passed. After interruption, the separate 65 TV and 11 accompanying checks passed again. |

The Android 8.0, 10, 12, 13 and 15 releases were reviewed for API boundaries but did not have distinct runtime runs. Android 5.1 through 7.1 use the older install-source model, Android 8+ uses per-source settings, Android 10+ uses pending MediaStore downloads and Android 11+ adds package visibility and broad-storage settings. Modern Android still makes the final install decision. Real Fire OS 5+, Android TV 7–9, tablets and foldable hinges remain coverage gaps.

## 5. Issue register

The baseline contains reproductions, expected and observed outcomes, causes and recommended changes. The following results correspond to those IDs.

| ID | Severity and scope | Outcome and remaining risk |
|---|---|---|
| PA01 | Critical • TV Receive before API 29 | Fixed. The old path deleted earlier transfer directories and retained one reference. Regression reproduced a missing first URI, then verified two successful receipts and one interrupted write. The recent index retains up to 100 references. Eviction never removes a completed file. No recovery of previously lost data is implied. |
| PA02 | High • TV Rate | Fixed. Wait for window focus before requesting the fifth star. Verified on both TV images. |
| PA03 | High • legal WebView | Legacy callbacks now handle failed loading and block uninvited navigation. Tests on old and modern Android. No guarantee that every vendor WebView handles redirects identically. |
| PA04 | High • distribution | Open. Feed and hosting disagree. See section 7. |
| PA05 | Medium • platform intents | API guards and legacy system-handler filtering implemented. Instrumentation and lint checked. OEM handler availability still varies. |
| PA06 | Medium • inventory | SHA-256 content digest replaces retained full JSON for duplicate detection. Cache tests passed. No claim of a measured 4 MiB PSS improvement. |
| PA07 | Medium candidate • LAN progress | Closed by inspection. The existing implementation already suppresses duplicate percentage updates while recording activity on every chunk. No throttling change needed. |
| PA08 | Medium • discovery | The API 22 resolver omitted TXT. A bounded service label now also carries the full fingerprint. New clients reject conflicting representations. Old TXT-only names remain accepted where TXT is supplied. An old sender may display the encoded suffix. A separate old-emulator address lookup timed out under load. The six transfer and receipt checks passed on retry, followed by successful ten- and thirteen-test mixed runs on API 22. Recheck discovery on physical routers. |
| PA09 | Medium • adaptive and screenshot harness | Partially resolved. Updated stale expectations for four bottom tabs, responsive button rows, readable status, platform file sizes, downgrade copy, asynchronous navigation, keyboard and appearance. Added older root capture. Full wide regression still outstanding. |
| PA10 | Low • build XML | Bounded UTF-8 parser rejects DTD, entity declarations, NULs and excessive size. The import warning remains visible. |
| PA11 | High • release | Open. Normal validation fails before signing. |
| PA12 | Medium • Library | Fixed. Scroll to row 26, visit details, return and compare position. Passed phone regression. |
| PA13 | Medium • long titles | Measured overflow fallback. Verified single line and full-name dialog on older portrait images. |
| PA14 | Medium • low-memory tests | Fixed the test-only heap failure with streaming comparison. Original error allocated an additional 18.6 MB on a 48 MiB heap. |
| PA15 | Medium • TV Directory | Second Back now consults live IME visibility. Full TV reruns passed. Recheck on hardware keyboards. |
| PA16 | Medium • TV Library | Empty search intercepts early Back. Full TV reruns passed. |
| PA17 | Low • Library scrolling | TV observes changes to entry-row status. Mobile reads transient scroll values during the existing side effect. Two mobile lint warnings cleared. |
| PA18 | Medium • legacy TV animation | API 22 normal platform animation continued when the Compose clock was paused. A deliberately blocked UI thread still froze the pre-N spinner. API 27 passed the blocked-thread test. Forced portrait TV layout checks were invalid for the TV viewport. See section 11. |
| PA19 | High • legacy Library search | The API 22/25 input-session exception persisted after focus-only changes. The value-based editor passed the original rapid-switch sequence on API 22 and 25. Confirm on original hardware. |
| PA20 | Medium • transfer test isolation | Stable application context for FileProvider lookup avoids caching one test wrapper's root in later cases. Verified by changing test order. |
| PA21 | Medium • mobile test harness | A full API 25 portrait run had one failure in 221. The test called an API 26 permission method. The test helper now reads the global setting before Android 8. See the matrix for the rerun. |

## 6. Performance

The table compares local optimized QA measurements before and after the first round of fixes. Later editor and test changes were covered by functional runs. Each time is the median of three ADB launch waits. Cold means force-stop then start. Resume means Home then return to the task. Neither measures time to a fully populated Library. PSS is the last proportional memory sample. CPU is the last visible process percentage from dumpsys cpuinfo. A missing sample is shown as —. Zero CPU can mean an idle or short sampling window. The final column is janky frames divided by reported frames from gfxinfo.

| Profile | Guest MiB | Cold ms | Resume ms | PSS MiB | CPU | Janky / total |
|---|---:|---:|---:|---:|---:|---:|
| 5.1 mobile | 2009 | 459 → 245 | 296 → 385 | — → — | 0% → 0% | — → — |
| 7.1 mobile | 1001 | 174 → 148 | 88 → 290 | 26.3 → 25.8 | — → 0% | 17/19 → 175/185 |
| 8.1 mobile | 1494 | 856 → 301 | 492 → 335 | 25.1 → 24.6 | — → 0.1% | 9/9 → 8/8 |
| 9 mobile | 1937 | 665 → 657 | 149 → 118 | 33.6 → 33.6 | — → 0% | 11/12 → 9/9 |
| 11 mobile | 1984 | 502 → 398 | 233 → 287 | 30.8 → 33.2 | — → 6.1% | 6/6 → 7/7 |
| 16 mobile | 2976 | 659 → 1283 | 81 → 600 | 28.8 → 29.4 | — → 0% | 5/6 → 5/6 |
| 14 TV | 1979 | 1482 → 1810 | 314 → 328 | 32.0 → 36.5 | — → 4.3% | 6/6 → 8/8 |
| 16 TV | 1975 | 332 → 726 | 72 → 62 | 33.8 → 34.4 | — → — | 8/8 → 8/8 |

Median waits met the 3 s cold and 1.5 s resume targets. Android 16 had a 3,869 ms resume outlier. The 5.1 PSS parser returned zero, so that row omits it. Allocated heap there rose from about 23.2 to 24.5 MiB. These are small samples using virtual GPUs and concurrent guests. The Android 11 orientation changed, and the Android 16 phone baseline was taken during investigation. Neither the faster nor the slower rows establish causality. CPU data is insufficient to compute a reliable change. The frame results do **not** demonstrate 60 FPS.

- **Mobile navigation.** Ten cycles of Home, Library and History on API 30 reached the intended final page. PSS moved from 41,358 to 45,830 KiB. 77 of 78 frames were flagged, p50 57 ms and p95 133 ms. The phone list returned to the same row after the fix. A system UI watchdog occurred during heavy emulator contention.
- **TV navigation.** Five sidebar cycles plus Right, OK and Back on API 34 returned to the chosen file. PSS went from 36,812 to 43,248 KiB. CPU sampled 2.1%. 39 of 51 frames were flagged, p50 42 ms. One activity remained. These results do not rule out leaks or quantify battery use.
- **File handling.** The device index now retains a 32-byte digest to compare writes in place of a JSON copy of up to 4 MiB. The low-memory test streams its comparison. No measured improvement in total process memory is attributed to either change.
- **Network transfer.** There is no URL download manager. A test sent 1,048,593 synthetic bytes over pinned TLS on loopback, checked the consent boundary and compared the entire receipt. Observed acceptance-to-completion times were 329 ms on 5.1, 309 ms on 8.1, 350 ms on TV 14 and 351 ms on TV 16, including a roughly 300 ms poll. Stress runs verified 293,601,297 bytes (280 MiB plus 17 bytes) on Android 7.1 and Android TV 16. Acceptance to completion took 983 ms and 1,294 ms respectively. This larger test uses a repeating 1 MiB block. The timing excludes the subsequent full byte comparison. No equivalent baseline existed. This is neither Wi-Fi throughput nor proof of transfer across different devices. The data was a test payload, separate from the installation fixtures.
- **Storage timings.** A single synthetic 32 MiB archive run for stored and deflated entries gave the following elapsed milliseconds. These tests do not measure Android confirmation latency or a 280 MiB commercial bundle.

| Profile | Stored before → after | Deflated before → after |
|---|---:|---:|
| 5.1 | 92 → 109 | 52 → 303 |
| 7.1 | 316 → 252 | 105 → 269 |
| 8.1 | 72 → 72 | 51 → 62 |
| 9 | 246 → 64 | 203 → 62 |
| 11 | 104 → 202 | 65 → 212 |
| 16 mobile | 59 → 85 | 39 → 33 |
| 14 TV | 144 → 114 | 71 → 68 |
| 16 TV | 209 → 339 | 141 → 72 |

For release qualification, rerun serially on low-end ARM hardware using identical data, collect startup-to-content traces and sustained scroll frame times, then compare retained heaps and disk use after repeated installs, failures and receipts. The current evidence does not establish a performance improvement across devices.

## 7. Security and privacy

### Scanners and dependency review

| Check | Results and disposition |
|---|---|
| Gitleaks 8.30.1 | Redacted all-ref history scan processed 805 commits and reported nine matches before and after. The original directory and source scans found zero. The final source scan reported one generic credential match on the next row of this report. The matched words are adjacent test class names. This is a documentation false positive, retained in the raw report. Allowlists in source comments were ignored. |
| Historical findings | Seven synthetic test markers and one deliberately invalid long fixture in VirusTotalScannerTest, VirusTotalKeyManagerTest, Iteration2AdversarialStressTest and Milestone1ProviderAdversarialTest. One prose match in ROADMAP.md line 45. Historical commits cc3c5c8, cb81c20 and fd376ec. No usable secret identified. No history rewrite or key rotation performed. |
| Semgrep 1.190.0 | Initial Kotlin, Java and security-audit community packs found the XML parser import. The Android registry pack was unavailable (404). Added five local Android checks to the same packs. The final source scan ran 94 rules on 215 files with zero scan errors and flagged nine findings. Two ignored files are outside that scan. Rule coverage changed, so the counts are not comparable. No finding was suppressed. |
| Maven dependencies | OSV batch lookup for 115 resolved release Maven coordinates returned no matches. This is a point-in-time lookup and does not cover unpublished vulnerabilities, build tools or all transitive native code. No automatic version upgrades. Preserve the compatibility pins pending dedicated upgrade testing. |

The nine Semgrep findings are listed below. The scanner labels them blocking. Review found no confirmed critical exploit. This is a manual disposition, not a clean raw scan.

- Two storage manifest overlays request broad access. Two further manifest hits request package installation and removal. The two matching labels in ProductInstallFlow describe permissions in the UI. They do not grant anything.
- The exported launcher accepts external file intents by design. Treat incoming names, MIME, lengths and content URIs as untrusted. Providers are private and grant access to specific URIs. Android confirmation remains mandatory. Existing archive checks bound metadata and signature reads, reject unsafe extraction and check split consistency. Resource exhaustion on real low-storage devices remains a test gap.
- The custom trust manager in TransferTls checks the exact certificate fingerprint for the session. The tests cover mismatched identity and explicit acceptance. The fingerprint advertised by local discovery is public. It can bind the connection to an advertised endpoint but cannot authenticate who advertised it. A misleading device name on a shared network is a residual risk. Use a trusted LAN and verify the recipient before sending. Consider authenticated pairing for untrusted networks.
- The Python build validator still imports ElementTree. It now bounds manifest input to 4 MiB, requires UTF-8 and rejects DTD, entity declarations and NULs. Valid merged manifests passed. Five negative parser cases rejected unsafe or malformed inputs. This is a local build tool, outside the Android runtime.

### Permission inventory and data handling

| Effective permission | Purpose and review |
|---|---|
| INTERNET | Local transfers, update metadata, legal pages and optional telemetry. Android grants this at installation. |
| READ_EXTERNAL_STORAGE through API 30 | Legacy file reading and older TV settings. Android scoped-storage restrictions still apply. |
| MANAGE_EXTERNAL_STORAGE | Broad shared-file enumeration and user-initiated deletion in both production variants. Verify that Play accepts the declared core use. Prefer the file picker wherever device-wide access is unnecessary. |
| REQUEST_INSTALL_PACKAGES | Hands a user-selected package to the Android installer. Keep the restricted-permission declaration and demonstration current. |
| REQUEST_DELETE_PACKAGES | Opens the system uninstall flow at user request. |
| Package-specific DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION | Signature-scoped AndroidX receiver protection. |

Merged manifests excluded QUERY_ALL_PACKAGES, advertising ID, notification posting, wake locks and silent installation privileges. Visibility is limited by Android queries. Backup is disabled. The legal WebView disables scripting, file access, content access and mixed content, and is destroyed on disposal. Older WebView callbacks now apply navigation controls. Recheck OEM browsers before launch.

Optional Plausible analytics is enabled only as a release capability and requires user consent. Direct, QA and debug disable it. Events use fixed categories and version information. No filenames, package hashes or typed searches were observed in that event path. Servers can see network addresses. Analytics uses short timeouts without a persistent retry queue. Server retention, real consent analytics and third-party server logs were outside this local review.

For file access the setup screen explains package discovery and sends users to Android settings. It should make the breadth of all-files access clear even when only package formats are shown. Choosing one file would allow a narrower grant on devices with a picker. Install and uninstall actions are explicit and retain Android confirmation. Without the restricted permissions users would need to initiate those actions from another app or Settings. The signature permission is internal and needs no user prompt. No additional runtime permission is required to reach the network, so explain network use through privacy information and keep telemetry optional.

### Update service

The [production metadata](https://updates.pureapps.com/android/pureapps-xapk-installer/latest.json) returned HTTP 200 in about 757 ms at the time of inspection. It advertised 1.3.6, build 136, minimum supported build 120 and artifact minimum SDK 26. The referenced [build 135 APK](https://downloads.pureapps.com/android/pureapps-xapk-installer/135/installer.apk) returned HTTP 404 for HEAD and GET. The local production manifest declares API 22. Confirm whether different SDK floors are intentional. Publish only a matching, owner-signed artifact and verify the URL, size, checksum and SDK floor against that file.

The client uses HTTPS, bounded update responses, timeouts, ETag caching and retry controls. Manual version comparison directs the user to Google Play. Automatic policy distinguishes current, suggested, below-minimum and incompatible builds. A new version string alone does not force every older user to upgrade. No production service was modified.

The QA variant intentionally has no live update coordinator. On the Android 16 TV emulator, EDGE bandwidth and 3.5–4 s simulated network latency were applied to the Privacy policy screen. Back returned to Settings during loading. Terms also returned to Settings after restoring normal network conditions. These checks verify navigation while waiting, not document rendering. Unit tests separately exercised conditional GET, response bounds, caching, errors and refusal of redirects.

Platform references for the legacy fixes are the [Android 5.1.1 NSD resolver](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-5.1.1_r38/services/core/java/com/android/server/NsdService.java#L473-L508) and [Android WebViewClient callbacks](https://developer.android.com/reference/android/webkit/WebViewClient).

## 8. Promptfoo

Promptfoo 0.128.0 was available and its version checked. No model call, LLM prompt, agent runtime, retrieval system or AI-backed endpoint was identified in the app. No evaluation configuration or cases were created. No Promptfoo test was run or counted as passing. External services beyond the client repository were not independently audited.

## 9. Code changes

This inventory is relative to the saved working tree, including the local changes that existed before the audit. All paths below are relative to the repository. No package ID, signing key, API level, release version or branding was changed during the audit.

### Product code

Under `app/src/main/java/app/pwhs/universalinstaller/`

| File | Change |
|---|---|
| MainActivity.kt | Guard newer intent flags and picker extras. Limit legacy uninstall requests to system handlers. |
| presentation/product/ProductFiles.kt | Preserve the mobile list position and reduce scroll-driven composition work. |
| presentation/product/ProductInstallFlow.kt | Handle inaccurate ellipsis reporting on older text engines. |
| presentation/product/ProductPackagePicker.kt | Use a compatible mobile editor on older releases and handle TV keyboard Back correctly. |
| presentation/product/ProductRatingDialog.kt | Wait for the TV dialog to gain window focus. |
| presentation/product/ProductScreen.kt | Retain Library list state across screen transitions. |
| presentation/product/ProductTerms.kt | Add legacy WebView navigation and load error handling for both legal pages. |
| presentation/product/ProductTv.kt | Correct TV Back handling and observe changes to list position without recomposing on every pixel. |
| state/DeviceAppsIndex.kt | Retain a compact content digest for index write deduplication. |
| transfer/LocalDiscovery.kt | Encode a full certificate fingerprint within the DNS label limit and reject conflicting metadata. |
| transfer/ReceivedFiles.kt | Keep completed legacy transfers, clean interrupted staging, bound the recent URI index and use the stable provider context. |

### Regression tests and tooling

Under `app/src/androidTest/java/app/pwhs/universalinstaller/`

| File | Purpose |
|---|---|
| DeviceCapture.kt | Capture older dialog and root views where standard UI capture is unavailable. |
| InstallAccess.kt | Read the appropriate installation setting across the supported API range without modifying it. |
| LegacyNavigationTest.kt | Exercise old WebView callbacks. |
| ProductFlowTest.kt | Check current navigation, layout and installation outcomes. |
| ProductHomeTest.kt | Check Home interaction feedback and the correct installation permission. |
| ProductLibraryTest.kt | Exercise scroll restoration, query changes, touch feedback and access preconditions. |
| ProductTvTest.kt | Verify remote focus, keyboard behavior and actual displayed spinner frames. |
| ReceivedFilesTest.kt | Exercise two same-name deliveries and an interrupted third write. |
| TransferTlsTest.kt | Verify discovery, consent, receipt bytes and optional large-file stress. |
| state/ProductStartupTest.kt | Stream large comparisons, handle asynchronous startup and read install access compatibly. |

Additional changes

- `app/src/test/java/app/pwhs/universalinstaller/transfer/TransferProtocolTest.kt` checks the legacy discovery label length, Unicode names, invalid encodings, conflicting pins and existing TXT-only peers.
- `scripts/check-product-manifest.py` implements bounded XML input. `scripts/test_product_manifest.py` exercises UTF-8, invalid declarations, malformed data and both sides of the size boundary.
- `scripts/semgrep-android.yml` preserves the supplemental review rules. They identify review candidates and do not replace data-flow analysis.
- `docs/INSTALLER_AUDIT_BASELINE.md`, `docs/INSTALLER_AUDIT.md` and `docs/IMPLEMENTATION_STATUS.md` record the baseline, decisions, results and reproduction commands.

## 10. Build and release status

Mobile and TV share the application ID `com.pureapps.xapkinstaller`, version 1.3.6, build 136, minimum API 22, target API 36 and compile API 37. The source namespace is `app.pwhs.universalinstaller`. AAPT confirmed both the package metadata and Leanback entry point. There is no separate TV release binary.

| Verification | Mobile | TV |
|---|---|---|
| Debug app and instrumentation | Compiled and exercised on mobile profiles | Same binaries exercised through TV and D-pad paths |
| Optimized QA | Ran on phones, including native install on Android 11 | Ran on TV profiles, including native install on Android 14 |
| Unit and tooling | Shared 54 app and 32 core JVM tests, no skips or failures. Three Python tests passed. | Same tests shared, counted once |
| Lint | 0 errors, 60 app warnings and 1 core warning | Shared lint results |
| Package checks | Four merged allowlists passed. QA test signature verified with v1 and v2. | Same artifacts and results |
| Production release | Normal validation failed | Same gate failed |

The local compiler-only check explicitly excluded `validateReleaseConfiguration` to examine unsigned direct and release APKs, the unsigned bundle and release lint. Those tasks succeeded. The normal gate was left intact. No production signing, distribution, git push, Play submission or website change took place. A QA signature is only for testing.

## 11. Outstanding issues and acceptance work

1. **Distribution and identity, PA04 and PA11.** Reconcile the signed binary with the public feed. Supply verified publisher, monitored support email, public HTTPS corresponding-source URL and owner-controlled signing configuration outside Git. Run the normal release pipeline with the gate enabled. Verify certificate continuity, APK alignment, AAB, Play-generated splits, direct upgrades and the signed production update path. The QA TV Settings screen did not expose Check for updates. Feed and dialog tests do not prove the production button end to end.
2. **Performance, PA06, PA17 and PA18.** Jank is high in virtualized samples. Reproduce on a low-end physical device before attributing it to specific app code. Pre-Android 7 animated vectors depend on the main thread. A deliberate main-thread stall still freezes the animation there. Trace real package preparation separately from the OS prompt. No sustained thermal, CPU, leak or battery qualification was performed.
3. **Layouts and navigation, PA09.** Recheck the historical wide-screen failures on tablets, landscape phones and foldables with assertions designed for simultaneous list and detail panes. A full phone-width rerun and targeted wide checks cannot certify all of those interactions. Recheck remote repeat, overscan and accessibility on real TV hardware.
4. **Storage and network, PA01 and PA08.** Validate real phone-to-TV transfer on trusted and isolated Wi-Fi, older NSD implementations, network changes, sleep, forced process termination, abrupt reboot and near-full storage. An interrupted writer and digest mismatch are covered. Actual router disconnect and power loss during publication remain unverified. The recent index is bounded, while user files remain until removed. Older private receipts outside that index need a retention and management decision. No resumable web download, pagination or standalone download notification feature exists here.
5. **Coverage and compliance.** Test Fire OS 5 and later, older OEM TV settings, real 32-bit ARM hardware, all store launches and actual sharing recipients. Review broad storage, installation declarations, opt-in telemetry, privacy language and hosting with the owner. The analytics server, Play Console, app-store accounts and private backend were not audited. No mobile-only catalogue exists to separate. A local APK being visible does not establish remote-control compatibility.
6. **Maintenance.** Review unused-resource warnings, modifier conventions, deprecations, redundant expressions, SDK tooling mismatch and library update notices. Current pins include Activity 1.10.1, Lifecycle 2.9.4, Compose BOM 2025.10.01 and Ackpine 0.25.4. Older API compatibility needs a regression run before upgrading. No evidence established that a dependency is abandoned. No unused production permission was demonstrated safe to remove without changing a feature.

## 12. Release recommendation

**Not ready for production.** Keep this candidate in internal testing. Correct the release metadata and hosting, run the owner-controlled signed build, close the outstanding adaptive-layout and performance checks and complete a physical phone-to-TV transfer and installation cycle. Reassess after those results are available.
