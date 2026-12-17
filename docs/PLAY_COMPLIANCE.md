# Google Play compliance

## Verified requirements and planned declarations

- Android Developers lists target API 36 or higher for phone/tablet submissions from August 31, 2026. The product sets target 36. Recheck immediately before upload. [Play target API requirement](https://developer.android.com/google/play/requirements/target-sdk)
- The restricted `REQUEST_INSTALL_PACKAGES` declaration requires qualifying core functionality that receives or sends package files and enables user-initiated installation. The product's Android Files intake, selected package library, sharing and export support that use case. A user reviews each package and confirms through Android. Google decides eligibility. [Install packages permission policy](https://support.google.com/googleplay/android-developer/answer/12085295)
- Native ACLs and modern storage restrictions apply to expansion data. The app declares none of the broad storage or install-without-user-action permissions. Required OBB packages have a clearly marked APK-only path and a partial result. [Android 11 storage changes](https://developer.android.com/about/versions/11/privacy/storage)
- The separate owner-approved source distribution and license notices are prerequisites to public GPL distribution. Publish the complete corresponding source and exact build inputs for the matching binary, with installation information if required. Legal review of the distribution mechanism is reserved for the owner. [GNU GPL v3](https://www.gnu.org/licenses/gpl-3.0.html)
- New personal Play developer accounts subject to the closed test requirement need 12 opted-in testers for 14 days continuously before applying for production access. Account-specific applicability remains with the owner. [Google Play personal-account testing](https://support.google.com/googleplay/android-developer/answer/14151465)
- Device developer verification can block some installations on certified devices depending on region and rollout. Android's decisions are authoritative. [Android developer verification](https://developer.android.com/blog/posts/android-developer-verification-2027)

- Google Play requires relevant native code to support 16 KB devices. The delivered QA APK and AAB pass ZIP, ELF and bundle metadata alignment checks. A 16 KB runtime test remains open. [Android 16 KB compatibility](https://developer.android.com/guide/practices/page-sizes)

## Packaged surface

The packaged Play manifest audit requires `REQUEST_INSTALL_PACKAGES` and `REQUEST_DELETE_PACKAGES` for explicit Android confirmation flows and permits AndroidX's per-app signature permission for private dynamic receivers. All builds use scoped queries for launcher apps and the system uninstall intent. The single exported app component is MainActivity with the launcher and narrowly scoped package receive actions. Ackpine's confirmation and result callback, AndroidX initialization and Room invalidation are private. The Play manifest excludes notifications, broad storage, elevated install and broad package visibility. Internet permission supports Terms of Service, the published update check and opt-in analytics when configured. The manifest audit verifies the analytics build marker.

The Play and direct production variants read the same version metadata. The Play variant sends the user to the app's Google Play listing and leaves the download and installation to Google Play. Local APK self-updates are blocked in the Play edition. Raise the required minimum only after the matching Play release is available to affected users. [Play Device and Network Abuse policy](https://support.google.com/googleplay/android-developer/answer/16559646)

The app performs package work locally and defers any selected remote storage IO to the chosen Android document provider. The app opens the PureApps website and configured support, privacy, or source links through another app on explicit taps. The privacy draft and Data safety worksheet require verification against the signed release and owner approval before submission. See [store materials](../release/store-listing/).

## Release owner runbook

1. Confirm developer identity, permanent owner-approved package ID and app artwork, source and privacy URLs and a monitored support address.
2. Review and approve GPL source distribution, APK-only OBB scope, jurisdictions, listing copy and permission declaration.
3. Provision the owner-controlled upload key and Play App Signing outside the repository. A manual tag-only CI workflow builds a candidate in the protected `installer-release` environment. Configure protected tags and environment review before supplying scoped secrets. Secrets are `INSTALLER_BRAND_PROPERTIES`, `INSTALLER_KEY_PROPERTIES` and `INSTALLER_KEYSTORE_BASE64`. The workflow packages a candidate, its source, manifests and checksums.
4. Complete device qualification and required Play Console testing. Review actual reports, policy eligibility and reviewer feedback before submitting for approval. Obtain separate owner authorization for submission and rollout.

Policies reviewed on 2026-11-30.
