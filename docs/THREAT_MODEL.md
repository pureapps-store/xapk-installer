# Installer threat model

Reviewed November 30, 2026 against the phone and tablet product source and its merged debug manifest. Scope includes user-selected files, archive inspection, installation through Android, local records and explicit file sharing or export.

## Assets and trust boundaries

| Asset | Boundary and expected control |
| --- | --- |
| Original package files | Android grants access to documents the user selects or receives. Inspection reads a snapshot and leaves the provider's original intact. Removing a library entry releases its persisted read grant when one exists. |
| Staged APKs and reviewed identity | Snapshots live under `noBackupFilesDir/installer-staging/<operation UUID>`. Names are assigned by the app. A pre-commit SHA-256 check ties the selected files to the review. |
| Installation authority | App review starts one owned session. Android supplies installation permission, native confirmation and the terminal package installation result. |
| Library, history and preferences | `InstallerJournal` persists the bounded record in `noBackupFilesDir` with atomic replacement. The application disables backup and excludes backup and transfer domains. |
| App signing and corresponding source | Production credentials belong to the owner and stay outside source control. Synthetic fixture keys are disposable and separate. Production approval requires inspecting the exact release artifact and documenting its source revision. |

Package providers, URI strings and flags, names, MIME types, APK and archive bytes, embedded resources, and app labels are untrusted. Android's package-manager results are authoritative for the owned native session. Ackpine's retained installer receiver and private confirmation activity are part of this trust boundary.

## Threats and controls

| Threat | Implemented control | Residual risk or verification |
| --- | --- | --- |
| Directory metadata and folder grants | Only a system-selected tree is used. The bounded directory reader inspects immediate metadata, never recurses, and accepts a child for review only when its canonical URI belongs to the current listing and tree. Folder state stays in memory. The app never persists folder grants or writes to the directory. | A provider can ignore cancellation or return an incomplete list. Two concurrent provider calls are allowed and the interface offers refresh and single-document selection. |
| Unsolicited share or forged package type | `MainActivity` accepts package-related open and share intents and checks the read flag and Android URI permission before processing an incoming `content` URI. The processor checks APK structure, the binary manifest and signature before review. Installation requires explicit review action and Android confirmation. | An exported activity is callable by another app. Verify rejection of missing URI grants, internal file URIs, parties without access and unsupported MIME or content. |
| ZIP path traversal, ambiguous names and linked files | The ZIP directory is screened before parsing. Entry names are checked for rooted paths, parent segments, control characters, collisions after case and Unicode normalization, and detectable Unix symlinks. Extraction writes only candidate APK bytes to app-assigned names in the operation directory. | Additional ZIP dialects may be rejected. Verify file-tree containment whenever the parser changes. |
| Archive resource exhaustion or partial reads | Copying streams with a fixed buffer. Limits cover source and expanded bytes, entries, metadata, compression, ZIP central directory and APK signing block. Input streams are byte-counted. Consumed ZIP payloads must match their declared uncompressed length and CRC. Free space is checked before copying known sizes, while reading and before committing. | Provider reads can stall outside the application's control. Large files and unusually low-storage devices require measured memory, cancellation and responsiveness tests. |
| Substituted, mismatched or incomplete APK sets | Staging isolates source changes. Ackpine validates one base, split names, package name and version and selects device configurations. The inspector checks declared split requirements, version and signer consistency, and detectable ABI/SDK compatibility. `apksig` verifies selected APKs and exposes certificate fingerprints. | A valid signature identifies a signer and binds bytes. Users still decide whether they trust the source and Android applies its own verification, version, visibility and device policies. |
| Dangerous OBB placement | Expansion files are associated with the validated package and conventional `main` or `patch` paths before review. The user can explicitly proceed with APK installation. A successful APK session with required expansion data is reported as partial. | The target app may need its expansion files to work. Placement is unsupported in this build. Android 11 restricts document access to `Android/obb`. [Android storage restrictions](https://developer.android.com/about/versions/11/privacy/storage) |
| Forged status, duplicate install or false success | Ackpine 0.25.4 uses a package-scoped action, explicit non-exported receiver, and a UUID-specific data URI in the status token supplied to Android. The receiver looks up the Ackpine UUID and the app applies updates to the matching operation. The journal records the operation before creating a session and binds the UUID before launch. Unknown unresolved sessions block a second install. | Native and Ackpine persistence can be interrupted at different points. Verify process death during preparation, confirmation, and terminal-result handling. An unavailable or incomplete callback is an unresolved outcome. [Android PendingIntent security](https://developer.android.com/privacy-and-security/risks/pending-intent) |
| Accidental system-policy bypass | The gateway uses Ackpine's native session backend and normal per-app installation permission. `requireUserAction` defaults to true in the pinned version. The app has one public activity. Its merged debug permissions are `REQUEST_INSTALL_PACKAGES` and the AndroidX signature-scoped dynamic-receiver permission. | OEM package handlers, enterprise policies and certified device rules can block a valid package. They remain authoritative. |
| Sensitive information leaving the device | Package processing and local history use app-private storage. Diagnostics expose stable codes. An unconfigured build omits Internet permission. A configured build can send consented event categories to one build-time HTTPS origin. The receiver observes the connection IP and user-agent. The [analytics contract](ANALYTICS.md) excludes user files, package identities, free text and persistent visitor IDs. Sharing or exporting a file and opening a web or email link require explicit user actions. | Other apps and document providers have their own policies. Network behavior and the exact release manifest require separate artifact verification. |
| Stale data or unintended deletion | Staging is assigned to an operation. Completed, canceled and abandoned reviews remove the internal copy. Startup pruning considers UUID directories older than one day and excludes active or retained review IDs. Library removal and history clear are separate actions. | Older pending sessions may retain space until reconciled. Verify cleanup on real cancellation, revoked access, interrupted updates and restart. |

## Intake bounds

| Limit | Value |
| --- | --- |
| Staged input and extracted APKs | Available private storage, with a reserve and checks during provider streaming |
| Candidate APKs | 128 |
| Entries | 512 per wrapper and 32,768 per APK |
| ZIP directory, combined local ZIP metadata and APK signing block | 16 MiB, 16 MiB and 8 MiB |
| APK manifest and XAPK JSON | 2 MiB and 256 KiB |
| Compression ratio | 500 to 1 for APKs extracted from bundles above 8 MiB uncompressed |
| Free-space cushion | 64 MiB in addition to expected copy or session bytes |

Only single-volume, unencrypted ZIP entries using stored or deflated compression are supported. The parser rejects ZIP64, unrecognized inner package layouts and unrelated APK collections. The app reports detectable package conflicts before installation, with Android making the final decision for the installed version and certificate lineage. [Android package visibility](https://developer.android.com/training/package-visibility)

## Verification

- Passed the archive and requirements Gradle unit suites. The latest host verification includes ten cases covering bounded ZIP inspection, invalid or ambiguous names, damaged ZIP headers, split and feature requirements, and expansion-package association. See `build/evidence/product/core-host-unit.txt` and the Gradle XML reports in `core/build/test-results/testDebugUnitTest/`.
- Passed host probes using generated, signed APKs and plain split archives for package metadata, compatible certificate verification at API levels 24, 30 and 36, signer distinction and archive structure. Package installation still requires the device cases in the test report.
- Passed the same metadata and signature probe on Android 11, API 30, AOSP ARM64 with a 4 KiB page size. The probe ran through the Android VM and exercised ZIP parsing and cryptography. It did not use the app's URI or installation flow. See `build/evidence/product/core-dalvik-api30.txt`.
- Inspected the merged debug manifest for permissions, exported components and backup configuration. Inspect the release bundle independently before publishing and rerun the reviewed CI manifest checks.
- The November 30 OSV Maven check matched zero published advisories across 124 resolved debug runtime coordinates. Advisory coverage depends on the database and this result applies to the inspected graph. See `build/evidence/product/osv-debug.txt`. [OSV query API](https://google.github.io/osv.dev/api/)
- Exercise receipt and installation with the `Pocket Notes` fixtures from `scripts/generate-install-fixtures.py`, including cancellation, conflicting signer, revoked grant and OBB partial outcomes. Keep real user files and signing credentials out of test evidence.
- Run device tests for large and slow streams, interrupted sessions, double actions, actual permissions and system confirmation across supported devices. Review the dependency inventory, known advisories, native ABIs and 16 KiB alignment against the exact release artifact.
