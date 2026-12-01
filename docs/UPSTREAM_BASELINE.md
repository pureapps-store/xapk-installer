# Universal Installer baseline

## Source and scope

- Official upstream remote `https://github.com/pass-with-high-score/universal-installer.git`.
- Selected stable tag `v2.0.2`, commit `1c85b809e3820546120a62286957bcd380bc901d`, committed 2026-11-24 and published 2026-11-24.
- The next stable tag `v2.1.0` includes additional out-of-scope downloading, scanning and monetization work. Both tags pin Ackpine 0.25.4. The smaller base reduces the amount of product deletion and preserves the same phone installation toolkit. The GitHub security overview listed no published advisories on 2026-11-30, which does not establish safety.
- The pinned license file contains GPL version 3. The README identifies the project as GPL-3.0-only. The original history is preserved on the local `product/pureapps-installer` branch with `upstream` as the only remote.
- [Pinned release](https://github.com/pass-with-high-score/universal-installer/releases/tag/v2.0.2) · [Tag comparison](https://github.com/pass-with-high-score/universal-installer/compare/v2.0.2...v2.1.0) · [Upstream advisories](https://github.com/pass-with-high-score/universal-installer/security)

## Untouched source inventory

| Area | What ships upstream | Product direction |
| --- | --- | --- |
| Modules | `app` phone/tablet, `core` shared domain/UI, `updater`, `tv`, `tv-baselineprofile`, `wearos` | Retain `app` and `core` for the phone/tablet app |
| Builds | `opensource` and conditional `play`, debug and minified release. `play` is disabled without a genuine module-scoped Firebase config | One offline app, with distinct QA ID and owner-configured signed release |
| Entry and navigation | Splash/Main routing, install dialog and full screens, onboarding, inventory, backup, settings, receiving and transfers | Focused install, files and settings experience |
| Package intake | SAF, incoming content/file/link intents, downloaded file discovery, multi-APK and ZIP-like formats | SAF and narrowly routed content URIs, validated before review |
| System installer | Phone `DefaultInstallController` uses the Ackpine `createSession` path. The shared `ApkInstaller` is a separate TV-oriented `PackageInstaller` adapter | Use the phone Ackpine session path and Ackpine split metadata/filtering |
| Parsing | Ackpine split selection and fallbacks. `ZipPackageInspector` reads archive metadata into memory and some upstream routes scan ZIP contents without product limits | Private, bounded staging and stricter archive planning |
| OBB | Direct, elevated and SAF strategies, plus a WorkManager copy job | Identify data requirements, report unsupported placement and obtain explicit APK-only consent |
| Persistence | Room session metadata/history, DataStore settings and Ackpine internal session DB | Durable owned operation and local file/history records, with Ackpine as system status authority |
| Capabilities | Shizuku, Root/libsu, Porter, Dhizuku, HTTP LAN server, URL download, external updater, scanner/VT, install/uninstall controls, billing, Wear, app functions. Play adds Firebase analytics/crash reporting | Remove these routes, components and dependencies from the product |
| Manifest | `app.pwhs.universalinstaller`, broad storage and visibility, external activities and services, FileProvider, Shizuku provider, foreground jobs, networking | QA identity, explicit reviewed component/permission allowlist and no in-app network |
| Tests and CI | JVM test coverage for scanner, parsing, error mapping and privileged helpers. GitHub workflow uses JDK 17 and builds phone open-source, TV and Wear | Preserve applicable test cases and verify the product with local synthetic files |

The pinned catalog has compile SDK 37.0, target SDK 36, minimum SDK 24, AGP 9.1.1, Kotlin 2.4.21, Compose BOM 2026.09.00 and Ackpine 0.25.4. The wrapper selects Gradle 9.3.1. The upstream notice and dependency graph must be read against the pinned source, since the README and current branch can describe other variants.

## Baseline execution

Baseline logs and artifact results will be recorded after the untouched build returns. The Gradle wrapper and Android SDK are being provisioned using the host's existing Android SDK acceptance. No production signing or Firebase configuration is used.

### First build attempt

On this Apple M4 Pro (arm64) host, Homebrew OpenJDK 17.0.20.1 was available. The first `./gradlew --version` downloaded about 90% of the distribution, then failed with `java.net.SocketException: Connection reset` at `org.gradle.wrapper.Download.downloadInternal`. The parallel baseline command waited 120 seconds for the distribution cache lock and exited 1 before project configuration. The source build is retried from the untouched detached worktree at `/tmp/pureapps-installer-upstream-v2.0.2`. Neither error represents an application compile result.

The second wrapper attempt also reset the network connection. A byte-range download of the official Gradle 9.3.1 distribution completed and matched Gradle's published SHA-256 `b266d5ff6b90eada6dc3b20cb090e3731302e553a27c5d3e4df1f0d76beaff06`. The untouched retry now runs the verified Gradle executable with `:app:assembleOpensourceDebug projects :app:tasks --all :app:dependencies --configuration opensourceDebugRuntimeClasspath`. The full log is collected in `build/evidence/baseline/source-build.txt`.

The pinned tag's separately downloaded GitHub release APK is 8,137,653 bytes. SHA-256 `b6bee92c54db7beb8b91ef7555e1c2e7573136afea3835e0606ae6b46d8be3ec` matches GitHub metadata. That signed release is fallback device baseline evidence only if the local build is blocked.

### Source build and native tests

**Passed.** Gradle 9.3.1 built the untouched open-source debug APK from the pinned worktree. The Kotlin compiler daemon initially failed to connect and the build recovered. Result size `39,931,316` bytes, SHA-256 `97415cd0f4f0ddee032233a8aa3b6064bbf9bd6ee4cac6373aed01ffa8119cd2`. See the full projects/task/dependency log at `build/evidence/baseline/source-build.txt`, packaged manifest at `build/evidence/baseline/source-apk-manifest.xml` and signature check at `build/evidence/baseline/source-apk-signature.txt`.

- The separately verified published v2.0.2 artifact installed fixture v1 and updated it to v3 through the native system UI on API 30 ARM64 AOSP. Android reported `[base, config.en]` for v3 and the fixture's first-launch v1 data survived. See `build/qa-evidence/upstream-baseline/RESULTS.md`.
- The locally built untouched APK repeated the same APK and split-XAPK flow on API 36 ARM64 AOSP with airplane mode enabled and notifications denied. Android recorded the expected installer, versions, splits and preserved fixture data. See `build/qa-evidence/upstream-source-build/`.
- The M1 source snapshot built successfully. Its APK had package `com.example.installer.debug`, version `1.0.0-dev` and size `39,953,549` bytes. It installed beside the v2.0.2 upstream package on API 30 and cold-launched to the branded Home. See `build/evidence/m1/assemble-snapshot.txt` and `build/evidence/m1/home.png`.
