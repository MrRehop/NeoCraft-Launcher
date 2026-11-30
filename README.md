# NeoCraft Launcher

NeoCraft is an open-source Android launcher for an already-installed Minecraft PE Patched build. The project is developing its own NeoMod package system. Offline/LAN support is a future goal, not a current feature.

## Source and build

The Stage 9 source snapshot is available as [`NeoCraft-NeoMod-Stage9-clean.zip`](./NeoCraft-NeoMod-Stage9-clean.zip). The Android GitHub Actions workflow extracts that snapshot and applies the integration sources in [`patches/`](./patches).

The current NCP implementation and Android picker are being developed in [Pull Request #1](https://github.com/MrRehop/NeoCraft-Launcher/pull/1), branch `feature/ncp-package-reader`. The PR is still a draft and has not been merged into `main`.

## Latest verified PR-branch build

- GitHub Actions [run #255](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46358379770), commit `521342d687f0264740652a1b5137e849c7aac875`, completed successfully on 2026-11-30.
- The workflow log confirms **167/167 self-test cases passed**. The four base JVM suites total 48/48 (NeoMod core 14, legacy package reader 14, package manager 11, game-build identity 9). NCP manifest 14/14; version range 12/12; package reader 12/12; package store 10/10; dependency resolver 18/18; installed-package plan 7/7; profile snapshot/game-build matcher 13/13; profile store 18/18; profile composer 8/8; profile ID generator 7/7.
- Android `:app:assembleDebug` and artifact upload succeeded. Artifact [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46358379770/artifacts/15349566194) is a 960,621-byte workflow ZIP; SHA-256: `9bc2774b77dcab6f4236f8c7c9879139fa4c5deef0a35a38ed1dda97e49d9079`. It expires 2027-02-28 05:15:38 UTC.
- The ZIP contains `app-debug.apk` (967,596 bytes), SHA-256 `9b766abe837cd3b4b865e600803c3bf010ce71157472a42351e8f7a40a399e57`. The APK was extracted from the downloaded workflow artifact and its hash was independently recomputed in the working container.
- Run #255 includes the profile-ID generator/interpolation fixes, non-overwriting `NcpProfileStore.create()`, the `Files.createLink()` no-replace publication path, and the filesystem regression test. These changes are CI-verified and compile into the APK; physical-device testing remains pending.
- A minimal [Hello World NCP sample](./examples/hello-world.ncp) is included for device testing.
- The Android NCP screen provides read-only validation, explicit data-only installation into NeoCraft private storage, listing, and uninstall. Stored packages are not activated or loaded into Minecraft.
- The Android profile browser lists structurally valid saved profiles, displays stored metadata, and supports confirmation-based deletion of only the selected `.ncp-profile` file.
- The Android UI creates metadata-only profiles from integrity-checked installed NCP packages, resolves mandatory dependencies, rechecks Minecraft identity, and refuses duplicate profile IDs. It does not activate packages or modify Minecraft.
- The current Debug APK is from the unmerged `feature/ncp-package-reader` branch. Physical-device verification is still pending.

## Current implementation boundaries

- Minecraft package discovery, identity diagnostics, and launch-intent handoff are implemented.
- The reviewed Minecraft build allow-list is intentionally empty. Discovering or launching a game does not establish NeoMod compatibility.
- Minecraft PE Patched 1.26.13.1 remains an unreviewed candidate. The archived APK SHA-256 matches the device diagnostic (`6a50dea2…d8a916`). Static DEX analysis confirmed that `MainActivity.onCreate` calls `Patches.patch(Context)`, which edits Minecraft's private `external_servers.txt` and `options.txt`; this is a server-list/options patch, not a NeoMod runtime. The ARM64 library is linked to PlayFab multiplayer APIs. Two static-review records conflict on whether `libminecraftpe.so` directly imports common POSIX socket functions; that socket-symbol result remains unresolved. Neither symbol presence nor absence proves LAN discovery or offline hosting. A separate signature-metadata override component is present, but its execution is not established. See [the build and patch review](./docs/MINECRAFT_BUILD_1_26_13_1.md). No runtime compatibility probe has passed.
- NCP v1 manifest decoding, read-only ZIP validation, ZIP metadata checks, and a transactional data-only package store are implemented on the PR branch and pass the listed CI tests.
- The Android NCP screen provides read-only validation, explicit data-only installation into NeoCraft private storage, listing, and uninstall. Stored packages are not activated or loaded into Minecraft.
- Run #208 historically passed 16 profile-store cases; the current 18-case Profile Store suite, including the concurrent-create and no-replace filesystem regressions, passed in run #255.
- The legacy `.nmod` reader is separate from NCP and must not be treated as an NCP reader.
- Offline/LAN multiplayer remains planned, not implemented.

No in-game mod injection, native patching, or Minecraft modification is claimed.


- The latest verified APK is run #255 (commit `521342d687f0264740652a1b5137e849c7aac875`). It includes the profile-ID generator, non-overwriting profile creation, and no-replace file publication. Profile editing and activation remain unimplemented; physical-device verification is pending.


### Multiplayer research update (2026-11-30)

Read-only ELF inspection of the archived Minecraft 1.26.13.1 ARM64 libraries confirmed that `libminecraftpe.so` imports PlayFab multiplayer lobby/matchmaking functions from `libPlayFabMultiplayer.so`. The PlayFab library contains cloud lobby and WebSocket/PubSub implementation strings. This does not establish local LAN discovery or offline hosting. NeoCraft will keep cloud lobby integration, local network discovery, and Bedrock game transport/hosting as separate concerns. Offline/LAN remains unimplemented pending protocol and device validation.
