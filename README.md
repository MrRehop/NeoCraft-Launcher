# NeoCraft Launcher

NeoCraft is an open-source Android launcher for an already-installed Minecraft PE Patched build. The project is developing its own NeoMod package system. Offline/LAN support is a future goal, not a current feature.

## Source and build

The Stage 9 source snapshot is available as [`NeoCraft-NeoMod-Stage9-clean.zip`](./NeoCraft-NeoMod-Stage9-clean.zip). The Android GitHub Actions workflow extracts that snapshot and applies the integration sources in [`patches/`](./patches).

The current NCP implementation and Android picker are being developed in [Pull Request #1](https://github.com/MrRehop/NeoCraft-Launcher/pull/1), branch `feature/ncp-package-reader`. The PR is still a draft and has not been merged into `main`.

## Latest verified PR-branch build

- GitHub Actions [run #361](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/53153601040), for branch commit `02a78ef9fe3e75a0f682cbcde0b0f07ea1fe2803`, completed successfully on 2027-01-01. The build job completed all 17 reported steps, including the NeoMod core self-test step, Android `:app:assembleDebug`, and artifact upload.
- Artifact [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/53153601040/artifacts/18407615958) is a 986,748-byte workflow ZIP (artifact ID 18407615958; GitHub-reported SHA-256 `0fb7ee2c061be6fd30ac494cd9f6b8abaf105c513ef5faae48453a4c5d699ad2`), expiring 2027-04-01 14:43:34 UTC. This digest is for the artifact ZIP; the APK inside has not been independently extracted and hashed here.
- The workflow at this exact commit copies `AndroidActivationDescriptorAuthenticator.kt` and `AndroidActivationDescriptorStore.kt` into the Android integration module before compilation. The Store source includes `fromContext()`; run #359 therefore confirms compilation of these sources in this build.
- This successful CI run does not establish physical-device behavior, hardware-backed Keystore protection, persistent-store recovery after process restart, or in-game mod loading. Android instrumentation tests remain pending.
- Physical-device verification on Samsung SM-A225F remains pending. Minecraft build identity and signing certificate must be freshly confirmed from the installed package before registry approval.
- PR #1 remains open as a draft and has not been merged into `main`. The legacy `.nmod` reader is separate from NCP and must not be treated as an NCP reader.
- Offline/LAN multiplayer remains planned, not implemented.

No in-game mod injection, native patching, or Minecraft modification is claimed.

### Multiplayer research update (2026-11-30)

Read-only ELF inspection of the archived Minecraft 1.26.13.1 ARM64 libraries confirmed that `libminecraftpe.so` imports PlayFab multiplayer lobby/matchmaking functions from `libPlayFabMultiplayer.so`. The PlayFab library contains cloud lobby and WebSocket/PubSub implementation strings. This does not establish local LAN discovery or offline hosting. NeoCraft will keep cloud lobby integration, local network discovery, and Bedrock game transport/hosting as separate concerns. Offline/LAN remains unimplemented pending protocol and device validation.

### Activation snapshot status (2026-12-12)

`NcpActivationSnapshotBuilder` is implemented on the PR branch. It copies the dependency-first verified package plan into a unique staging directory, rechecks streamed file sizes and SHA-256 digests, compares the exact installed-package inventory, rejects symbolic links, writes a deterministic manifest, and publishes atomically. Its self-test covers exact-byte copying, dependency-first ordering, changed payload rejection, unlisted-file rejection, and symbolic-link rejection.

`NcpActivationSnapshotVerifier` is now added as a separate read-back check. It parses the published manifest, validates record structure and ordering, checks canonical relative paths and duplicate records, compares the full on-disk inventory, and recomputes every payload size and SHA-256 before a future runtime hand-off. Four verifier scenarios have been added to the existing snapshot self-test: intact snapshot acceptance, changed payload rejection, unlisted file rejection, and traversal rejection. The verifier scenarios are included in the NeoMod core self-test step. The successful run #361 confirms that this self-test step completed, but it does not replace Android instrumentation or physical-device verification.

The builder and verifier remain data-integrity components only. They do not activate mods, execute package code, establish Minecraft content compatibility, or modify Minecraft. Physical-device verification and independent PackageManager versionCode/signature confirmation remain pending.
