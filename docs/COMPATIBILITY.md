# Compatibility

PureApps Installer builds with a minimum API level of 24 and a target of 36. The Android package installer remains the final authority on upgrades, package visibility, supported ABI, minimum requirements and device policy. Verify a package's required device features before distribution.

| Input | Supported scope |
| --- | --- |
| APK | One verified base package compatible with Android's system rules |
| Loose base and splits | In Android’s document picker, long-press one APK and select the other parts of the same package. PureApps Installer validates the whole selection and submits the applicable parts together. The individual documents are used for this attempt. |
| XAPK | One coherent, unencrypted split package. Android receives the selected splits and the base in one session |
| APKS and APKM | Unencrypted, coherent split sets whose contents this app can validate. Ambiguous multi-variant archives, encryption, unknown format details or missing dependencies can require a different package |
| XAPK with OBB | Recognizes package-associated expansion data and offers explicit APK-only consent. An Android install success in this case is reported as incomplete data |
| Android App Bundle | Publishing input for a store. Use appropriate signed APKs or a supported split archive |
| Native picker | User-selected apps and files from Android's document providers. Provider credentials and network availability belong to the provider |
| Open with and Share | Open with accepts readable content URIs with package, ZIP, or binary MIME types so it can handle downloads labeled generically. Share accepts package-specific MIME types. Package inspection validates the actual content before installation is offered |

The QA fixture APKs are self-owned. The split fixture has a real signed `config.en` member generated with AAPT2. The APK update exercise uses a stable signer. A competing-signature fixture has a distinct disposable signer. See the [test report](TEST_REPORT.md) for actual device results and package dumps.

Case-sensitive APK resource and asset names, Android system-language selection, file-selection recovery and platform error handling are described in the [1.5 compatibility review](INSTALLER_COMPATIBILITY_REVIEW.md).

## Test gaps for production

Full launch evaluation requires representative physical OEMs, API 26/28 and intermediate recent API coverage, x86_64, 32-bit ARM if supported by the distribution, a certified Play device, actual 16 KB runtime, SD card and cloud/messaging provider behavior, TalkBack, foldable posture and resized windows. A 4 KB arm64 AOSP pass establishes only that device and condition. ELF and zip alignment results establish static packaging properties. Owner review of the APK-only OBB scope is required before public release.
