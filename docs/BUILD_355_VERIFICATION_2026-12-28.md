# Build 355 verification — 2026-12-28

## Result

GitHub Actions run [#355](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/52121428065) completed successfully on 2026-12-27 for branch `feature/ncp-package-reader`, head commit `08412908f5ecdd025166b42740cfc4b2b45dd327`.

The `build-debug-apk` job completed all 13 main steps, including:

- checkout of the branch;
- extraction of `NeoCraft-NeoMod-Stage9-clean.zip`;
- workflow-applied source patches;
- NeoMod core self-tests;
- Android `:app:assembleDebug`;
- APK artifact upload.

This confirms that the exact commit containing the `AndroidActivationDescriptorStore.fromContext(context)` source compiled in this CI run.

## Artifact

- Name: `neocraft-debug-apk`
- Artifact ID: `17980343194`
- ZIP size: `986748` bytes
- SHA-256 (GitHub artifact digest): `3a09581dd2d6ece285d6db10caacbef0040937c187e253fa748a65cc2f29c7df`
- Created: 2026-12-27 14:18:34 UTC
- Expires: 2027-03-27 14:16:53 UTC
- [Download artifact](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/52121428065/artifacts/17980343194)

The digest above is for the workflow ZIP. The APK was not independently extracted or hashed in this verification.

## Reproducibility limitation

The workflow does not build from a plain checkout alone. It extracts the Stage 9 archive and applies tracked patch files during the job, including the Android integration build fix, reviewed-build/UI sources, and the Android Authenticator/Store sources. Run #355 therefore verifies this workflow-defined build recipe, not an unmodified checkout build.

## What this does not prove

- Installation or launch on Samsung SM-A225F / Android 13.
- Actual Android Keystore key generation or hardware-backed key protection.
- Descriptor Store process-restart, corruption, or interruption behavior.
- NCP publisher authenticity.
- NeoMod activation inside Minecraft.
- Offline or LAN multiplayer.
- Compatibility of Minecraft PE Patched 1.26.13.1.

The Android instrumentation tests for the Keystore and descriptor store remain pending. The candidate game build must remain absent from `ReviewedGameBuilds` until the installed PackageManager identity is freshly confirmed and a harmless version-specific compatibility probe passes.
