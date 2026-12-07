# NeoCraft Launcher

NeoCraft is an open-source Android launcher for an already-installed Minecraft PE Patched build. The project is developing its own NeoMod package system. Offline/LAN support is a future goal, not a current feature.

## Source and build

The Stage 9 source snapshot is available as [`NeoCraft-NeoMod-Stage9-clean.zip`](./NeoCraft-NeoMod-Stage9-clean.zip). The Android GitHub Actions workflow extracts that snapshot and applies the integration sources in [`patches/`](./patches).

The current NCP implementation and Android picker are being developed in [Pull Request #1](https://github.com/MrRehop/NeoCraft-Launcher/pull/1), branch `feature/ncp-package-reader`. The PR is still a draft and has not been merged into `main`.

## Latest verified PR-branch build

- GitHub Actions [run #293](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47608030076), branch-head commit `3a333f8314d0e86f350e1141b898299e84546887`, completed successfully on 2026-12-06. The job passed the NeoMod core self-test step, Android `:app:assembleDebug`, and artifact upload. The run is documentation-only relative to the preceding Android source snapshot; it does not introduce a new runtime feature. The job summary does not expose the exact self-test count.
- Artifact [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47608030076/artifacts/15970175883) is a 963,741-byte workflow ZIP (artifact ID 15970175883; GitHub-reported SHA-256 `bbbbbc88903b448fb0aa06a9577891538ad0e154b51872b66030a417a83b32e6`), expiring 2027-03-06 04:24:08 UTC. This is the artifact archive digest; the APK inside has not been independently extracted and hashed in this run.
- Run #293 is based on the current PR-branch head. Its successful steps include NeoMod core self-tests, Android `:app:assembleDebug`, and artifact upload. This confirms the CI workflow, not physical-device behavior or in-game mod loading.
- Physical-device verification of profile revalidation remains pending.
- PR #1 remains an unmerged Draft. The five core revalidation tests passed in runs #259 and #267, and the Android UI change is compile-verified in run #267.
- The legacy `.nmod` reader is separate from NCP and must not be treated as an NCP reader.
- Offline/LAN multiplayer remains planned, not implemented.

No in-game mod injection, native patching, or Minecraft modification is claimed.


- The latest verified CI APK artifact is run #293 (commit `3a333f8314d0e86f350e1141b898299e84546887`), documented above. This is a documentation-only successor to the source snapshot built in run #292; it does not add Android functionality. Physical-device verification is pending; profile editing and activation remain unimplemented.


### Multiplayer research update (2026-11-30)

Read-only ELF inspection of the archived Minecraft 1.26.13.1 ARM64 libraries confirmed that `libminecraftpe.so` imports PlayFab multiplayer lobby/matchmaking functions from `libPlayFabMultiplayer.so`. The PlayFab library contains cloud lobby and WebSocket/PubSub implementation strings. This does not establish local LAN discovery or offline hosting. NeoCraft will keep cloud lobby integration, local network discovery, and Bedrock game transport/hosting as separate concerns. Offline/LAN remains unimplemented pending protocol and device validation.

### Activation snapshot design status (2026-12-07)

The current design contract for a future activation snapshot is documented in [`docs/NEOMOD_ARCHITECTURE.md`](./docs/NEOMOD_ARCHITECTURE.md#17-activation-snapshot-input-contract-2026-12-07). It defines the validated profile-plan input, no-follow file handling, streamed copy with size/SHA-256 rechecks, exact staged inventory, unique publication, and cleanup on failure. This is documentation only: `NcpActivationSnapshotBuilder` is not implemented, no runtime activation is available, and the contract does not establish Minecraft content compatibility. The documentation-only commit was CI-checked successfully in [run #296](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47753823118); the latest verified APK remains run #293.
