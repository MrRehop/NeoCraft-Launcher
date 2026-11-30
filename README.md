# NeoCraft Launcher

NeoCraft is an open-source Android launcher for an already-installed Minecraft PE Patched build. The project is developing its own NeoMod package system. Offline/LAN support is a future goal, not a current feature.

## Source and build

The Stage 9 source snapshot is available as [`NeoCraft-NeoMod-Stage9-clean.zip`](./NeoCraft-NeoMod-Stage9-clean.zip). The Android GitHub Actions workflow extracts that snapshot and applies the integration sources in [`patches/`](./patches).

The current NCP implementation and Android picker are being developed in [Pull Request #1](https://github.com/MrRehop/NeoCraft-Launcher/pull/1), branch `feature/ncp-package-reader`. The PR is still a draft and has not been merged into `main`.

## Latest verified PR-branch build

- GitHub Actions [run #259](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46443201137), commit `83fb6df73fb286c33298acd6558502a5f2ee41b8`, completed successfully on 2026-11-30.
- The workflow log confirms **172/172 self-test cases passed**. Base JVM suites 48/48; NCP manifest 14/14; version range 12/12; package reader 12/12; package store 10/10; dependency resolver 18/18; installed-package plan 7/7; profile snapshot/game-build matcher 13/13; profile store 18/18; profile composer 8/8; profile ID generator 7/7; profile revalidator 5/5.
- Android `:app:assembleDebug` and artifact upload succeeded. Artifact [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46443201137/artifacts/15390432567) is a 961,197-byte workflow ZIP; SHA-256: `0880f663e65f751f0d598a34495c25ad4150812d7bf79028185e96791cc4075c`. It expires 2027-02-28 14:49:11 UTC.
- The ZIP contains `app-debug.apk` (968,188 bytes), SHA-256 `fd366c82eb372c3678327c7fa4e6d316dff804511f4bf72d3b17c0c0dc386bb4`. The APK was extracted from the downloaded workflow artifact, its digest was recomputed, and its DEX files contain `NcpProfileRevalidator`.
- Run #259 includes saved-profile revalidation: it reads the saved metadata, rebuilds the dependency plan from the current integrity-checked package store, then checks the saved plan and exact current Minecraft package/versionCode/APK SHA-256. Five new revalidator tests passed. This is a point-in-time validation API, not an activation token.
- Run #259 also includes the profile-ID generator/interpolation fixes, non-overwriting `NcpProfileStore.create()`, the `Files.createLink()` no-replace publication path, and its filesystem regression test.
- The Android profile and NCP interfaces remain data-only. Stored packages are not activated or loaded into Minecraft.
- The current Debug APK is from the unmerged `feature/ncp-package-reader` branch. Physical-device verification remains pending.

## Current implementation boundaries

- Minecraft package discovery, identity diagnostics, and launch-intent handoff are implemented.
- The reviewed Minecraft build allow-list is intentionally empty. Discovering or launching a game does not establish NeoMod compatibility.
- Minecraft PE Patched 1.26.13.1 remains an unreviewed candidate. The archived APK SHA-256 matches the device diagnostic (`6a50dea2…d8a916`). Static DEX analysis confirmed that `MainActivity.onCreate` calls `Patches.patch(Context)`, which edits Minecraft's private `external_servers.txt` and `options.txt`; this is a server-list/options patch, not a NeoMod runtime. The ARM64 library is linked to PlayFab multiplayer APIs. Two static-review records conflict on whether `libminecraftpe.so` directly imports common POSIX socket functions; that socket-symbol result remains unresolved. Neither symbol presence nor absence proves LAN discovery or offline hosting. A separate signature-metadata override component is present, but its execution is not established. See [the build and patch review](./docs/MINECRAFT_BUILD_1_26_13_1.md). No runtime compatibility probe has passed.
- NCP v1 manifest decoding, read-only ZIP validation, ZIP metadata checks, and a transactional data-only package store are implemented on the PR branch and pass the listed CI tests.
- The Android NCP screen provides read-only validation, explicit data-only installation into NeoCraft private storage, listing, and uninstall. Stored packages are not activated or loaded into Minecraft.
- `NcpProfileRevalidator` is a core preflight API: it rebuilds a saved profile's dependency plan from the current integrity-checked store and checks the current Minecraft identity. Its five tests passed in run #259; it is not wired to activation UI and does not activate content.
- The 18-case Profile Store suite, 13 snapshot/matcher cases, and five new profile-revalidation cases passed in run #259. Profile revalidation remains a core API and is not yet wired to an activation UI.
- The legacy `.nmod` reader is separate from NCP and must not be treated as an NCP reader.
- Offline/LAN multiplayer remains planned, not implemented.

No in-game mod injection, native patching, or Minecraft modification is claimed.


- The latest verified APK is run #259 (commit `83fb6df73fb286c33298acd6558502a5f2ee41b8`). It includes the new saved-profile revalidation core API and five tests. Physical-device verification is pending; profile editing and activation remain unimplemented.


### Multiplayer research update (2026-11-30)

Read-only ELF inspection of the archived Minecraft 1.26.13.1 ARM64 libraries confirmed that `libminecraftpe.so` imports PlayFab multiplayer lobby/matchmaking functions from `libPlayFabMultiplayer.so`. The PlayFab library contains cloud lobby and WebSocket/PubSub implementation strings. This does not establish local LAN discovery or offline hosting. NeoCraft will keep cloud lobby integration, local network discovery, and Bedrock game transport/hosting as separate concerns. Offline/LAN remains unimplemented pending protocol and device validation.
