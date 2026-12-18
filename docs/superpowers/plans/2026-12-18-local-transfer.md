# Local transfer implementation plan

**Goal:** Send one user-selected installer from phone to TV over a local network. TV acceptance saves the file. Review and Android installation remain separate manual steps.

**Architecture:** Advertise a foreground receiver with Android NSD. Use TLS with a per-receiver certificate fingerprint and a visible pairing code, plus a manual local address fallback. Bound every offer and stream. Publish a completed file only after checking it.

**Tech Stack:** Kotlin, Compose, Android NSD, Android Keystore, TLS and MediaStore.

- [x] Exercise offer validation, rejection and corrupt or incomplete streams in app unit tests. Implement the transfer protocol independently of Android UI.
- [x] Connect discovery, cancellation and storage to the active transfer screen. Replace external sharing for this tab only. Test mobile selection and TV approval, decline and review actions.
- [x] Run app and core tests, build emulator updates, check manifest, and test on the two virtual devices with a synthetic package. Record actual results and outstanding physical network testing.
