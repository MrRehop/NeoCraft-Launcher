# NeoCraft Launcher

NeoCraft is an open-source Android launcher for an already-installed Minecraft PE Patched build. The project is developing its own NeoMod package system. Offline/LAN support is a future goal, not a current feature.

## Source and build

The Stage 9 source snapshot is available as [`NeoCraft-NeoMod-Stage9-clean.zip`](./NeoCraft-NeoMod-Stage9-clean.zip). The Android GitHub Actions workflow extracts that snapshot and applies the integration sources in [`patches/`](./patches).

The current NCP implementation and Android picker are being developed in [Pull Request #1](https://github.com/MrRehop/NeoCraft-Launcher/pull/1), branch `feature/ncp-package-reader`. The PR is still a draft and has not been merged into `main`.

## Latest verified PR-branch build

- GitHub Actions [run #306](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/48571997955), branch-head commit `2b5e1a0e4aadb3cc706aa7ee6dd7aa3643c29cc2`, completed successfully on 2026-12-10. The job passed the NeoMod core self-test step, Android `:app:assembleDebug`, and artifact upload.
- Artifact [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/48571997955/artifacts/16418416996) is a 970,376-byte workflow ZIP (artifact ID 16418416996; GitHub-reported SHA-256 `4a799230b16e4d3a87ea2ef729d4cd7875fc79b8f32074f24f17d8d3c029d97a`), expiring 2027-03-10 14:46:55 UTC. This digest is for the artifact ZIP; the APK inside has not been independently extracted and hashed here.
- The successful run confirms the CI self-test step, Android debug compilation, and artifact upload. It does not establish physical-device behavior or in-game mod loading. The run summary does not expose a numeric test count.
- The activation snapshot builder is present in the build and its self-test now covers exact-byte copying, a two-package dependency-first order, changed payload rejection with staging cleanup, and symbolic-link rejection. Run #306 passed the self-test step; no claim is made here about device-level verification.
- Physical-device verification on Samsung SM-A225F remains pending. Minecraft build identity and signing certificate still require independent PackageManager/device confirmation before registry approval.
- PR #1 remains an unmerged Draft. The legacy `.nmod` reader is separate from NCP and must not be treated as an NCP reader.
- Offline/LAN multiplayer remains planned, not implemented.

No in-game mod injection, native patching, or Minecraft modification is claimed.

### Multiplayer research update (2026-11-30)

Read-only ELF inspection of the archived Minecraft 1.26.13.1 ARM64 libraries confirmed that `libminecraftpe.so` imports PlayFab multiplayer lobby/matchmaking functions from `libPlayFabMultiplayer.so`. The PlayFab library contains cloud lobby and WebSocket/PubSub implementation strings. This does not establish local LAN discovery or offline hosting. NeoCraft will keep cloud lobby integration, local network discovery, and Bedrock game transport/hosting as separate concerns. Offline/LAN remains unimplemented pending protocol and device validation.

### Activation snapshot status (2026-12-12)

`NcpActivationSnapshotBuilder` is implemented on the PR branch. It copies the dependency-first verified package plan into a unique staging directory, rechecks streamed file sizes and SHA-256 digests, compares the exact installed-package inventory, rejects symbolic links, writes a deterministic manifest, and publishes atomically. Its self-test covers exact-byte copying, dependency-first ordering, changed payload rejection, unlisted-file rejection, and symbolic-link rejection.

`NcpActivationSnapshotVerifier` is now added as a separate read-back check. It parses the published manifest, validates record structure and ordering, checks canonical relative paths and duplicate records, compares the full on-disk inventory, and recomputes every payload size and SHA-256 before a future runtime hand-off. Four verifier scenarios have been added to the existing snapshot self-test: intact snapshot acceptance, changed payload rejection, unlisted file rejection, and traversal rejection. The CI run for this verifier change is [run #48988019958](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/48988019958) and is still in progress; no test pass or new APK is claimed yet.

The builder and verifier remain data-integrity components only. They do not activate mods, execute package code, establish Minecraft content compatibility, or modify Minecraft. Physical-device verification and independent PackageManager versionCode/signature confirmation remain pending.
