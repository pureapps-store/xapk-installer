# PureApps on the web and on Android

Design review of PureApps Installer 1.2.0-qa (4), 30 November 2026. The main change is the order of decisions. Opening the app presents its purpose and file action first. After choosing a package, its identity, the relevant warning and the next action take precedence. Returning users can move directly between Home, Files and History.

![The live mobile homepage beside native Welcome, and the live app detail page beside native package review](family/site-to-app.png)

## What the mobile website actually does

Chrome rendered public pages with an Android user agent, touch input and viewports of 393 × 852 and 390 × 844 CSS pixels. We inspected screenshots, computed styles and the positions of headings, actions and navigation. The homepage prioritizes a compact headline and paired actions before feature artwork. Catalog pages prioritize titles, list items and metadata. The shared header, white page and bottom navigation make those different layouts feel related. [Homepage](https://pureapps.com/) · [Android apps](https://pureapps.com/android/apps/) · [Categories](https://pureapps.com/android/categories/) · [About](https://pureapps.com/about/)

On product pages the icon and title sit together. The download page uses disclosure for lower-priority information. Saved uses a bordered empty state with a concrete next action. Utilities and Collections show the recurring row hierarchy. Contact and About helped check how the design works with longer copy. We also sampled Radar, whose editorial typography differs from the catalog. The installer follows the main catalog. [Todoist](https://todoist-do-list.en.pureapps.com/android/) · [Obsidian download details](https://obsidian.en.pureapps.com/android/download/) · [Saved](https://pureapps.com/android/library/) · [Utilities](https://pureapps.com/android/apps/utilities/) · [Collections](https://pureapps.com/android/collections/) · [Contact](https://pureapps.com/contact/) · [Radar article](https://radar.pureapps.com/news/google-search-ai-mode-wallet-personal-intelligence)

## Findings and changes

| Area | What drew attention in 1.1.1 | Shipped treatment |
| --- | --- | --- |
| Entry | The full-width photograph came before the file action. The home shortcut changed position with screen size. | A PureApps masthead, supported formats, 32 sp headline and action pair precede the inset photograph. The controls stack at narrow widths and with large text. |
| Returning home | The photographic action repeated the welcome artwork. Files and History required extra navigation. | One green Choose file action leads into the picker. Recent files follow. Standard phones have three labeled destinations and a visible selected state. |
| Rhythm and palette | An off-white page, green-gray surfaces and large titles gave the installer a different tone. | The light canvas is white, primary text is #111111, supporting text is #555555 and the green action is #27834E. Use 20 dp text gutters, 8 dp primary button corners and fine neutral rules. The native system font follows the user's text sizing. |
| Files and history | Colored file marks drew attention from names and outcomes. An empty library had little visual structure. | Neutral file glyphs distinguish formats. Mint identifies selection and secondary actions. Empty collections have a bordered panel, explanatory text and an action where one exists. |
| Review and recovery | File facts and technical details competed for attention. | A leading app identity, wrapping metadata and a details disclosure reflect the site's app pages. Consent for missing expansion data and Android confirmation remain separate decisions. |
| Settings and Help | Secondary destinations had fewer cues in common with the catalog. | A segmented appearance choice, grouped navigation rows and separated Help disclosures use the website's control hierarchy. Selected appearance has a checkmark. |

The supplied Portal artwork remains the app's mark. Android controls keep at least a 48 dp touch target, including the smaller-looking header control. The phone tab strip appears on the three browsing destinations. The existing contextual links remain available on tablets, short windows and at large text scales. Install screens reserve the space for package facts and decisions. Android owns the system picker, source permission and final confirmation.

![Five native stages from welcome to an installed app](family/phone.png)

![The website's Saved page beside empty Files, populated Files and Settings](family/library.png)

![Native tablet layouts for welcome, Home, review and Files](family/tablet.png)

## Verification

The first emulator screenshot comparison showed that the package cube represented both the file library and a reviewed package, and Settings lacked the quiet circular treatment used in the site's header. The second build gives Files a folder outline and places Settings in a neutral circular control with a separate 48 dp touch target. White text on the measured light action color has a calculated WCAG contrast ratio of 4.73:1. The updated build also resolves the Compose modifier-order warning introduced in the first pass.

On the final internal APK, a signed synthetic package went from Home through Review and Android confirmation to an installed app that opened. A second package required expansion data. The primary action stayed disabled until explicit consent, and the final screen reported the partial result. On the API 30 phone a Files search and Name sort survived switching tabs. Settings links returned to their source on Back. At 320 dp and 140% text the two welcome actions fit together vertically. At 320 dp and 200%, disclosure, permission and recovery controls remained reachable by scrolling, and Tab and Enter operated the permission dialog. Native Arabic Review mirrored the layout and preserved the Latin filename. Linguistic and physical screen-reader assessment still require human review.

![Compact welcome, large-text review and file library, and Arabic package review](family/adaptive.png)

The browser captures and computed style measurements are in `build/evidence/family/site/`, `site-secondary/` and `phone/site/` beneath the same evidence root. The galleries resize screen captures for comparison. The [phone](../release/store-listing/screenshots/phone/README.md) and [tablet](../release/store-listing/screenshots/tablet/README.md) listing files retain the original RGB pixels.

The [test report](TEST_REPORT.md) records the exact final APK, devices and outcomes. The [release handoff](RELEASE_HANDOFF.md) lists the remaining physical-device, accessibility, owner-signing and Play qualification.
