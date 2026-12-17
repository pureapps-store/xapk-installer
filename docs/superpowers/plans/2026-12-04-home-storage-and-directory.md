# Home storage overview and directory browser

## Home

- Put **Browse apps** and **Browse directory** first. Keep **Choose a file**, recent files, Rate, Settings, and bottom navigation available.
- Show a **Storage overview** with the count and package-file size of visible installed user apps, plus the largest visible installed app when its size is known. Package sizes cover the app's base and split files. App data and cache are outside that measurement.
- Show installer file count and total size from the existing shared-storage scan. Display an access or loading state until the corresponding figures are available. Use the existing Apps inventory and installed-app scan. Home never changes the Apps filter or starts a second scan.

## Directory browser

- Reuse the folder screen, action handling, and package review. On builds with shared-storage access, show storage locations and allow navigation through readable folders in the app. Offer the existing Android Files access setting when permission is needed.
- On other builds, use Android's folder grant once per selected root, then keep folder navigation inside PureApps Installer. Show child directories and supported installer files. Android Back goes to the parent folder and then Home. Returning from package review reopens the current directory.
- Read only one directory at a time. Validate local paths against shared storage roots, exclude restricted system and app-private directories, and validate document-provider entries against the granted tree. Open installer content only when a user selects it. Installation still uses Android confirmation.

## Implementation and verification

- [x] Add storage model, scan updates, and Home overview in Product ViewModel, Product Home, and localized resources.
- [x] Extend the existing picker session and folder view for storage roots, subfolder navigation, and Back. Reuse package inspection for file selection.
- [x] Verify Home shortcuts, summary states, nested directory and review navigation, Debug build, lint, and packaged Android manifest. Use disposable packages on the Android emulator.
