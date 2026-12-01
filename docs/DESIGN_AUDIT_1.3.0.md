# PureApps Installer · Product design audit

**30 November 2026 · 1.3.0-qa (5) · Android phone and tablet**

The [1.4.0 redesign review](REFINED_EXPERIENCE.md) follows each finding through implementation and verification.

A user with one download should be able to pick it, recognize it and decide whether Android may install it. The last part works well. In this audit, Android asked for confirmation, **Open app** launched the installed fixture, and an installation missing extra data produced a distinctly different receipt. The greatest friction comes earlier. The most prominent choice requests a folder, comparing two packages loses your place, and enlarging text can make two different files look identical.

**Design recommendation.** Keep the PureApps wordmark, white surfaces, restrained green, native typography and plainly labeled outcomes. Spend the next design pass on file identity, navigation and recovery. Those changes would make a greater difference to this installer than another change of palette or welcome artwork.

## What was reviewed

Four emulator runs used the released QA APK. Each installed binary matched SHA-256 `c6cdea8b287ca1b1de382d28ecc9739dd35ecf5ec3e6070f6da9b50b78eba940`. The report draws on 97 fresh screenshot and UI hierarchy pairs, including normal, error and recovery states. The 31 Kotlin and values XML files under `app/src/main` matched the release source archive. The findings describe observed behavior, except where a recommendation or test gap is explicitly identified.

| Step | Task and conditions | Assessment |
| --- | --- | --- |
| 1 | First launch, direct entry, empty and populated Home | The primary action is easy to see. Going through Home repeats the first decision. |
| 2 | Pick one document or authorize a folder on Android | Both routes work. The visual order sends a single-download user toward a restricted folder. |
| 3 | Browse, filter, compare and revisit files | Legible rows at ordinary sizes. Search, Back and similar names break continuity. |
| 4 | Review identity and technical details, grant install access and return | File facts and expandable details are well ordered. The permission detour can return with the app identity offscreen. |
| 5 | Confirm, cancel, install, update and launch | The native confirmation is clear. Full success, cancellation and missing extra data have distinct outcomes. |
| 6 | Recover from a damaged package, signing mismatch, lost access or an Android block | Several result screens offer excellent recovery. The shortcut from a failed share and the later History record can lose essential context. |
| 7 | Reopen, sort, share, export and remove files, then inspect and clear History | Core library actions worked. Duplicate records and a legacy post-export layout defect need attention. |
| 8 | Settings, appearance, help, credits and license reading | Scannable groups and readable license text. Legacy permission help and QA trust destinations need attention. |
| 9 | Tablet landscape, 320 dp at 200% text, dark mode, Arabic and hardware Tab | RTL mirroring and sequential keyboard navigation worked in the sampled screens. Filename visibility, search feedback, focus contrast and destination access degraded. |

## Fix first

### 1. Make picking one downloaded file the obvious first choice · High

**Choose file** opens **Choose package**. The largest mint panel says **Choose a folder**. **Browse device**, the route for a single file, looks secondary. On Android 16, an APK was visible in Downloads while **Use this folder** was disabled. Inside an eligible subfolder, Android requested access to current and future contents before PureApps could present the individual files. Both are reasonable Android behaviors. The app’s hierarchy makes people encounter them before they need to.

Give the first panel the title **Pick a file** and the supporting line “Choose a downloaded app file from your device or cloud storage.” Keep **Browse a folder** prominent for people comparing several packages. Explain that Android will ask for folder access at that choice. Keep recent files directly selectable. **Acceptance:** On the first visit to the chooser, the most prominent, explicitly labeled single-file action must open Android’s document picker. Use it to install an APK sitting directly in Downloads without creating or granting a folder. Then choose a folder deliberately and verify the existing in-app browser still opens.

![Welcome, emphasized folder route, disabled Downloads folder selection, and Android’s folder access dialog](design-audit-1.3/entry.jpg)

### 2. Preserve the distinctions between similar filenames at large text · High

At 320 dp and 200% text, two 12.69 kB APKs differed at the end of their filenames, **channel Alpha.apk** and **channel Bravo.apk**. Both rows displayed the same four-line prefix ending in “with English release…” and the same size and format. The complete strings were present in the Android accessibility hierarchy. A sighted user could not identify the correct row from the list. On the tablet, middle truncation kept both endings visible.

Reserve room for the distinguishing end of the stem and extension when wrapping. Offer an accessible full-name preview when a filename still cannot be distinguished. Reuse the treatment in Files and Review where appropriate. **Acceptance:** At 320 dp and 200%, identify either of the two files before opening Review, by touch or keyboard. Repeat with a mixed Arabic/Latin filename.

### 3. Keep search results visible while typing · High

With the same compact settings, typing **Archive** matched two files. The title, folder heading, field and Android keyboard consumed the viewport. Neither a result nor a count appeared above the keyboard. Dismissing it revealed the matches. At normal phone size an unmatched query did show a message above the keyboard.

While editing, collapse the redundant title or folder header and keep the field with its results. Expose the matching count or the empty message to assistive services when the query settles. **Acceptance:** With the keyboard open at 320 dp and 200%, a user can act on a visible match or read the empty state. Clearing the query and leaving search restore the folder context.

![Large-text screenshots showing the two ambiguous filenames and search with the keyboard open and closed](design-audit-1.3/large-text.jpg)

### 4. Return from Review to the exact comparison the user was making · High

On Android 16, **XAPK** filtered a five-file folder down to two. Opening one and pressing Android Back returned to Home. **Choose file** reopened the folder with all five rows and an empty search field. The other candidate was only one tap away before Review.

Remember the calling screen, folder, query, scroll and selected row for this browsing session. System Back and the app-bar arrow should both restore that position. **Done** after an installation can still finish the task. Keep folder access temporary and handle an expired grant explicitly. **Acceptance:** Open the second result from a scrolled, filtered list, inspect it and go back. The same two rows and the last-read position return. Also verify entry from Files and an external file manager.

![A filtered folder, package review, Home after Back, and reopened folder without its filter](design-audit-1.3/compare.jpg)

## Library and recovery

| Priority | Finding and consequence | Recommended change and acceptance check |
| --- | --- | --- |
| **5 · High on Android 7** | After saving **Notes.apks** through Android’s document dialog with its keyboard open, Files kept roughly 775 px of blank space below its tabs on a 1080 × 1920 screen. Only one of three file rows remained visible. A second capture showed the same layout with Android reporting its keyboard hidden. Switching Home → Files restored the screen. A second export directly to the remembered Download location returned normally, so this was intermittent. The source, fixture and exported copy had identical hashes. | Investigate how keyboard insets are cleared on return from the system activity. Reproduce Save and Cancel with the keyboard open and closed on API 24 and a current device. The tabs should return to the system navigation edge immediately and the banner and list should share the full viewport. |
| **6 · Medium** | Opening the very same **Pocket Notes.apk** first through the folder and then through the single-document route produced two Files rows with the same filename, date, size and actions label. The two rows are impossible to tell apart. | Reconcile the provider authority and document identity when equivalence can be established. Retain the valid individual-file grant and existing history associations. For legitimately different same-named files, display a distinguishing source when available. Test the same file by two routes, then two different files with identical names and sizes. |
| **7 · Medium** | Exact **APK** returned only the APK in the chooser. In Files it also returned reviewed XAPK and APKS files. Files uses an outlined search box with an inner Back arrow below the toolbar Back button. The chooser uses a rounded field with a search icon. | Apply one rule and one field treatment. Use exact matches for supported extensions and substring matches for ordinary names. Keep Clear and a distinct exit from search. Run the same terms, including `.apk`, in folder, recent and Files searches. |
| **8 · Medium** | A share arriving without read access correctly showed **Couldn’t access the shared file**. **Choose file** then reopened the cached 100-file listing in our API 30 session. The requested file was one of the five omitted from that listing. The user had been told to choose the file directly. A known expired recent shortcut, by comparison, did open Android’s single-document picker. | Route this recovery action directly to the single-file picker. A safe cancelled attempt should return to the explanation. Test with an unrelated previously authorized folder and with no folder selected. Keep the grant check and re-review the replacement. |
| **9 · Medium** | On Android 7 the result correctly said **Android blocked the installation** and offered **Open security settings**. In History the same attempt became **Installation didn’t finish** with **Try again**. The user lost the explanation at the point of returning later. | Carry the recorded reason and its safe recovery into History, inline or through a brief detail view. A blocked attempt should still identify the setting. Older records with an unknown cause should keep neutral wording. |
| **10 · Low** | A folder with 105 synthetic APKs listed 100. PureApps warned that it had listed only part of the folder, yet searching for the known-present **Package-000** also reported **No matching files**. The Android fallback showed the exact file in that folder. | Scope the empty message to the available results, for example “No match in the files shown.” Keep **Browse device** beside it and retain the existing limits. Test a real omitted filename and a genuinely empty folder separately. |
| **11 · Low** | **Share original** opened Android’s chooser and listed PureApps Installer (QA) itself as a destination. On this test image a separate Dev build also accepted the file. Choosing the initiating app would take the user back toward review. | Exclude the initiating activity from the outbound chooser. Verify another installed receiver remains available and cancels cleanly. The audit opened the chooser and canceled without sending a file. |

![Files and folder searches for APK, then the same document selected through Android and duplicated in Files](design-audit-1.3/search-and-library.jpg)

![Files before export, Android Save, Files after export with the blank lower area, and Android Share targets](design-audit-1.3/export.jpg)

<details>
<summary>See folder limits, incoming shares and History recovery</summary>

![Empty folder, bounded folder, missing search match, and the omitted file in Android’s picker](design-audit-1.3/folder-limits.jpg)

![Incoming share without access and the previously selected folder that omitted the requested file](design-audit-1.3/share-recovery.jpg)

![A known Android block loses its cause in History, followed by the scoped clear confirmation and empty state](design-audit-1.3/history.jpg)

</details>

## Decision screens, aesthetics and accessibility

**12 · Medium · Reduce one first-install handoff and restore identity on return.** Review already explains the permission. **Allow installs from PureApps** opens a second PureApps explanation, then **Open Android settings** opens the native switch. After expanding and scrolling Technical details before this detour, returning left the continuation button visible but the app name above the viewport. Put the precise switch-and-return instructions on Review with **Open Android settings**. On return, show the app name, filename and next action together. Keep Android’s install confirmation as a separate decision. Show a short provider or folder label when reliably available. The package supplies the displayed app name and certificate, so a “verified publisher” badge would misrepresent the evidence. Test denial, return without change and grant after scrolling.

![Review, second app-authored explanation, Android source settings, and scrolled review after return](design-audit-1.3/permission.jpg)

**13 · Medium · Keep destinations discoverable across screen sizes.** The normal phone exposes Home, Files and History. The empty landscape tablet and 200% Home expose **Choose file** and **Settings**. Files and History are then found inside Settings. On the 2560 px tablet, Home starts around x=500 and the chooser content around x=860. The quiet, centered treatment reads well on an individual screen, but the back control and content shift substantially between them. Give browsing screens a stable navigation anchor. A compact rail on wide screens or labeled, wrapping destination links on compact large-text Home would use existing routes. Keep Review narrow enough to read. Test all destinations with an empty library with touch and keyboard.

![Same landscape tablet. Home uses a wide frame and Choose package moves navigation into a narrower centered column](design-audit-1.3/tablet.jpg)

**14 · Medium · Make keyboard focus unmistakable.** Hardware Tab moved through Back, Choose a folder and Browse device in order. On the dark compact chooser the only visible change was a subtle fill. A pixel inside the folder panel changed from `#1B3A2B` to `#2C4C3D` (1.31:1). The single-file row changed from `#101114` to `#27282B` (1.28:1). Add a distinct focus outline with a target of at least 3:1 against the adjacent surface. Test arrows, sheets, rows and buttons in both themes using an external keyboard. On the light phone, also strengthen the selected navigation tab’s silhouette. Its pale pill is `#EEEEEE` on white (1.16:1), though active and inactive label colors also differ.

![Arabic layout, large-text Home and Settings, and dark keyboard focus on the folder choice](design-audit-1.3/adaptation.jpg)

**15 · Low · Give Welcome and Home distinct jobs.** **Go to home** leads from “App installer” to “Install an app,” with the same four-format eyebrow, similar body text and the same green action. The photo and small wordmark already distinguish first launch. Keep **Choose file** primary. Make the four-format line secondary to the plain-language task, and use a quiet secondary link such as **Explore the app** only if it leads to useful destinations. Returning Home should give reviewed files precedence as soon as there are any. Test that a first-time user starts a file in one deliberate action from Welcome and a returning user can reopen a recent file without entering the picker.

**16 · Low · Make help answer the installed Android version.** The API 24 Help answer starts with the Android 8+ flow and ends by saying that older versions manage the setting device-wide. The native error result on that same device offered a concrete route to Security. Show the applicable branch first and use labels that allow for manufacturer variation. Keep the eight short disclosure topics, the visible theme selection and the readable local license texts. The QA About section offered licenses and pureapps.com. Privacy, support and corresponding-source links are build-configured. Their public destinations still need review on the configured release candidate.

![Settings, legacy permission help, license index and active sort checkmark](design-audit-1.3/secondary.jpg)

## What to retain

- **A quiet installation receipt.** The device made the final install or update decision, and the successful receipt offered **Open app** and **Done**. The canceled receipt offered **Review again**. With required expansion data omitted, the unchecked consent, amber warning and qualified result made the consequence visible before and after the decision.
- **File-specific recovery.** Damaged files displayed their names, an explanation and a replacement-file action. A signing conflict directed the user back to the original source. Keep diagnostic strings and fingerprints under disclosure.
- **Readable brand colors and practical controls.** In the light phone captures, white on the green action measured 4.73:1, supporting text on white 7.46:1, and dark green text on the mint source panel 7.05:1. The measured Home Settings target was 48 × 48 dp. Preserve these pairings and target sizes when adjusting hierarchy. Localized RTL navigation mirrored, and mixed Latin filenames and metadata remained present in the sampled Arabic screens. These are measurements of particular states. [Android accessibility guidance](https://developer.android.com/guide/topics/ui/accessibility/apps) · [Contrast measurement reference](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html)

![Android confirmation, installed receipt, unchecked expansion-data consent, and qualified completion](design-audit-1.3/outcomes.jpg)

![Damaged file, signing conflict, canceled update and history with distinct partial and canceled outcomes](design-audit-1.3/recovery.jpg)

## Recommended execution order

1. **Fix selection and comparison.** Address findings 1–4 together. Use a fresh user with one APK in Downloads, then a returning user choosing between two similar XAPKs. A successful comparison ends with the intended file selected and the alternatives still reachable.
2. **Repair library state and identity.** Fix the legacy export layout, duplicate rows, inconsistent search and lost recovery context (5–11). Verify the exported bytes, durable and temporary grants, retained History references, and the direct-file fallback. Android’s document and tree pickers serve different access scopes. [Android document access guide](https://developer.android.com/training/data-storage/shared/documents-files)
3. **Polish the decision and adaptive screens.** Simplify the permission handoff, keep navigation in reach and strengthen focus, then trim the repeated copy (12–16). Preserve native Android confirmation and explicit consent for partial installations.
4. **Qualify the redesign with people.** On at least one physical OEM phone, have a first-time user install a trusted fixture from Downloads, a large-text user distinguish the two long names, and a TalkBack user recover from a missing grant. Record wrong-route choices, unassisted completion and the exact step needing help. Have a fluent Arabic reader review the same tasks. These are proposed acceptance sessions.

## Evidence and limits

These are heuristic findings from repeatable tasks with synthetic packages. They establish neither user failure rates nor a release certification. Coverage included Android 7 (API 24), Android 11 (API 30) and Android 16 (API 36); normal phone, landscape tablet and compact high-font settings. The embedded panels resize fresh captures. Full-resolution originals, UI hierarchies and runtime receipts are in the [local audit evidence](../build/evidence/design-audit-1.3/). The [reviewed APK](../release/picker-1.3.0/pureapps-installer-qa.apk) and [release checksums](../release/picker-1.3.0/SHA256SUMS) identify the candidate.

Physical touch and screen-reader operation, Switch Access, real hinges and split-screen, third-party cloud providers, human Arabic comprehension and public link destinations were outside the observed runs. Reading and preparation were too brief for an isolated stable capture, even when opening a 101 MB synthetic XAPK. The native confirmation captured the waiting screen behind it. Active and terminal unknown-session states, a timed-out folder provider and the remaining OS failure codes still need dedicated visual checks. This candidate offers an explicitly consented APK-only install when an XAPK requires expansion data. The [state model](../app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductModels.kt), [install UI](../app/src/main/java/app/pwhs/universalinstaller/presentation/product/ProductInstallFlow.kt) and [existing test report](TEST_REPORT.md) provide implementation and historical test context. The [original audit](DESIGN_AUDIT.md) applies to an earlier build.
