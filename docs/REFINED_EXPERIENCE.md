# PureApps Installer · redesign and screenshot review

**30 November 2026 · 1.4.0-qa (6)**

The first decision now fits on one screen. **Choose a file** opens Android’s document picker, including Downloads. **Browse a folder** is a separate, deliberate way to compare packages. On Review, the person sees the app name, filename and available source before deciding whether to continue in Android. These changes address the [1.3.0 audit](DESIGN_AUDIT_1.3.0.md).

![Welcome, the folder browser, package identity and the installation receipt on Android](refined/phone.jpg)

## Visual direction

The PureApps mark and wordmark anchor the top edge. A short headline and a single green primary action give the first screen a clear reading order. The inset archival-folder photograph sits below the choices and yields its space at large text sizes. The library uses neutral file marks, readable filenames and quieter source metadata. Mint identifies the current selection. On Review the source belongs with the app identity. The technical fields stay behind one disclosure.

These are native interpretations of the catalog’s headline, paired actions, search and labeled destinations. The 36 sp welcome headline, 20 dp content gutters, 52 dp minimum primary action and 1080 dp maximum tablet browsing width are product choices. Android controls the file picker, permission settings and final install confirmation. [PureApps](https://pureapps.com/) · [Mobile website and app comparison](SITE_FAMILY_REVIEW.md)

## What changed after looking at the screenshots

| Pass | What the screen showed | Revision |
| --- | --- | --- |
| 1 | On the phone, “Browse a folder” and the folder switcher occupied consecutive header rows. On the tablet, the controls and results occupied a narrow column below a wide toolbar. | Move the phone folder switcher into the toolbar. Use two columns on tablet with folder context on the left and results on the right. |
| 1 | Recent items and the file controls blended together on populated Home. At 320 dp and 200% text, two long recents pushed the main action below the viewport. | Separate recents from file selection at ordinary size. Prioritize selection on enlarged-text Home and shorten the recent heading’s visual footprint. |
| 1 | The missing-data consent competed with an installation permission the user still needed to grant. | Present the Android settings action first. On return, show the unchecked, explicit app-only consent before enabling installation. |
| 2 | Returning from scrolled Review after actually granting permission on Android 11 could keep the identity offscreen, even though the unchanged-permission path worked. | Associate the settings round trip with the reviewed file in saved state. Restore the identity before continuing. |
| 2 | Files controls on the tablet and several secondary keyboard actions used inconsistent alignment or focus treatment. | Align the Files workspace to the shared header. Give file menus, selection, retry and the empty-state action visible focus outlines. |
| 3 | Saving from Android 7 with the filename keyboard open brought that keyboard back into the Files search field. Both mouse and ordinary touch reproduced it. | Use a state-based text field that opens its software keyboard on deliberate interaction. API 24 Save and Cancel returned with the full Files view visible, and a subsequent tap opened Search. |

![Tablet folder context beside results, then library selection and its available actions](refined/tablet.jpg)

On the third pass Android recreated the app process during the permission change. Both the unchanged and granted returns restored Pocket Notes at the same vertical position. The granted state still required separate consent before installing without extra data. Android then produced the appropriate canceled, full or partial receipt.

![Setup, granted return, Android cancellation and partial installation on API 30](refined/decisions.jpg)

## Audit findings and acceptance evidence

| Prior finding | Change and check |
| --- | --- |
| 1 · One file | A single tap on Welcome opens Android DocumentsUI. A signed XAPK reached native confirmation, installed its base and English split, and opened. A standalone APK was also installed directly from Downloads. Folder authorization is its own route. |
| 2 · Similar filenames | The list preserves the distinguishing suffix when width becomes scarce. A long press opens a scrollable, selectable full name. Files also exposes it in the actions menu. The large-text comparison used same-size files ending in Alpha.apk and Bravo.apk. Two more files with mixed Arabic/Latin names retained distinct Alpha.apk and Beta.apk endings in both interface languages. |
| 3 · Search with the keyboard open | Hide surrounding chrome during active text entry. Keep the result count, search field and first match above the keyboard on the compact test configuration. Empty and partial searches have scoped messages. |
| 4 · Returning to a comparison | Review remembers its caller. The captured five-file folder narrowed to two XAPKs. Returning from Review restored that query and both results. Files owns a separate saved search, sort and list position. Folder access remains session scoped. |
| 5 · System export return | Apply keyboard space only to a focused in-app search and request fresh system insets on legacy window-focus return. The device report distinguishes successful returns from the intermittent defect observed in 1.3. |
| 6 · File identity | Reconcile the known-equivalent folder and single-document URIs supplied by a registered documents provider. Preserve a known individual grant and remap stored history references. On Android 16 two byte-identical Pocket Notes.apk files in different folders remained two rows with their respective directories. Selecting the second file through Android after selecting it in the folder kept the count at two. |
| 7 · Consistent search | Files and folder browsing share the same field and matching rule. APK and .apk are exact format searches. Ordinary name searches remain case-insensitive. Regression tests exercise the same term on both surfaces. |
| 8 · Lost read access | Choose a file on the failed-share screen opens Android’s single-document chooser. Canceling leaves the explanation available. On Android 11 this recovered Package-000.apk from a previously authorized 105-file folder. |
| 9 · History recovery | Preserve the failure reason with new history entries and offer its applicable recovery. An Android 7 unknown-sources block can lead back to system security settings. Older entries with an unknown cause keep a neutral explanation. |
| 10 · Bounded folder | An unmatched query in a partial listing says “No match in the files shown.” The Android 11 run located an omitted file through that action. An empty folder showed a separate explanation. |
| 11 · Share destinations | Exclude the initiating PureApps Installer activity from Android’s chooser. The legacy-device check exercised the chooser with a separate local receiver. |
| 12 · First install access | Review names the permission, links directly to Android settings and restores package identity on return. Android always owns the subsequent install decision. A source label describes storage provenance. It makes no claim about the publisher. |
| 13 · Adaptive destinations | Labeled Home, Files and History are reachable on ordinary and enlarged-text phones, and in the wide tablet header. Review and installation keep the decision area clear. |
| 14 · Focus and selection | Keyboard focus has a distinct outline. The active destination uses label weight, color and an indicator. The file detail pane uses a checkmark as well as tint. On the dark compact empty-files button, a Tab key produced a #073822 focus border against a #77C996 focused fill, measured at 6.62:1 on that screenshot. |
| 15 · First and returning use | Welcome explains the task once and goes directly to the source. A returning user can open a recent file immediately. Enlarged-text Home prioritizes file selection to keep that route visible. |
| 16 · Relevant help | Permission help follows the installed Android version. The legacy branch describes the device-wide Security setting. Android 8 and newer use the per-source instructions. Privacy, support and source destinations depend on the owner’s release configuration. |

![Compact dark search with the keyboard open, visible distinguishing filename endings, selectable full name and Arabic layout](refined/adaptive.jpg)

![Android 7 export returning with an unwanted keyboard, the corrected full Files screen after Save and working deliberate search](refined/legacy.jpg)

A preserved Android 7 test installation also exposed an upgrade failure. The engine tried to decode an old, completed failed session during startup. The repair kept the local journal and engine records, recovered History and allowed a new native-confirmed install. The [architecture notes](ARCHITECTURE.md) describe the narrow compatibility handling.

## Independent visual review

A separate reviewer inspected the fourth-pass phone and tablet images for Welcome, populated Home, Files, the folder browser, Review and full success. They also examined the compact mixed-script list and the canceled and partial receipts. They found no additional visual blocker in those frames. The most useful next usability observation is whether a first-time user understands the extra-data warning and can deliberately select the intended file in a long mixed-script list.

## Evidence and remaining qualification

The [test report](TEST_REPORT.md) identifies the tested binaries, operating systems and open release gates. The [original screenshots for the store](../release/store-listing/screenshots/) preserve full-resolution RGB pixels. Resized panels in this report are for comparison. [Raw local emulator captures and hierarchies](../build/evidence/refined/)

The compact panels and extended recovery scenarios are from the third build in this iteration. Later builds exercised keyboard focus on export return and upgrades with an existing failed install. The release phone and tablet listing galleries identify their own installed binary by hash.

The review covers synthetic fixtures and emulator interaction. Physical OEM behavior, human TalkBack and switch use, fluent Arabic comprehension, real cloud providers, foldable hardware, a 16 KB runtime and first-time user sessions require further qualification. Rechecking a layout on an emulator also cannot establish the frequency of an intermittent issue across other devices.
