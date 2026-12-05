# Build 286 verification record — 2026-12-05

## Source snapshot

- Repository: `MrRehop/NeoCraft-Launcher`
- Branch: `feature/ncp-package-reader`
- Commit: `6f82a6c588ea944726eb812b1f2385dcef25d19f`
- Commit message: `docs: mark conflicting POSIX import findings unconfirmed`

## GitHub Actions result

[Run #286](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47478113028) completed successfully on 2026-12-05.

The single `build-debug-apk` job completed successfully. Its steps include:
- applying the existing source snapshot and Android integration patches;
- running NeoMod core self-tests;
- building Android `:app:assembleDebug`;
- uploading the debug APK artifact.

The job summary confirms the self-test step succeeded, but does not expose an exact test count. No numerical test total is asserted here.

## Artifact metadata

- Name: `neocraft-debug-apk`
- Artifact ID: `15914477478`
- ZIP size: 963,739 bytes
- GitHub-reported SHA-256: `9de95506b6997048ad0b5db977b792812a1891ca23c768d3eaffdc9428369786`
- Expiration: 2027-03-05 04:20:24 UTC
- [Download through GitHub Actions](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47478113028/artifacts/15914477478)

The artifact has not been downloaded and independently hashed in this verification pass. No APK file size or APK SHA-256 is claimed for Run #286. The locally available APK from Run #280 is a different artifact and must not be conflated with this run.

## Scope

The source commit is a documentation-only correction: conflicting observations about POSIX socket imports in the archived Minecraft ELF are now explicitly marked unconfirmed pending reproducible reinspection. It does not add Android runtime functionality. The successful CI result confirms compilation and the configured self-test step for this source snapshot, not physical-device behavior, NeoMod activation, Minecraft compatibility, offline hosting, or LAN discovery.

## Remaining checks

1. Download Run #286 artifact and independently verify its ZIP digest and extracted APK.
2. Install the APK on Samsung SM-A225F and test discovery, safe NCP data-only installation, profile creation, and profile revalidation.
3. Keep the Minecraft reviewed-build allow-list empty until a harmless version-specific runtime probe succeeds.
