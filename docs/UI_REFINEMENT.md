# PureApps Installer visual refinement

**30 November 2026 · Internal candidate 1.1.1-qa (3)**

Welcome now leads with the supplied PureApps mark, an edge-to-edge folder photograph on phones, and one file-selection button beneath the explanation. Home turns that same folder into the file chooser. Review groups the app name, filename and package metadata together. Installation results give the outcome, its meaning and the next action their own space.

![Screens captured in the 1.1.1 phone journey](polish/phone.png)

## What changed in the running app

| Surface | Observed design issue in 1.1.0 | Refinement |
| --- | --- | --- |
| Welcome | The photograph, two stacked actions and logo all occupied the same narrow column. | The phone uses a full-width cover. **Go to home** sits in the header. On a tablet, image and copy share one spread. At very large text or short window heights the secondary action follows the primary and the photo gives way to content. |
| Home | The package glyph in the chooser repeated the glyph on every recent file. Format and filename were hard to tell apart at a glance. | A forest-green photographic chooser marks the main action. Recent rows use document silhouettes labeled APK, XAPK, APKS or APKM and a quieter line for size and date. At large text, the chooser simplifies and the format appears alongside the metadata. |
| Review and waiting | The app identity and its glyph sat on opposite ends of a row. Status pages occupied the top of otherwise empty screens. | The glyph, name, source filename and version form one group. Waiting and results use centered, height-aware layouts that scroll when the available height is short. Android continues to own the final decision. |
| Installed, partial, canceled and failed results | Different outcomes shared a layout that resembled another review form. | A larger outcome heading and circular status symbol establish what happened first. The actual filename stays below the identity. Recovery, consent and secondary actions retain their existing meanings. |
| Files and history | Repeated horizontal rules competed with filenames. Dates, app identity and outcome were hard to scan together. | Folded document marks identify file type, and the selected tablet row adds a check. History groups records under a local date with outcome symbols and individual times. Larger text moves the time below the status. |
| Settings and Help | Short navigation and expandable questions used visually similar rows with many dividers. | Appearance, navigation and About now have visible group boundaries. The active theme uses the primary color and a check. Expanded help answers have a leading accent and remain available offline. |

![Same Android phone size and synthetic file before and after refinement](polish/before-after.png)

## Screenshot review and corrections

The first rendered pass showed the folder photograph sitting comfortably inside its crop and short results gaining balance. The pale file chooser had too little visual weight beside the Home heading. The next pass gave the action a forest-green field and increased small metadata to 13 sp. Rechecking the populated phone and tablet views confirmed that filenames and format labels remained legible alongside the stronger chooser.

The Arabic tablet pass revealed one remaining imbalance. The two-word Home title wrapped while most of its column sat empty. Letting the heading use the full column reduced its measured height from 242 to 150 pixels and kept the phrase together. The secondary action and photograph stayed in their mirrored positions.

![Same Arabic tablet before and after the title width fix](polish/arabic-heading.png)

On a 320 dp phone with 140% text, the standard Welcome header left the final letter of PureApps on a separate line. The compact layout now takes both the available width and the font scale into account. It keeps the wordmark together and places the two actions on separate rows.

![Welcome at 320 dp wide and 140% text, before and after moving the secondary action](polish/compact-welcome.png)

The final tablet comparison switched between two files. The checked row, filename, size, and detail pane changed together. On the phone, the native prompt offered **Install**; on the tablet Android offered **Update**. The in-app **Continue in Android** wording matched both outcomes.

![Tablet Welcome, Home, and the Files detail pane before and after changing selection](polish/tablet.png)

![Settings, Help, Files, History, a partial install and the permission dialog in light and enlarged dark configurations](polish/library-and-accessibility.png)

## Verification and scope

- The final minified QA APK is `fc1b21de2e7d633cfe66948dc6c1f696a3a2e478f5c7391014b6e047e4b61975`. All five [phone](../release/store-listing/screenshots/phone/README.md) and five [tablet](../release/store-listing/screenshots/tablet/README.md) listing screenshots are native Android 16 captures from that APK. Their RGB pixels match the originals.
- The Android 11 library and secondary 200% captures in this report used the preceding candidate `887a7ae9…`. The following edits gave the Home and Welcome headings the width of their column and adapted the wordmark header to narrower widths at enlarged font sizes. Arabic was rendered on the final universal APK.
- Android 11 was exercised with a library and installation history populated on the previous build. Files, appearance, FAQ, history, search and selection were inspected after upgrading. At 320 dp and 200% text, three file rows were visible, and date, time and outcome reflowed. Tablet selection survived the return from Review.
- The Android 16 phone completed native split installation and opened the synthetic fixture. The preceding 887a7ae9 candidate exercised an XAPK with extra data through consent and partial success. At 200% in dark mode, Tab and Enter activated both permission dialog actions independently. On Android 7 the bundle-generated APKs launched, the user-confirmed fixture update succeeded, and the installed app opened.
- The project produced Debug and minified QA APKs plus the signed internal QA bundle. All 17 JVM tests passed. The final Debug instrumentation suite passed all 15 cases on Android 7 and all 15 on Android 16. Lint reported zero errors, with 32 warnings per app variant and three in core. Artifact signing, manifest permissions and components, bundle splits and alignment are covered in the [delivery handoff](../release/polish-1.1.1/README.md). Logs and matching UI hierarchies are under `build/evidence/polish/`.
- These observations are from AOSP emulators and synthetic files. Physical OEM devices, spoken TalkBack output, Switch Access, fluent Arabic review and participant usability remain open. Public signing and Play submission are owner-controlled. The [earlier design audit](DESIGN_AUDIT.md) and [redesign review](REDESIGN_REVIEW.md) document the previous builds.

