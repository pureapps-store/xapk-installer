# Google Play listing package

The copy and artwork are prepared for owner approval. Confirm each listing claim against a corresponding device test on the final signed build before upload, including local-file review offline, split formats shown in the listing, and app-only outcomes for packages with extra data.

| Asset | File | Observed properties |
| --- | --- | --- |
| English copy | [metadata.en.md](metadata.en.md) | Title, short description, category, and full description |
| Play icon | [play-icon.png](graphics/play-icon.png) | 512 × 512, 32-bit sRGB RGBA PNG, PureApps brand mark |
| Feature graphic | [feature-graphic.png](graphics/feature-graphic.png) | 1024 × 500, 24-bit sRGB RGB PNG, editable [SVG artwork](graphics/feature-graphic.svg) |
| Privacy policy draft | [privacy-policy-draft.md](privacy-policy-draft.md) | Owner review and hosted public URL pending |
| Console worksheet | [play-console-worksheet.md](play-console-worksheet.md) | Owner inputs, submission checks, and reviewer instructions |

| Graphic | Suggested alt text |
| --- | --- |
| Play icon | Charcoal PureApps mark with a green corner on a light gray square. |
| Feature graphic | “Review before you install.” beside a green folder holding a cream document with a four-square app symbol. |

The Play icon uses the original PureApps Portal mark supplied for release on the light gray launcher tile. Android Studio’s [store icon](../../app/src/main/ic_launcher-playstore.png) is the same PNG. The feature graphic pairs the approved wordmark and headline with the [Welcome illustration](../../app/src/main/res/drawable-nodpi/welcome_folder.webp). The editable SVG embeds a lossless transparent PNG of the illustration.

## App captures

The listing includes eight phone and eight tablet PNGs made with the app and a signed synthetic Pocket Notes fixture. The build hashes, device profiles, exact dimensions and capture treatment are in the [phone](screenshots/phone/README.md) and [tablet](screenshots/tablet/README.md) provenance.

| Screenshot | Alt text |
| --- | --- |
| Help | Three install steps and an offline FAQ with one answer open at a time. |
| Welcome | Pick one file directly or authorize a folder to compare packages. |
| Home | Choose a file to install, or reopen a recently selected app file. |
| Review | Review Pocket Notes package details, file size, and installation options. |
| Android confirmation | Android asks whether to install Pocket Notes. |
| Result | Pocket Notes is installed and can be opened. |
| Files | View selected package files, with search and sort. |
| Folder | Search supported package files in the selected folder and tap a row for review. |

Phone screenshots should use 9:16 or 16:9 where possible. Upload two to eight within the phone asset bounds. Prepare at least four large-screen captures in the supported aspect ratios and dimensions. Use actual tablet layouts where the product adapts. Android’s own dialog is useful installation context alongside in-app screens. [Play preview asset requirements](https://support.google.com/googleplay/android-developer/answer/9866151)

Policy and asset requirements reviewed November 30, 2026. Recheck before upload. Apps and updates for phones and tablets currently require target API 36 or higher. [Target API level requirements](https://developer.android.com/google/play/requirements/target-sdk)
