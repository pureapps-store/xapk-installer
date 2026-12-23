# Architecture

The product keeps Universal Installer's `:app` and `:core` separation, pinned platform toolchain, upstream adaptive layout primitives and Ackpine system-session backend. The public product is one application with a phone and tablet interface and an Android TV interface behind the same activity. It has no Wear module.

## Install and file flow

1. Choose a file opens Android’s document picker. Browse a folder lists files in the current authorized folder or opens Android’s folder chooser. Selecting a recent file reuses its valid document access. Open with and Share can also provide a content URI. Android keeps ownership of the original.
2. `PackageInspector` copies the selected bytes to a unique app-private staging directory. It preflights ZIP limits, evaluates actual APK metadata and signatures, filters device-relevant splits using Ackpine, and records digests. Format cues from filenames and manifests cannot change the selected package identity.
3. The review shows app identity, version, source, splits, signer fingerprints, compatibility information and OBB requirements. The user confirms whether to continue. Missing install permission leads to Android settings, then back to review.
4. `InstallerJournal` atomically persists one active operation. `SystemInstallGateway` creates an Ackpine session using the system backend and binds the ID before launching. A process can restore an owned session by ID. An unresolved session blocks starting another one.
5. Android presents native confirmation. Ackpine reports system status. The app records a terminal outcome before cleaning its staging directory. An explicit Open app action uses the Android launch API on modern versions and can target the reviewed front-door component on releases that hide the package from queries. Required unplaced OBB data leads to a partial result only after system APK success.
6. Files and history remain local. Removing an entry releases its persisted read grant. Export and sharing occur when the user requests them through system UI.

The picker keeps the current folder URI in the activity-scoped ViewModel. The app uses its temporary read access. It never calls Android’s persistable-grant API for a folder or a child chosen through that folder. The app queries names, document IDs, MIME types and sizes only for the selected directory. A row tap must match a known child of the current tree before the existing inspection path reads its bytes. Folder enumeration is bounded and cancellable. The [picker review](PACKAGE_PICKER.md) records the limits, provider fallback and device evidence.

Loose APKs selected together use the same planner and native session as a split archive. Every picker result must carry read access to every selected URI. For group review, bounded URI references survive task recreation while Android grants remain valid. A group has no single exportable document. The library keeps individual documents and archives, and History records the installation outcome for a group.

## Persistence and recovery

Folder comparison and Files use separate saved UI state. Back from package review restores the calling list. The journal reconciles known-equivalent provider document identities, retains an individual read grant where available, and remaps history references. Different providers or document IDs remain separate.

The private atomic journal stores up to 150 selected files and 200 results, the user's theme, the active operation ID, selected staged split names and session binding. When a file falls out of the selected-file limit, its read grant is released. The journal and staged package bytes are in `noBackupFilesDir`. Ackpine retains its separate session store. A screen rotation preserves the ViewModel and an active install remains recoverable from its journal entry after restart. For an open review with a surviving URI grant, Android saved state prompts inspection of the source again.

The pinned Ackpine 0.25.4 engine can encounter a historical Java-serialized failure with an incompatible class signature after a minified app upgrade. When its session enumeration raises that specific exception, recovery checks the pinned store’s session states read-only and checks Android’s own sessions. Only a wholly terminal engine store and an empty Android session list establish that a new install can begin. Unknown states, incompatible schemas and unresolved sessions require recheck. Preserve this regression when upgrading the engine.

The app can cancel reading or uncommitted preparation. Confirmation and committed session recovery use Ackpine's owned session methods. If the engine and OS disagree or a session cannot be recovered, the UI shows unavailable status and offers recheck. Detectable stale pre-launch sessions can be canceled safely. Confirmed terminal callbacks cannot be overwritten by a duplicate or stale operation.

## Decisions

- Local AtomicFile records fit the bounded data model. Ackpine continues to manage its own persistence. The new app ID makes installed upstream data independent.
- Select, inspect and install snapshots of original signed files. The installation path has no networking or account dependency. A configured build can send consented, bounded usage events on a separate worker. See [analytics](ANALYTICS.md).
- The v1 system-only path does not move OBB files. Restricted paths and data location differ across Android versions and storage volumes. The narrower launch scope needs owner sign-off.
- Real package signature checks establish file integrity and support compatibility review. User trust in the package source remains necessary.
