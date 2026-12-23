# PureApps Installer analytics

PureApps Installer reports opt-in analytics to the existing `pureapps.com` Plausible site. Release builds use the same collector as the website at `https://analytics.softsynk.com/api/event`. The Android app sends native Events API requests. Installation works offline and analytics starts off. Debug and QA builds need a separate test destination to offer analytics. All builds use Internet permission for the in-app Terms of Service. [Mobile Events API](https://plausible.io/docs/events-api#tracking-mobile-apps)

On the first Home screen with analytics available, users without a recorded choice see the disclosure with **Allow analytics** and **Keep off**. An explicit opt-in starts reporting during that visit. Keeping analytics off or dismissing the prompt stores the choice locally and closes the prompt. The first choice is saved. Users who enable analytics can turn it off in Settings → App data on this device.

## Event catalog

Each row names the value sent to Plausible. The same event can have different outcomes. Every request includes a fixed screen path, the PureApps Installer version, and the custom property `xapk-installer-app` with the string value `true`. Optional fields are omitted when the app lacks a reliable value.

| Event | What one occurrence means | Additional properties |
| --- | --- | --- |
| `App Open` | A visible, consented visit begins. The first participating open after opt-in is distinguished from a later return. Launch, file-open and share entry points can be distinguished. Rotation, recomposition and the normal return from a system picker or native confirmation are part of the existing visit. | `outcome`, `source` |
| `First Visit Activated` | The first participating visit reaches one full installation. Only the first such success in that visit qualifies. Partial installs, cancellations and later visits do not qualify. | `format`, `source` |
| `pageview` | A logical screen becomes visible during a participating visit. Plausible treats this as a pageview; no custom goal is needed. | — |
| `Picker Opened` | PureApps Installer requests Android’s file or folder picker. | `source` |
| `Picker Canceled` | The requested picker returns without a selection. | `source` |
| `Selection Rejected` | The selected files or external handoff failed an intake check before inspection could start. Reasons are coarse categories. | `reason` |
| `Inspection Started` | A selection enters package inspection. The source distinguishes files received from another app, a system document selection, a folder, the library and a retry. | `source` |
| `Inspection Finished` | The inspection reaches review, finds a blocking issue, fails, or is canceled. A failure can happen before the format is known. | `format`, `outcome`, `reason`, `source`, `duration`, `size` |
| `Review Left` | The person explicitly backs out of package review. Silent exits and a killed process cannot be counted as deliberate abandonment. | `format` |
| `Install Permission Opened` | The app requests Android’s installation-permission settings, including legacy device-wide settings. | — |
| `Install Permission Returned` | On the per-source permission path, the user returns and the app checks whether the permission was granted or denied. The legacy device-wide security settings path records only the open. | `outcome` |
| `Install Requested` | A user continues from review and the app begins preparing an attempt. This can be followed by a preparation failure before Android receives a session. | `format`, `source` |
| `Install Preparation Failed` | A user-initiated request fails before the install session is durably recorded. Captures coarse failure categories such as changed files, lack of storage or a policy block. | `format`, `outcome`, `reason`, `source` |
| `Install Started` | The app records an install attempt after the user continues from review. | `format`, `source` |
| `Android Confirmation Requested` | The installer asks Android to confirm an owned session. Android controls the dialog and its buttons. | `format` |
| `Install Finished` | The app records its terminal result: installed, partial, canceled, failed or unknown. Partial means the APK was installed with outstanding expansion data. Unknown means a definitive result was unavailable. | `format`, `outcome`, `reason`, `source`, `duration` |
| `Retry Selected` | The user chooses to retry from a result or history. | — |
| `Recovery Selected` | The user chooses to resume or check the status of an outstanding install. | — |
| `Installed App Open Requested` | The user requests opening the installed app. PureApps Installer cannot observe how long that app was used. | — |
| `Search Used` | A search interaction begins in the file library or selected folder. The query stays on the device. | — |
| `Sort Changed` | The user changes the order of the selected-file library. | — |
| `Share Requested` | The app requests the Android share sheet for an original file. The receiving app and final share result are outside this measurement. | `format` |
| `File Exported` | A requested export successfully writes the copy. | `format` |
| `File Removed` | A selected reference is removed from the library. The original file remains on the device. | `format` |
| `History Cleared` | The user completes the clear-history action. | — |
| `Help Answer Opened` | An FAQ answer is explicitly expanded. The source identifies the Packages, Installation or History group. | `source` |

Native screen views use the configured site hostname and the fixed path prefix `/android/installer`. For example, the release reports package review as `https://pureapps.com/android/installer/review` in the event payload. Top Pages shows `/android/installer/review`. The 11 screen suffixes are `/home`, `/files`, `/history`, `/settings`, `/help`, `/licenses`, `/folder`, `/inspection`, `/review`, `/install` and `/result`. First launch uses `/home`. Earlier builds also reported `/welcome`. Android-owned screens do not produce PureApps Installer pageviews. [Typed event and screen definitions](../app/src/main/java/app/pwhs/universalinstaller/analytics/AnalyticsEvent.kt)

### Event properties

| Property | Allowed values or source |
| --- | --- |
| `xapk-installer-app` | Fixed string `true` on all 25 custom events and all screen pageviews. Use this key to filter app traffic in the shared site. |
| `version` | PureApps Installer build version. Android major version is conveyed in the HTTP user-agent. |
| `format` | `apk`, `xapk`, `apks`, `apkm`, `apk_set`. |
| `outcome` | `first_open`, `return_open`, `ready`, `blocked`, `granted`, `denied`, `installed`, `partial`, `failed`, `canceled`, `unknown`. |
| `reason` | `access`, `file_changed`, `session_busy`, `format`, `splits`, `signature`, `downgrade`, `device`, `storage`, `size`, `policy`, `extra_data`, `other`. |
| `source` | `opt_in`, `launcher`, `open_with`, `share`, `foreground`, `document`, `folder`, `library`, `retry`, `help_packages`, `help_installation`, `help_history`. |
| `duration` | `under_5s`, `under_30s`, `under_2m`, `two_minutes_or_more`. The intervals are mutually exclusive. Inspection measures elapsed time to a decision. Install duration runs from the recorded installation start to the final result and includes the time spent in Android confirmation. |
| `size` | `under_10_mib`, `under_100_mib`, `under_1_gib`, `one_gib_or_more`. Bands describe the reviewed package size. |

## Configure the shared dashboard

1. Open **Site Settings** for the existing `pureapps.com` site. Under **Custom Properties**, register the exact key `xapk-installer-app`. Register any additional keys from the table above that you want to use in reports. Property reporting depends on the Plausible edition and plan. [Configure custom properties](https://plausible.io/docs/custom-props/props-dashboard)
2. Under **Goals**, add a **Custom event** goal for each of the 25 event names in the catalog, preserving spaces and capitalization. Reuse a goal if that name already exists. The `pageview` event produces Top Pages entries for the screen paths. [Custom events](https://plausible.io/docs/custom-event-goals)
3. After a consented app event arrives, open the site dashboard and choose **Filter → Property → xapk-installer-app → is → true**. Apply this filter before reading opens, screen views, conversions and funnels. The unfiltered site totals include the website's traffic. [Filter by custom property](https://plausible.io/docs/custom-props/props-dashboard)
4. If the site supports funnels, configure the installation journey described below. Custom events and pageviews both contribute to usage billing on Plausible Cloud. [Funnels](https://plausible.io/docs/funnel-analysis) · [Custom events](https://plausible.io/docs/custom-event-goals)

### Reports to pin

| Report | Definition |
| --- | --- |
| App opens | Total `App Open` events. Group by day, then by `source` for launcher, system handoff and foreground returns. `opt_in` means the current visit started reporting when the user enabled analytics. |
| First-visit activation | Divide total `First Visit Activated` events by total `App Open` events filtered to `outcome=first_open` over the reporting period. Events crossing the date boundary and missed deliveries can affect the rate. |
| Installation journey | Sequential funnel from `Inspection Started` → `/android/installer/review` → `Install Requested` → `Install Started` → `Install Finished`. The final event includes all terminal outcomes. Use the `installed` outcome when reporting full success. |
| Full success by format | Count `Install Finished` with `outcome=installed` divided by all reported `Install Finished` events in the same format, period and version. Show partial, canceled, failed and unknown counts alongside it. Also compare starts and completions to detect missing terminal reports. |
| Friction and recovery | Group `Selection Rejected`, failed or blocked `Inspection Finished`, and failed `Install Finished` by `reason`. Divide granted permission returns by all observed permission returns. Filter terminal results on `source=retry` to measure recovery outcomes. |
| Performance | Compare inspection and install duration bands separately by version and format; use size bands on inspection results to spot regressions affecting larger packages. |
| Feature usage | Review screen visits and search, sort, FAQ, share, export and history actions. FAQ expands are grouped into three topics. |

## Build settings

| Build | Site identifier | Server origin |
| --- | --- | --- |
| Debug or QA | `plausibleTestSite` Gradle property, empty by default | `plausibleTestOrigin` Gradle property, defaults to `https://plausible.io` |
| Release | `plausibleSite` in the ignored root `brand.properties`, defaults to `pureapps.com` | `plausibleOrigin` in the same file, defaults to `https://analytics.softsynk.com` |

To build a release with analytics disabled, explicitly set `plausibleSite=` in `brand.properties`. When reusing an older branding file, check its site and origin for blank values or earlier overrides. Configured origins use HTTPS and the app appends `/api/event`. These settings contain public routing information and require no dashboard token or API key. A change of destination requires a rebuilt app and fresh user consent.

For QA, register a separate test site and supply its settings at build time. Replace these examples with your test values.

```sh
./gradlew :app:assembleQa \
  -PplausibleTestSite=installer-test.example.org \
  -PplausibleTestOrigin=https://stats.example.org
```

The production destination is configured in source. Confirm a consented production event under the app filter in the authenticated dashboard after the owner-approved rollout. [Release procedure](RELEASE_HANDOFF.md)

## Validate delivery

Install a configured QA build on a clean test device. Open the app and navigate with analytics off. Enable analytics explicitly, open Help, and complete a synthetic XAPK installation. Confirm an open, screen views and a successful installation in the **test** dashboard. Turn analytics off, relaunch and repeat. Check that the reporting stops and installation still works offline. Plausible may return HTTP 202 for dropped events. Inspect its dropped-event header in controlled diagnostics and confirm the event is visible with the app filter applied. [Events API debugging](https://plausible.io/docs/events-api#debugging)

Audit the packaged manifest with `scripts/check-product-manifest.py`. The default audit expects analytics off. For a configured build use `--analytics on`. Release automation reads the expected mode from `:app:printReleaseAnalyticsMode` and audits both the final APK and bundle against it. The audit checks the analytics build marker and the Internet permission required for Terms of Service.

## Interpreting reports

Use the total count of the app-open event for opens and its unique conversions over a single day for approximate daily users. Opt-in and network availability affect every count. First observed opens describe the first participating visit after consent. Clearing app data or opting out and back in can reset that state. One person can count again on a different day or device. Avoid claiming install base, exact monthly active users, long-term retention or person-level website-to-app attribution from these numbers. [Plausible metric definitions](https://plausible.io/docs/metrics-definitions)

Separate user cancellations, inspection rejections, platform failures, and APK-only installations with incomplete expansion data. Report the count and denominator alongside every rate. Use the recorded final Android result for installation success. Time bands are suitable for comparing versions or spotting slow formats. They do not give an exact median or percentile. Predefined action names exclude package IDs, app names, file and folder names, content URIs, queries, certificates, raw diagnostics and unique device identifiers.
