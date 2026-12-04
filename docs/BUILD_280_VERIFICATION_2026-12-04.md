# Run 280 APK verification (2026-12-04)

## Source snapshot

- Repository: `MrRehop/NeoCraft-Launcher`
- Branch: `feature/ncp-package-reader`
- Commit: `ea2b7c58a4a77742520f102733cfa3d600620df9`
- Workflow run: [#280](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47126804450)
- Workflow result: completed successfully.
- Job: `build-debug-apk`, completed successfully. All 13 listed build/test/upload steps completed successfully, including NeoMod core self-tests, Android `:app:assembleDebug`, and artifact upload.

## Downloaded artifact verification

Artifact: [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47126804450/artifacts/15733816180)

- Artifact ID: `15733816180`
- ZIP size reported by GitHub: 963,740 bytes
- ZIP SHA-256 reported by GitHub: `349a0515d833d12281ce03a817256d4cbbfee2e49677fbc2b2c47ef3749e4824`
- ZIP SHA-256 independently recomputed after download: identical.
- Archive contents: one file, `app-debug.apk`, 970,744 bytes.
- Extracted APK SHA-256: `a88b4f75df078620c22d38f08d91afb888f990975e542fb66ce7ccee36710096`.
- Artifact expiration reported by GitHub: 2027-03-03 14:27:05 UTC.

The archive was downloaded from the GitHub Actions artifact endpoint, its SHA-256 was recomputed locally, and the ZIP listing and extracted APK size/hash were checked. This confirms artifact integrity, not installation or runtime behavior.

## Scope and limitations

- Run #280 is a successful CI build of the documented branch snapshot. The run summary does not expose an exact self-test case count; do not carry forward the 172/172 count from older run #267.
- The current implementation remains data-only for NCP packages. The profile revalidator is a point-in-time preflight; it does not activate packages or load them into Minecraft.
- Physical-device verification of NCP import, profile creation, and the **Повторно проверить профиль** action on Samsung SM-A225F remains pending.
- `ReviewedGameBuilds` remains intentionally empty. Minecraft PE Patched 1.26.13.1 has not passed a version-specific runtime compatibility probe.
- Offline/LAN hosting and discovery remain unimplemented.
- PR #1 remains a Draft and is not merged into `main`.

## Next device check

Install this run's APK, import the repository's safe Hello World NCP as data-only, create a profile, reopen it, and run **Повторно проверить профиль**. Capture the app build identifier and the full result so the device evidence can be tied to this exact artifact.
