# NeoCraft Launcher

NeoCraft is an open-source Android launcher for an already-installed Minecraft PE Patched build. The project is developing its own NeoMod package system. Offline/LAN support is a future goal, not a current feature.

## Source and build

The Stage 9 source snapshot is available as [`NeoCraft-NeoMod-Stage9-clean.zip`](./NeoCraft-NeoMod-Stage9-clean.zip). The Android GitHub Actions workflow extracts that snapshot and applies the integration sources in [`patches/`](./patches).

The current NCP implementation and Android picker are being developed in [Pull Request #1](https://github.com/MrRehop/NeoCraft-Launcher/pull/1), branch `feature/ncp-package-reader`. The PR is still a draft and has not been merged into `main`.

## Latest verified PR-branch build

- GitHub Actions [run #280](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47126804450), commit `ea2b7c58a4a77742520f102733cfa3d600620df9`, completed successfully on 2026-12-03. Its `build-debug-apk` job passed all 13 listed steps, including NeoMod core self-tests, `:app:assembleDebug`, and artifact upload.
- Run #276's NeoMod core self-test step, Android `:app:assembleDebug`, and artifact upload all completed successfully. The latest job summary does not expose the exact self-test count; the earlier run #267 explicitly recorded 172/172.
- Artifact [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46902125292/artifacts/15614989651) is a 963,740-byte workflow ZIP (artifact ID 15614989651; SHA-256 `6a2b32ff0f372bd593cb4f2cb554109420034a13eb0491e3b8f2134f42a1a58d`), expiring 2027-03-02 14:24:03 UTC. I downloaded and extracted it: `app-debug.apk` is 970,744 bytes with SHA-256 `f129deaf567133872036194c9cfe68d1894923fe7d9e4a939fa305ff1e95bcf9`.
- The current APK includes the saved-profile **Повторно проверить профиль** action in the Android profile detail dialog. It invokes a point-in-time preflight that rechecks the saved dependency plan, installed NCP payload hashes, and current Minecraft identity. It does not activate packages or load them into Minecraft.
- The UI change was added in commit `1c91f9fefc70b809c005ac5dd4c7034be278f6e4`; run #266 succeeded for that code commit, and run #276 also succeeded for the subsequent documentation-only source snapshot.
- Physical-device verification of the new button remains pending. The PR is still an unmerged Draft.

## Current implementation boundaries

- Minecraft package discovery, identity diagnostics, and launch-intent handoff are implemented.
- The reviewed Minecraft build allow-list is intentionally empty. Discovering or launching a game does not establish NeoMod compatibility.
- Minecraft PE Patched 1.26.13.1 remains an unreviewed candidate. The archived APK SHA-256 matches the device diagnostic (`6a50dea2…d8a916`). Static DEX analysis confirmed that `MainActivity.onCreate` calls `Patches.patch(Context)`, which edits Minecraft's private `external_servers.txt` and `options.txt`; this is a server-list/options patch, not a NeoMod runtime. The ARM64 library is linked to PlayFab multiplayer APIs. Two static-review records conflict on whether `libminecraftpe.so` directly imports common POSIX socket functions; that socket-symbol result remains unresolved. Neither symbol presence nor absence proves LAN discovery or offline hosting. A separate signature-metadata override component is present, but its execution is not established. See [the build and patch review](./docs/MINECRAFT_BUILD_1_26_13_1.md). No runtime compatibility probe has passed.
- NCP v1 manifest decoding, read-only ZIP validation, ZIP metadata checks, and a transactional data-only package store are implemented on the PR branch and pass the listed CI tests.
- The Android NCP screen provides read-only validation, explicit data-only installation into NeoCraft private storage, listing, and uninstall. Stored packages are not activated or loaded into Minecraft.
- `NcpProfileRevalidator` is exposed through **Повторно проверить профиль** in the Android profile-detail dialog. It rebuilds a saved profile's dependency plan from the current integrity-checked store and checks the current Minecraft identity. This is a point-in-time preflight, not an activation gate; it does not activate content. The five core revalidation tests passed in runs #259 and #267, and the Android UI change is compile-verified in run #267.
- The legacy `.nmod` reader is separate from NCP and must not be treated as an NCP reader.
- Offline/LAN multiplayer remains planned, not implemented.

No in-game mod injection, native patching, or Minecraft modification is claimed.


- The latest verified APK artifact is run #276 (commit `7dd6cdb8bab526270971e2885a836f23eba6c773`), documented above. It includes the saved-profile revalidation UI action. Physical-device verification is pending; profile editing and activation remain unimplemented.


### Multiplayer research update (2026-11-30)

Read-only ELF inspection of the archived Minecraft 1.26.13.1 ARM64 libraries confirmed that `libminecraftpe.so` imports PlayFab multiplayer lobby/matchmaking functions from `libPlayFabMultiplayer.so`. The PlayFab library contains cloud lobby and WebSocket/PubSub implementation strings. This does not establish local LAN discovery or offline hosting. NeoCraft will keep cloud lobby integration, local network discovery, and Bedrock game transport/hosting as separate concerns. Offline/LAN remains unimplemented pending protocol and device validation.
