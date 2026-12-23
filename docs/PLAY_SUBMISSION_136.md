# PureApps APK Installer — Play submission, version 1.3.6 (136)

Reviewed 23 December 2026. The owner chose to retain automatic package discovery in the Play edition.

## Verified build

- Production application ID com.pureapps.xapkinstaller, version 1.3.6, build 136. Minimum API 22 and target API 36.
- Signed with the existing Play upload certificate, SHA-256 21:5D:94:47:52:DB:B1:69:28:11:88:58:32:3B:5F:20:AA:92:DE:69:2F:A8:0E:9E:07:F3:44:76:36:3D:E5:1A. Verified against the previous 135 Play bundle.
- Bundletool validation, manifest checks, 16 KB bundle/ELF/ZIP alignment, four ABIs, native installer confirmation path and phone/Leanback launchers checked. Production code uses Google Play for its own updates. No background or unattended package installation.
- Analytics requires an explicit opt-in and has an in-app withdrawal control. The rating dialog is optional and offers the same Google Play action irrespective of stars selected.

## Required Play Console declarations

### All files access — new in 136

Select **File management** if that is the matching category offered in your console. The full Library and Directory features discover, inspect, browse, delete and share APKs and app bundles. An individual Android picker is useful for a single file but cannot provide the automatic package inventory across shared folders, and some TV devices lack a compatible picker. Google reviews whether the declared core file-management purpose qualifies.

Suggested justification:

> PureApps APK Installer discovers and manages APK and app bundle files across shared storage. Users can browse package folders, inspect package information, delete or share selected files, transfer packages to a TV, and initiate installation. Individual file and folder pickers do not provide the automatic device-wide package inventory or dependable TV discovery. Package information and file contents are handled locally, except files the user explicitly chooses to share or transfer.

[Google Play All files access policy](https://support.google.com/googleplay/android-developer/answer/10467955)

### Request install packages

**File sharing, transfer or management** and **App functionality**. All installations originate from a user-selected package and use native Android confirmation. The Play build directs self-updates to Google Play.

Suggested justification:

> PureApps APK Installer manages locally selected APK and bundle files and transfers packages to Android TV over a local network. Users explicitly select an APK or bundle and choose Install. The app submits the package through Android's installer and Android requests the user's confirmation. The permission is used for this core installation feature.

[Google Play restricted installation permission policy](https://support.google.com/googleplay/android-developer/answer/16558241)

### Reviewer video

Record the updated 1.3.6 app from launch. On APKs, show the explicit All files access request and enable it in Android settings. Show the application discovering packages from shared folders, browsing/filtering and managing a selected file. Grant the installation permission and select Install, then show the native confirmation and outcome. Also show the phone Send to TV and TV Receive screens, user acceptance, and the separate manual installation action. Use synthetic/non-sensitive test packages. Submit a reviewer-accessible link without login. Update the listing copy to reflect these actual features.

## Privacy and Data safety

The public privacy URL is accessible and currently describes the PureApps website. It does not explicitly cover the installer. Publish the separate **INSTALLER_PRIVACY_ADDENDUM.md** text on that public page after confirming the server retention/processing details. Review Data safety for optional app interactions and diagnostics, network and app/Android version information, and any IP-derived approximate location or identifiers actually processed by Plausible. User-initiated local transfer and share must be assessed under Google's applicable sharing exemptions. Package names and contents are excluded from analytics. The app has no accounts, ads, advertising ID, or precise-location permission.

[Google Play prominent disclosure and consent](https://support.google.com/googleplay/android-developer/answer/11150561)

## Technical and distribution checklist

- [x] Target SDK 36, minimum SDK 22, native 16 KB alignment and arm64/armv7/x86/x86_64.
- [x] Android TV Leanback launcher, banner and D-pad regression coverage.
- [x] No QUERY_ALL_PACKAGES, advertising ID, accessibility service, SMS, call-log or silent installation permissions.
- [x] Existing Play upload certificate, signed AAB verification and Bundletool validation.
- [ ] Publish the installer-specific privacy policy content and confirm its retention and contact statements.
- [ ] Update affected sensitive-permission declarations and the Data safety form in Play Console. Complete all required listing/contact fields and reviewer instructions.
- [ ] Make the exact corresponding source archive available to users and provide a clear source-access link in the distribution information. The repository derives from GPL-3.0 code.
- [ ] Check the Play pre-launch report and TV form-factor review. The older-device emulator tests do not certify every physical TV or Fire OS device.

[Target API](https://support.google.com/googleplay/android-developer/answer/11926878) · [16 KB support](https://developer.android.com/guide/practices/page-sizes) · [TV app quality](https://developer.android.com/develop/adaptive-apps/quality-guidelines/tv-app-quality) · [GPLv3](https://www.gnu.org/licenses/gpl-3.0.en.html)

Google Play approval is determined by its reviewers. No Play Console or website settings were changed.
