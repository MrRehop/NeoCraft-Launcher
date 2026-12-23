# Android device testing

## Newest verified CI artifact (checked 2026-12-23)

GitHub Actions run [#339](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/50639198510) completed successfully for branch `feature/ncp-package-reader`, head commit `44bc900371fa6f9dedd911a2a616eefb4c7d1390`. The `build-debug-apk` job completed NeoMod core self-tests, `:app:assembleDebug`, and artifact upload.

The uploaded artifact is [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/50639198510/artifacts/17371621548), 983,806 bytes. GitHub reports artifact ZIP SHA-256 `d38b41283395a54c23ea9b03fa1fa928150c5acefda470115c84c37792fe9d41`; it expires 2027-03-20 14:44:25 UTC. This is the artifact ZIP digest, not the extracted APK digest. The APK was not downloaded and independently re-hashed in this check.

The job explicitly applies several source changes after checkout, including shared JSON parser resource limits, an Android module dependency fix, and a reviewed build registry/launcher UI patch. Therefore run #339 proves that this workflow can assemble an APK from its checkout plus those workflow-applied changes; it does **not** prove that a plain checkout of the branch builds identically without the workflow patch steps. These steps should be moved into tracked source files or replaced by a reproducible, versioned build input before claiming a clean checkout is independently buildable.

This run confirms CI compilation and packaging only. It does not confirm installation on Samsung SM-A225F, launch behavior on that device, NeoMod activation, or offline/LAN multiplayer. The artifact link is time-limited by GitHub and is not a permanent release.

## Latest branch-head CI build (checked 2026-12-06)

The current branch head `3a333f8314d0e86f350e1141b898299e84546887` was built successfully by [run #293](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47608030076). The single `build-debug-apk` job completed all steps, including NeoMod core self-tests, Android `:app:assembleDebug`, and artifact upload. The exact self-test count is not exposed in the returned job summary.

The [neocraft-debug-apk artifact](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47608030076/artifacts/15970175883) is 963,741 bytes; GitHub reports SHA-256 `bbbbbc88903b448fb0aa06a9577891538ad0e154b51872b66030a417a83b32e6`. It expires 2027-03-06 04:24:08 UTC. This is the workflow ZIP digest; the archive was not downloaded and independently hashed in this run, so no extracted APK hash is asserted.

Run #293 builds the current documentation-only branch-head commit. Its Android source snapshot is unchanged from the preceding run #292. It confirms CI compilation and packaging, not physical-device behavior or mod activation. PR #1 remains a Draft and is not merged into `main`.


## Newer CI artifact (checked 2026-12-04)

The branch snapshot at `ea2b7c58a4a77742520f102733cfa3d600620df9` was built successfully by [run #280](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47126804450). The downloaded [artifact ZIP](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/47126804450/artifacts/15733816180) is 963,740 bytes; GitHub's SHA-256 and the locally recomputed SHA-256 both equal `349a0515d833d12281ce03a817256d4cbbfee2e49677fbc2b2c47ef3749e4824`. It contains `app-debug.apk` (970,744 bytes), whose extracted SHA-256 is `a88b4f75df078620c22d38f08d91afb888f990975e542fb66ce7ccee36710096`. The artifact expires 2027-03-03 14:27:05 UTC.

Run #280's `build-debug-apk` job completed successfully, including core self-tests, `:app:assembleDebug`, and artifact upload. Its returned job summary does not provide an exact self-test count. The APK is CI-verified only; physical-device verification remains pending. See [BUILD_280_VERIFICATION_2026-12-04.md](BUILD_280_VERIFICATION_2026-12-04.md) for the verification record.


## Branch-head verification (checked 2026-12-03)

PR #1 remains open and in Draft state. The current branch head `7dd6cdb8bab526270971e2885a836f23eba6c773` was built successfully by run #276 on 2026-12-02. Its build job completed the NeoMod core self-tests, Android `:app:assembleDebug`, and artifact upload.

The Android source change in this range adds a **Повторно проверить профиль** action to the saved-profile detail dialog; it invokes the existing point-in-time profile revalidator and does not activate packages. GitHub Actions run #276 completed successfully on 2026-12-02 for the current branch head. The self-test step, Android `:app:assembleDebug`, and APK artifact upload all succeeded. The artifact is available below. The new profile-revalidation button still needs physical-device verification on the Samsung SM-A225F. PR #1 remains a Draft and is not merged into `main`.

## Current PR-branch build

- [GitHub Actions run #276](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46902125292) — successful build of current branch head `7dd6cdb8bab526270971e2885a836f23eba6c773`.
- Artifact: [neocraft-debug-apk](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46902125292/artifacts/15614989651), ZIP size 963,740 bytes, SHA-256 `6a2b32ff0f372bd593cb4f2cb554109420034a13eb0491e3b8f2134f42a1a58d`; artifact ID 15614989651; expires 2027-03-02 14:24:03 UTC. Extracted `app-debug.apk`: 970,744 bytes, SHA-256 `f129deaf567133872036194c9cfe68d1894923fe7d9e4a939fa305ff1e95bcf9`.
- The run's job summary confirms successful completion of NeoMod core self-tests, Android `:app:assembleDebug`, and artifact upload. The exact test count is not asserted here because the latest job summary did not expose the test output lines. The downloaded APK archive was extracted and its SHA-256 independently computed in the working container.
- This build includes the Android **Повторно проверить профиль** action added in commit `1c91f9fefc70b809c005ac5dd4c7034be278f6e4`. The button runs a point-in-time preflight only; it does not activate or load NCP content. Physical-device verification is pending.
- Earlier [run #259](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46443201137) on 2026-11-30 passed 172/172 self-test cases and built the previous Android source revision. Its artifact hashes are retained in the history below only as a prior baseline.
- PR #1 remains a Draft and has not been merged into `main`.

## Install on the Samsung Android device

1. Open the verified run #293 link above. This APK includes the saved-profile revalidation button in the profile detail dialog; physical-device testing of that button is still required.
2. In **Artifacts**, download `neocraft-debug-apk`.
3. Extract `app-debug.apk` from the downloaded ZIP.
4. Tap the APK and allow installation for the file manager/browser if Android requests it.
5. Install and open **NeoCraft Launcher**.

Do not uninstall, replace, or modify Minecraft PE Patched. If Android refuses to update NeoCraft because the signing certificate differs from an older debug build, remove only the old NeoCraft app and install the new debug APK; this may clear NeoCraft's local data.

## Test Minecraft discovery and launch

1. Tap **Проверить Minecraft**.
2. Confirm the displayed package is `com.mojang.minecraftpe`.
3. If found, tap **Запустить Minecraft**.
4. Confirm Minecraft opens normally.

An earlier physical-device test on 2026-11-15 confirmed Minecraft discovery and launch-intent handoff on an earlier build. The current run #293 APK has not been tested on the physical device. Launching the game does not prove NeoMod runtime compatibility.

## Test the NCP picker and package store

Download the safe [Hello World sample NCP package](https://raw.githubusercontent.com/MrRehop/NeoCraft-Launcher/feature/ncp-package-reader/examples/hello-world.ncp) to the phone first. It contains only a five-byte text payload and no executable code.

### Read-only validation

1. Tap **Проверить NCP-пакет**.
2. Select a trusted `.ncp` file using Android's document picker.
3. For a valid NCP v1 package, NeoCraft should display its name, ID, version, number of verified payload files, and archive size.
4. For an invalid or unsupported archive, NeoCraft should show a rejection reason.
5. Repeat with a file larger than 128 MiB; the import staging step should reject it before NCP validation.

### Data-only installation and management (CI compile-verified; physical-device verification pending)

1. Tap **Установить NCP (только данные)** and select the Hello World sample.
2. A successful installation should display the package name, ID, version, verified file count, and confirm that activation was not performed.
3. Tap **Управление NCP-пакетами**. The package should appear in the list as stored data, not as an active Minecraft mod.
4. Select the sample and confirm uninstall. Only the selected package version should be removed from NeoCraft's private storage.
5. Attempt to install the same package version again while it is already stored; the store should reject the duplicate without damaging the existing copy.

The picker stages the selected document in NeoCraft's private cache with a 128 MiB streaming cap. Validation and store operations run in the background. Installation extracts verified data into NeoCraft's private `files/neomod/ncp-store/packages` directory and rechecks the inventory and SHA-256 digests before commit. Package scripts, native libraries, and other executable content are not run or loaded into Minecraft. This is data storage only; it does not establish publisher authenticity, runtime isolation, or game compatibility.

## Profile snapshot, profile store, and composer tests (host CI only)

The branch includes 13 profile snapshot/game-build matcher cases, 18 profile-store cases, 8 profile-composer cases, and 5 profile-revalidator cases. Run #259 passed all 44 cases across these four profile suites (13 + 18 + 8 + 5).

Coverage in the current source includes:
- snapshot validation: ID/name/game identity/fingerprint, required resolved dependencies, dependency-first ordering, and duplicate requests;
- game-build matching: exact package name, PackageManager versionCode, and APK SHA-256 match, plus explicit rejection of mismatches or malformed current identity;
- profile storage: save/load, atomic replacement, invalid snapshot rejection, plan mismatch, corrupt/oversized record rejection, symlink rejection (including replaced profile-root symlink), scoped delete, and unsafe ID rejection.

The profile-store load path validates the saved profile against the resolved package plan and current game identity. Run #259 also includes `NcpProfileRevalidator`, which rebuilds the dependency plan from the integrity-checked package store and checks the saved Minecraft identity; it is a core preflight API, not an activation UI. The profile-creation UI and read-only profile browser/metadata deletion are present in the CI-built source tree. Physical-device verification remains pending. Profile editing and activation remain unimplemented.

## Read-only NeoMod profile browser and metadata deletion (CI compile-verified; physical-device testing pending)

1. Open **Профили NeoMod (просмотр)**.
2. Confirm that saved profiles appear with their display name, ID, saved Minecraft versionCode, and resolved package count.
3. Select a profile and inspect its saved package list and recorded game fingerprint.
4. In the details dialog, tap **Удалить профиль**. Choose **Отмена** once to verify that cancellation leaves the profile intact.
5. Reopen the same profile, tap **Удалить профиль**, then confirm **Удалить**.
6. Confirm the profile disappears from the list. The UI should state that only profile metadata was removed; installed NCP package data and Minecraft files are not modified.

The profile list and initial detail view call `listProfiles()` and `inspect()`, so opening a profile alone performs structural metadata validation only. The detail dialog also exposes **Повторно проверить профиль**; this starts a separate point-in-time preflight described below. Deletion calls `NcpProfileStore.delete(profileId)` after an explicit confirmation. It removes one `.ncp-profile` metadata file and does not uninstall referenced NCP packages or modify Minecraft. Profile creation and package selection are handled by the separate profile-creation action described below; profile editing and activation are not implemented.

## Create a NeoMod profile (CI compile-verified; physical-device verification pending)

The profile-creation action, profile-ID generator/interpolation fixes, and non-overwriting store creation path are included in the latest verified run #259. The seven profile-ID tests and 18 profile-store tests passed in that run:

1. Install at least one trusted NCP package using **Установить NCP (только данные)**.
2. Tap **Создать профиль NeoMod**. NeoCraft rechecks the installed Minecraft package and requires a readable SHA-256 digest for `base.apk`.
3. Select one installed version per package ID. Mandatory dependencies are resolved automatically from a fresh integrity-checked package-store listing; optional dependencies are not auto-selected.
4. Enter a display name and tap **Создать**.
5. Open **Профили NeoMod (просмотр)** and inspect the saved snapshot. Confirm that its requested packages, dependency-first resolved list, Minecraft versionCode, and base.apk fingerprint are recorded.
6. Confirm that profile creation only saves a `.ncp-profile` metadata file. It does not activate packages, execute package content, or modify Minecraft.

The current UI supplies NeoMod API version `1.0.0`. If the installed game identity or base.apk digest cannot be read, creation must fail rather than saving an incomplete target identity. If a requested package version is no longer installed or a mandatory dependency cannot be resolved, creation must fail without saving a profile.

## Saved-profile revalidation (Android UI; point-in-time preflight)

The profile detail dialog in the run #267 APK includes **Повторно проверить профиль**. Use it after installing or uninstalling NCP packages, or after Minecraft has been updated:

1. Open **Профили NeoMod (просмотр)**.
2. Select the saved profile.
3. Tap **Повторно проверить профиль**.
4. Wait for NeoCraft to re-read the installed Minecraft identity and NCP package store.
5. On success, inspect the reported Minecraft package/versionCode/base.apk SHA-256 and the dependency-first package list. On failure, read the validation error; do not treat the saved profile as eligible for any future activation.

The UI calls `NcpProfileRevalidator.revalidate(profileId, profileStore, packageStore, currentBuild)`. It:
1. Reads the saved profile's structurally validated metadata.
2. Re-reads the NCP package store and verifies installed payload hashes.
3. Rebuilds the dependency-first plan from the saved requested package ranges and NeoMod API version.
4. Compares the saved resolved package list and saved Minecraft package name, PackageManager versionCode, and base.apk SHA-256 with the current values read from Android.

The five core self-tests cover exact-plan success, missing mandatory dependency rejection, changed selected-version rejection, modified payload rejection, and current-game version mismatch rejection.

**Important:** a successful check is only a point-in-time profile/package-integrity result. It is not a Minecraft runtime compatibility test, an activation token, or proof that files remain unchanged after the check. It does not execute package content or load mods into Minecraft. NeoMod runtime compatibility remains unconfirmed, and activation remains unimplemented. Physical-device verification of this new button is pending.

## Collect Minecraft diagnostics

1. Tap **Проверить Minecraft** and wait for the background inspection.
2. Tap **Скопировать диагностику**.
3. Review the text and paste the report into the NeoCraft development conversation.

The reviewed game-build allow-list remains intentionally empty. The archived APK file was independently hashed and parsed: SHA-256 6a50dea2136f8620a6d72a00f9b117f87dc1dd3f4839b8363c520d8e79d8a916; manifest package com.mojang.minecraftpe, versionName 1.26.13.1, versionCode 972601301; signer certificate fingerprint from APK v2/v3 block b369922ee3e720f359b9eec13af554dc87a0ec09f3ac49e7e123bc94fb985890. The Stage10 device-evidence archive also contains a user-provided NeoCraft diagnostic report dated 2026-11-15 that records PackageManager versionCode 972601301 and the same signer/base.apk digests. It has not been freshly re-collected in this run. The separately mentioned number 792601301 does not match the manifest or that prior report and remains unverified. No NeoMod runtime probe has passed.

## Static review of Minecraft PE Patched 1.26.13.1

The archived APK was independently hashed and its DEX files were statically inspected on 2026-11-29. The full call-path findings and limits are recorded in [MINECRAFT_BUILD_1_26_13_1.md](MINECRAFT_BUILD_1_26_13_1.md).

The confirmed `Patches.patch(Context)` call edits files under Minecraft's own private data directory. NeoCraft's separate app context does not grant access to that directory. Do not attempt to copy the same file-writing logic into the launcher and assume it can change Minecraft's private files.

The reviewed-build allow-list remains empty. Static DEX findings do not establish mod loading, NeoMod compatibility, or LAN support. No native hook or runtime probe has been approved.

## Privacy and safety

Do not share passwords, GitHub tokens, signing keystores, or private keys. Do not install untrusted NCP packages. NCP validation is not publisher authentication and does not establish that a package is safe or compatible.

## Uploaded screen recording review (2026-12-02; capture date/build not identified)

A 51.46-second user-provided screen recording was reviewed on 2026-12-02. The recording's capture date and NeoCraft APK build identifier are not visible, so it cannot be attributed to run #267.

Visible observations:
- NeoCraft reports Minecraft as found, version name `1.26.13.1`, and Android PackageManager `versionCode 972601301`.
- The displayed signer-certificate SHA-256 is `b369922ee3e720f359b9eec13af554dc87a0ec09f3ac49e7e123bc94fb985890`.
- The app correctly displays compatibility as **not confirmed**, with the reason that no reviewed build record matches the package name and versionCode.
- Profile creation is rejected because no verified NCP package is installed. The profile list is empty, and the NCP private store reports no packages.
- The Android document picker shows no files available; no NCP package is selected or installed in this recording.

Limits:
- The recording does not show the installed `base.apk` SHA-256, a NeoCraft build ID, or a completed NCP installation.
- It does not reach a saved-profile detail dialog, so it does not test **Повторно проверить профиль**.
- It does not demonstrate mod activation, in-game content loading, offline hosting, or LAN discovery.

Next device test: install the verified run #293 APK, download the safe Hello World NCP sample, install it as data-only, create a profile, reopen that profile, and test **Повторно проверить профиль**. Record the result and fresh Minecraft diagnostic output separately.

