# Play Console worksheet

Draft for owner review. Record the approved entry for each field before submission.

| Console item | Evidence or owner decision |
| --- | --- |
| Developer verification and publisher | Confirm the verified developer account and legal Android app publisher. The public catalog identifies DeltaDroplet LLC as its operator. Confirm whether it is also the installer’s publisher. [PureApps catalog privacy policy](https://pureapps.com/privacy/) |
| Application ID and app name | Approve the permanent reverse-domain application ID and confirm the right to use the app name and artwork. Owner entries [application ID] and [title/art approval]. |
| App type and category | App, Tools. |
| Pricing and countries | Confirm intended pricing, countries or regions, availability, and any export or legal declarations. Owner entries [pricing] and [regions]. |
| App access | The core flow requires no account. Reconfirm the final bundle on a clean device. |
| Ads | The app has no ad feature. Confirm the packaged dependencies for the exact signed build. |
| Target audience | Enter the actual intended audience and review relevant listing and policy requirements. Owner entry [age groups]. |
| Content rating | Submit the IARC questionnaire using the approved build and product scope. Owner entry [rating and date]. |
| Data safety | Confirm source access, app-private temporary storage, history, manual share/export, public link handling, and backup settings in the signed build. For builds with optional usage analytics, assess app interactions, diagnostics, connection IP and any derived location, provider role, optional collection, retention and handling against the exact signed build and hosting configuration. Test network traffic before and after consent and withdrawal. [Play Data safety definitions](https://support.google.com/googleplay/android-developer/answer/10787469) Owner entry [approved declaration]. |
| Privacy policy | Add the approved developer name, effective date and contact. Approve and host the installer-specific policy on a public HTTPS URL. The public catalog privacy page lists `privacy@pureapps.com` for catalog privacy. Confirm whether it also receives installer requests. [Privacy policy draft](privacy-policy-draft.md) |
| Store support | Provide a monitored support contact. The PureApps contact page lists `hello@pureapps.com` for general enquiries. Confirm routing before using it in the installer listing. [PureApps contact](https://pureapps.com/contact/) |
| Corresponding GPL source | Approve the distribution mechanism and publish the exact source for the signed build. Owner entries [public corresponding-source URL] and [release tag]. |
| Play App Signing | Configure with owner-controlled credentials. Verify upload and app-signing certificates through approved channels. Owner entry [enrollment and certificate verification]. |
| Required closed testing | For personal developer accounts created after November 13, 2023, confirm at least 12 testers opted in continuously for at least 14 days before applying for production access. Owner entry [account applicability and genuine test evidence]. |
| Package registration and rollout | Check Android developer verification and Play package registration status for intended markets. Owner entries [registration status] and [rollout approval]. |

## Request install packages permission

The product receives app packages from a folder the user explicitly authorizes in Android, the single-document picker, Open with, or Share. A tap on a package inside the PureApps Installer folder browser selects that file for review. Users can find their selected files again, share the original, or export a copy. The app prepares an installation only after the user reviews the package and explicitly chooses to install. Android presents the confirmation and installation result.

Use the permission declaration to describe these concrete actions with the final build’s screenshots or recordings. Review the permission use and disclosure against the actual merged manifest. Play makes the eligibility determination. [Request install packages permission](https://support.google.com/googleplay/android-developer/answer/12085295)

## Reviewer instructions draft

1. Use an Android phone or tablet and a benign, compatible APK from a source you control. If an approved fixture is attached through an accepted review channel, use that file.
2. Open PureApps Installer and tap **Choose a file**. Select the APK. **Review package** shows the app and file details before any installation.
3. If Review asks for permission, choose **Open Android settings**, enable **Allow from this source** for PureApps Installer and return. Check the app name and file, then tap **Continue in Android**.
4. Approve the native Android confirmation. The app shows the platform-reported result. **Open app** is available when the installed app can be opened.
5. Return home, open **Files**, and check the selected package. The file’s actions let you share or export it, or remove the entry from the app’s list. **History** keeps the install result on the device.
6. For a split example, use an approved unencrypted XAPK, APKS, or APKM fixture with the parts required by the test device. When an XAPK includes supported expansion metadata, the review shows that its extra data will be left out. App-only installation requires separate agreement. The screen reports **App installed without extra data** only after Android installs the app.

[Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) · [New personal developer accounts](https://support.google.com/googleplay/android-developer/answer/14151465) · [Android developer verification](https://developer.android.com/developer-verification)
