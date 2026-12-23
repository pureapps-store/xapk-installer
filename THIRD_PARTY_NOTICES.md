# Third-party notices

PureApps Installer is a modified derivative of **Universal Installer**, maintained by Nguyen Quang Minh and its contributors. The base revision is `v2.0.2` at `1c85b809e3820546120a62286957bcd380bc901d`. Product modifications started on 2026-11-30. The derivative preserves the original GPL version 3 license and upstream Git history. The upstream launcher artwork and platform-specific product branding are superseded by the new local product artwork. [Universal Installer](https://github.com/pass-with-high-score/universal-installer/tree/v2.0.2) · [GPL-3.0 license](LICENSE)

| Project | Use | License |
| --- | --- | --- |
| Ackpine 0.25.4, Ilya Fomichev and contributors | Android session lifecycle and split APK metadata/selection | Apache License 2.0 |
| Ackpine Compress 1.28.0-0.25.4 and Apache Commons Compress contributors | Bounded ZIP metadata and entry reading | Apache License 2.0 |
| Android Open Source Project `apksig` 9.3.1 | APK signer and signing history verification, with compatibility adaptations for Java reflection and Base64 on Android 5.1 | Apache License 2.0 |
| AndroidX, Compose, Material 3, Activity, Lifecycle, Window, Startup and Room contributors | UI, activity/lifecycle and transitive persistence infrastructure | Apache License 2.0 |
| Kotlin, Kotlin Coroutines and Kotlin Serialization contributors | Language runtime and serialization | Apache License 2.0 |
| Google Guava `listenablefuture` contributors | Transitive Ackpine/AndroidX asynchronous API | Apache License 2.0 |
| JUnit 4 and Hamcrest contributors | Host test dependencies | EPL 1.0 and BSD 3-Clause respectively, test scope |

Pinned versions appear in `gradle/libs.versions.toml`. For exact transitive versions, generate the appropriate Gradle runtime dependency report. Distribution should include required third-party notices for the built artifact. [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) · [Ackpine](https://github.com/solrudev/Ackpine) · [AndroidX](https://github.com/androidx/androidx) · [apksig](https://android.googlesource.com/platform/tools/apksig/) · [Kotlin](https://github.com/JetBrains/kotlin)

The PureApps Portal mark was supplied by the owner. The folded-file welcome illustration was generated for this project and is bundled locally as a transparent WebP. The file, bundle, folder and history vectors were drawn for this app. The previous archival folder photograph is preserved in the design reference directory.

The two signed fixture identities and all fixture app source are generated for testing. They are separate from production and carry no owner signing material.
