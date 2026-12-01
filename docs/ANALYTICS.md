# PureApps Installer analytics

Version 1.6 adds an optional Plausible integration to answer three questions: how often people open the installer, whether they complete the installation journey, and which files or Android versions need better support. The install path works offline. The default checkout builds an APK without Internet permission.

## Event catalog

Each row names the value sent to Plausible. The same event can have different outcomes. All requests include a fixed screen path and the PureApps version. Optional fields are omitted when the app lacks a reliable value.

| Event | What one occurrence means | Additional properties |
| --- | --- | --- |
| `App Open` | A visible, consented visit begins. The first participating open after opt-in is distinguished from a later return. Launch, file-open and share entry points can be distinguished. Rotation, recomposition and the normal return from a system picker or native confirmation are part of the existing visit. | `outcome`, `source` |
| `First Visit Activated` | The first participating visit reaches one full installation. Only the first such success in that visit qualifies. Partial installs, cancellations and later visits do not qualify. | `format`, `source` |
| `pageview` | A logical screen becomes visible during a participating visit. Plausible treats this as a pageview; no custom goal is needed. | — |
| `Picker Opened` | PureApps requests Android’s file or folder picker. | `source` |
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
| `Installed App Open Requested` | The user requests opening the installed app. PureApps cannot observe how long that app was used. | — |
| `Search Used` | A search interaction begins in the file library or selected folder. The query stays on the device. | — |
| `Sort Changed` | The user changes the order of the selected-file library. | — |
| `Share Requested` | The app requests the Android share sheet for an original file. The receiving app and final share result are outside this measurement. | `format` |
| `File Exported` | A requested export successfully writes the copy. | `format` |
| `File Removed` | A selected reference is removed from the library. The original file remains on the device. | `format` |
| `History Cleared` | The user completes the clear-history action. | — |
| `Help Answer Opened` | An FAQ answer is explicitly expanded. The source identifies the Packages, Installation or History group. | `source` |

The 12 screen paths are `/welcome`, `/home`, `/files`, `/history`, `/settings`, `/help`, `/licenses`, `/folder`, `/inspection`, `/review`, `/install` and `/result`. Android-owned screens do not produce PureApps pageviews. [Typed event and screen definitions](../app/src/main/java/app/pwhs/universalinstaller/analytics/AnalyticsEvent.kt)

### Event properties

| Property | Allowed values or source |
| --- | --- |
| `version` | PureApps build version. Android major version is conveyed in the HTTP user-agent. |
| `format` | `apk`, `xapk`, `apks`, `apkm`, `apk_set`. |
| `outcome` | `first_open`, `return_open`, `ready`, `blocked`, `granted`, `denied`, `installed`, `partial`, `failed`, `canceled`, `unknown`. |
| `reason` | `access`, `file_changed`, `session_busy`, `format`, `splits`, `signature`, `downgrade`, `device`, `storage`, `size`, `policy`, `extra_data`, `other`. |
| `source` | `opt_in`, `launcher`, `open_with`, `share`, `foreground`, `document`, `folder`, `library`, `retry`, `help_packages`, `help_installation`, `help_history`. |
| `duration` | `under_5s`, `under_30s`, `under_2m`, `two_minutes_or_more`. The intervals are mutually exclusive. Inspection measures elapsed time to a decision. Install duration runs from the recorded installation start to the final result and includes the time spent in Android confirmation. |
| `size` | `under_10_mib`, `under_100_mib`, `under_1_gib`, `one_gib_or_more`. Bands describe the reviewed package size. |

## Configure a dashboard

1. In your existing Plausible team, add a site for the Android app. A label such as `installer.pureapps.com` gives the app its own dashboard. It need not resolve in DNS. Keep website download clicks on the existing website dashboard. Plausible also accepts app events for an existing site, in which case its totals include both website and app activity. [Mobile apps in the Events API](https://plausible.io/docs/events-api#tracking-mobile-apps)
2. In the site's Goals settings, add a **Custom event** goal for each custom event you want to see from the catalog below. Copy the event names exactly. Pageviews appear as screen paths in Top Pages. [Custom events](https://plausible.io/docs/custom-event-goals)
3. On plans with custom properties, enable the property keys listed below to filter the results. On plans with funnels, add the installation funnel below. Event goals still provide totals without a funnel report. Pageviews and custom events both contribute to usage billing. [Custom properties](https://plausible.io/docs/custom-props/introduction) · [Funnels](https://plausible.io/docs/funnel-analysis) · [Event accounting](https://plausible.io/docs/custom-event-goals)
4. Register a separate test site before sending QA events to any hosted installation. Use the exact registered site identifier and the HTTPS origin of your Plausible server. The app posts directly to its Events API; it needs no account password, dashboard link token, or Stats API key.

### Reports to pin

| Report | Definition |
| --- | --- |
| App opens | Total `App Open` events. Group by day, then by `source` for launcher, system handoff and foreground returns. `opt_in` means the current visit started reporting when the user enabled analytics. |
| First-visit activation | Divide total `First Visit Activated` events by total `App Open` events filtered to `outcome=first_open` over the reporting period. Events crossing the date boundary and missed deliveries can affect the rate. |
| Installation journey | Sequential funnel from `Inspection Started` → review page → `Install Requested` → `Install Started` → `Install Finished`. The final event includes all terminal outcomes. Use the `installed` outcome when reporting full success. |
| Full success by format | Count `Install Finished` with `outcome=installed` divided by all reported `Install Finished` events in the same format, period and version. Show partial, canceled, failed and unknown counts alongside it. Also compare starts and completions to detect missing terminal reports. |
| Friction and recovery | Group `Selection Rejected`, failed or blocked `Inspection Finished`, and failed `Install Finished` by `reason`. Divide granted permission returns by all observed permission returns. Filter terminal results on `source=retry` to measure recovery outcomes. |
| Performance | Compare inspection and install duration bands separately by version and format; use size bands on inspection results to spot regressions affecting larger packages. |
| Feature usage | Review screen visits and search, sort, FAQ, share, export and history actions. FAQ expands are grouped into three topics. |

## Build settings

| Build | Site identifier | Server origin |
| --- | --- | --- |
| Debug or QA | Gradle property `plausibleTestSite` | Gradle property `plausibleTestOrigin` |
| Release | `plausibleSite` in the ignored root `brand.properties` | `plausibleOrigin` in the same file |

Leave the site blank until the destination is ready. For Plausible Cloud use `https://plausible.io`. For self-hosted Plausible provide its HTTPS origin, for example `https://stats.example.org`. The app appends `/api/event`. A dashboard URL with a path, credentials, token or query is unsuitable. The destination is compiled into the app. Changing it requires rebuilding and distributing that version. The app asks for a new opt-in when an existing consent no longer matches the destination.

For a **test site you control**, replace the example arguments:

```sh
./gradlew :app:assembleQa \
  -PplausibleTestSite=installer-test.example.org \
  -PplausibleTestOrigin=https://stats.example.org
```

For production, fill the corresponding fields in the existing release configuration, then follow the [release procedure](RELEASE_HANDOFF.md). Until the owner supplies the site and destination, the public service and dashboard remain unverified.

## Validate delivery

Install a configured QA build on a clean test device. Open the app and navigate with analytics off. Enable analytics explicitly, open Help, and complete a synthetic XAPK installation. Confirm an open, screen views and a successful installation in the **test** dashboard. Turn analytics off, relaunch and repeat. Check that the reporting stops and installation still works offline. A 202 alone does not establish ingestion: Plausible can return 202 for dropped events. Inspect its dropped-event header in controlled diagnostics and confirm the dashboard receives the events. [Events API debugging](https://plausible.io/docs/events-api#debugging)

Audit the packaged manifest with `scripts/check-product-manifest.py`. The default audit expects analytics off. For a configured build use `--analytics on`. Release automation reads the expected mode from `:app:printReleaseAnalyticsMode` and audits both the final APK and bundle against it. The audit checks both the build marker and the Internet permission.

## Interpreting reports

Use the total count of the app-open event for opens and its unique conversions over a single day for approximate daily users. Opt-in and network availability affect every count. First observed opens describe the first participating visit after consent. Clearing app data or opting out and back in can reset that state. One person can count again on a different day or device. Avoid claiming install base, exact monthly active users, long-term retention or person-level website-to-app attribution from these numbers. [Plausible metric definitions](https://plausible.io/docs/metrics-definitions)

Separate user cancellations, inspection rejections, platform failures, and APK-only installations with incomplete expansion data. Report the count and denominator alongside every rate. Use the recorded final Android result for installation success. Time bands are suitable for comparing versions or spotting slow formats. They do not give an exact median or percentile. Predefined action names exclude package IDs, app names, file and folder names, content URIs, queries, certificates, raw diagnostics and unique device identifiers.
