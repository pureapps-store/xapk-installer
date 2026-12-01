# Product differentiation

The comparison base is Universal Installer v2.0.2 at `1c85b809e3820546120a62286957bcd380bc901d`. The derivative is a local working-tree implementation on `product/pureapps-installer`. Its exact file digests are recorded in the source snapshot.

| Flow | Upstream baseline | PureApps Installer |
| --- | --- | --- |
| Choose a package | Onboarding and backend choices lead to browsing and install management | Welcome opens Android’s picker directly or starts a user-authorized folder comparison. The app also receives individual packages through Android share and open actions |
| Determine compatibility | Upstream already includes package metadata, split selection and richer installer controls | Review highlights the plan's known SDK, split and signer findings, uncertainty about installed state and the explicit data limitation |
| Organize sources | Upstream includes discovered files and an installed-app manager | Files retains only the packages selected by the user, with local search, sort, remove, share and export. History retains native-confirmed outcomes and readable retry references |
| Recover | Ackpine provides durable sessions to upstream, with multiple backend-specific flows | One active acknowledged operation pairs private staged bytes with a system session and distinguishes APK success from unplaced expansion data |
| Device UI | Upstream includes many advanced screens and platforms | One focused adaptive phone/tablet flow, three theme choices and native confirmation |

The [1.4.0 design and screenshot review](REFINED_EXPERIENCE.md) follows the selection, comparison, recovery and adaptive navigation changes. Baseline and product evidence can be compared in `build/qa-evidence/`. Real app listing captures and their provenance are under `release/store-listing/`. No novice cohort was recruited in this workspace. A timed study with at least five representative users remains open, with APK choice, permission return, native approval and outcome comprehension as the key observations.
