# PureApps APK Installer privacy policy addendum

**Publication draft for the existing public privacy policy.** Add the following installer-specific section at https://pureapps.com/privacy/ and confirm the analytics retention language against the production Plausible configuration before publishing.

## PureApps APK Installer for Android and TV

PureApps APK Installer is covered by this policy in addition to the PureApps website. DeltaDroplet LLC operates PureApps. Contact privacy@pureapps.com about your privacy rights or questions concerning the installer.

### Files and installed apps

PureApps APK Installer helps you find, inspect, manage, transfer and install APKs and Android app bundles. Android may grant access to shared storage, including All files access on newer Android versions. The installer uses that access to discover supported package files, display metadata, browse containing folders and delete files when you choose to do so. Android controls access to protected storage and shows its own confirmation when you choose to install or uninstall an app.

The installer reads package names, app labels, versions, package sizes, file dates, locations, icons, certificate information, compatibility details and granted app permissions. It stores a local file inventory, app details, preferences and installation history to make subsequent visits faster. Your installed app inventory and installation history are not sent to our analytics or update service.

You can revoke file access in Android Settings. Reopening the installer removes the shared-file inventory from its saved index. Installed app information may remain available independently of shared storage access. Clearing app storage removes the installer’s local settings, history, cached data and private received copies. Installed apps and packages in shared storage remain on your device unless you remove them separately.

### Sharing and transferring files

When you choose to share an app package, the Android share sheet allows you to choose the recipient app. When you send a package to a TV, the two devices discover each other on the local network. The selected file and its name and size are sent to the selected receiving device after the recipient accepts the transfer. TLS protects the connection and a checksum verifies the received file. We do not relay those transfers through our servers. A receiving device keeps the completed package so you can install or manage it. On your own trusted network, verify that you are sending to the intended device.

### Optional usage analytics

You can allow or decline usage analytics on first launch and turn it off later in Settings under App data on this device. If you allow it, the installer sends usage events to our Plausible analytics service over HTTPS. These events include app opens, screen visits, selected feature actions, package format, approximate file-size ranges, installation outcomes, timing ranges, general failure reasons, and Android and installer version information. The service receives your IP address as part of the network connection.

Analytics does not send APK contents, file names, file paths, package identifiers, installed-app lists, search terms or permission lists. We use the events to understand usage and diagnose problems. We do not use them to serve personalized ads. Turning analytics off stops future event collection from the installer.

The analytics service's data handling and retention are governed by the analytics section of this policy. Contact privacy@pureapps.com about access or deletion requests.

### Update checks and support

The installer requests update metadata over HTTPS to determine whether an update is available or required. The request necessarily supplies network information such as your IP address to the service. It does not upload your package inventory. The Google Play version directs you to Google Play for updates.

If you choose to open the Play listing or send an email to our support address, Google Play or your selected email app handles that interaction under its own privacy policies. The installer does not require an account.

### Retention and your choices

The installer keeps its local data until you clear it, delete individual items, revoke the relevant access or uninstall the app. Some completed files in shared storage remain on the device until you remove them. For server-side update metadata requests and optional analytics, the applicable retention practices and your rights are described in the website policy's data handling, retention and rights sections. Questions and requests can be sent to privacy@pureapps.com.

---

## Before publication (owner checklist; do not copy this section into the public policy)

Confirm that the controller, analytics server handling of IP-derived information and identifiers, analytics retention, update endpoint logs, international transfers and contact address in the public policy apply to the Android installer as well as the website. Add or correct retention periods if the installer differs from the website. Publish the section at the public policy URL already configured in the app. Review the Play Console Data safety answers to reflect optional analytics, local-only package handling, user-initiated Wi-Fi transfers and update checks. No website or Play Console settings were changed by creating this draft.
