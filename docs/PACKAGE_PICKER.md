# PureApps Installer package picker

This report records the 1.3.0 interaction. See the [current experience review](REFINED_EXPERIENCE.md) for direct document selection, folder comparison and the updated screens.

**PureApps Installer 1.3.0-qa (5)** brings file selection into the app. Choose a folder to browse packages in one place, tap a previously reviewed file, or use Browse device for a single local or provider-hosted document. APK, XAPK, APKS and APKM share the same review and Android confirmation flow.

![PureApps Installer package sources, folder contents and filtered results on an Android phone](picker/phone.png)

## What changed

The initial design placed folder access and single-file access in adjacent buttons above an empty recent list. In the revised design, a mint folder panel explains what opens inside PureApps Installer. A quieter row explains single-file access. Within an authorized folder, the heading uses its real name, a refresh action reloads changes and a rounded search field filters the visible packages. Rows show the original filename, format and size when available. Exact format searches such as “APK” exclude XAPK. Folder files are sorted using the device locale. Recent files keep selection order.

Back from a folder returns to package sources. Back from sources returns to the calling screen. While the activity is alive, selecting another package can reuse the last folder. The app does not store the folder grant across restarts. A recent file whose access expired can be reselected. Android presents its own UI to grant access to a new folder or a single document, and separately asks for confirmation before installation.

![Native package picker and folder browser on a landscape tablet](picker/tablet.png)

## Open-source component choice

The native interface reuses AndroidX Compose Material 3 surfaces, accessible controls, field focus, lists and the app's existing marked file rows. Android's Storage Access Framework supplies document provider support. FileKit provides a useful multiplatform wrapper around Android's system picker. Its extension-to-MIME mapping can omit unknown extensions when other extensions resolve. AndroidFilePicker provides a customizable local browser, and its maintainer documents the limits of raw file access under scoped storage. For this Android-only app we kept the existing AndroidX dependencies, accepted provider-specific MIME labels and visually customized the actual package browser. [AndroidX Material 3](https://developer.android.com/develop/ui/compose/components) · [FileKit](https://github.com/vinceglb/FileKit) · [FileKit’s Android implementation](https://github.com/vinceglb/FileKit/blob/b1f3c7f0d8986c4bc77a96140ea3e14863e22fa9/filekit-dialogs/src/androidMain/kotlin/io/github/vinceglb/filekit/dialogs/FileKitAndroidDialogsInternal.kt) · [AndroidFilePicker maintainer discussion](https://github.com/rosuH/AndroidFilePicker/issues/146)

## Storage and compatibility

The folder reader queries immediate children's metadata. It does not descend into subfolders or open packages while building the list. It examines up to 512 rows and keeps up to 100 distinct package files, then tells the user when results may be incomplete. An unavailable or slow provider has a four-second UI deadline and at most two queries can remain in flight. Unknown sizes stay unknown. A chosen file is bound to its current folder and goes through the existing structure, signature and compatibility checks.

Some Android versions restrict which folders a user can grant. Browse device remains available for a single file in Downloads, on removable storage or in a document provider. If an older Android Files screen only lists Recent, its menu may offer Show internal storage. The OS controls URI grant flags. PureApps Installer only uses read access for folder browsing and does not take a persistable grant for the tree or its children. A single-document selection can retain its individual read grant when the provider offers it. [Android shared documents guidance](https://developer.android.com/training/data-storage/shared/documents-files)

## Verification

The first screenshot pass showed two undifferentiated source buttons. The next pass established the folder panel, the single-document row and a neutral search surface. At 320 dp and 200% text, that pass also exposed truncation in similar file names. In the final build the visible search hint shortens and filenames wrap up to four lines. The full original name remains available to accessibility services.

![Large-text picker and Arabic right-to-left chooser on Android](picker/adaptive.png)

The [test report](TEST_REPORT.md) records device runs, the signed package installation and open release checks. The [release delivery](../release/picker-1.3.0/README.md) identifies the exact QA build and source archive.
