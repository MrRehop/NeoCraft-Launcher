# NeoCraft Launcher

NeoCraft is an open-source Android launcher project for Minecraft PE Patched, with the NeoMod modification system and planned offline/LAN support.

## Source snapshot and build

The Stage 9 source snapshot is available in [`NeoCraft-NeoMod-Stage9-clean.zip`](./NeoCraft-NeoMod-Stage9-clean.zip). The Android workflow extracts it and applies the reviewed integration patches from [`patches/`](./patches).

The repository-level GitHub Actions workflow at [`.github/workflows/android-apk.yml`](./.github/workflows/android-apk.yml) builds a debug APK and uploads it as the `neocraft-debug-apk` artifact.

## Current verified status

- Latest successful Android debug build verified in this review: [workflow run #77](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/43892333754), completed on 2026-11-16 at 15:05 UTC.
- Run #77 used head commit [`994af066f53e655ac60962bf57941b11299f39ec`](https://github.com/MrRehop/NeoCraft-Launcher/commit/994af066f53e655ac60962bf57941b11299f39ec) on `main`. The job completed its 13 listed steps, including NeoMod core self-tests, `:app:assembleDebug`, and APK artifact upload.
- Run #77 uploaded `neocraft-debug-apk`, artifact ID `14236579395`, ZIP size 886,437 bytes, SHA-256 `3bde087c98e40b58f733fd44bbb4fe314ac29fba171183106aebe84232ab24bb`. The artifact was reported unexpired when checked on 2026-12-29; its recorded expiry is 2027-02-14 at 15:03 UTC.
- This is the ZIP artifact digest. The APK inside was not independently extracted or hashed in this review.
- The APK manifest and on-device installation status were not re-verified in this review.
- An earlier physical-device test on 2026-11-15 reported successful Minecraft discovery and launch-intent handoff. Run #77 itself has not been retested on a physical device.
- The reviewed game-build allow-list is intentionally empty. Detecting or launching Minecraft does not mean NeoMod compatibility is confirmed.
- Device evidence for the candidate Minecraft PE Patched build 1.26.13.1 (`com.mojang.minecraftpe`, candidate versionCode `972601301`) is recorded in [the candidate build evidence report](./docs/evidence/minecraft-pe-patched-1.26.13.1.md). This is identity/structure evidence only; it is not a compatibility approval. The separate UI number `792601301` is not confirmed as Android versionCode.
- NCP v1 manifest decoding is implemented and self-tested. ZIP package inspection and payload inventory/hash verification remain pending. No in-game mod injection or resource loading is claimed.
- Offline/LAN multiplayer remains planned, not implemented.

## Device test

See [`docs/DEVICE_TESTING.md`](./docs/DEVICE_TESTING.md) for downloading a debug artifact, installing it on Android, and sending the diagnostic report back for review.
