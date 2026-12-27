# NeoMod Activation Descriptor v1

Status: **platform-neutral data model, canonical encoder, and strict decoder are implemented; the Android Keystore HMAC authenticator and AtomicFile-backed authenticated descriptor store are included in the Android integration patch and were compiled successfully by CI Run #346 (`:app:assembleDebug`). Runtime and instrumentation tests for Keystore and store behavior remain pending.** This descriptor is not an activation grant.

Last reviewed: 2026-12-27

## Purpose and trust boundary

The descriptor binds one data-only activation snapshot to the profile and game-build identity recorded when the snapshot was created. It addresses the limitation where the current snapshot verifier compares disk contents with caller-supplied in-memory `Snapshot.files` metadata.

The descriptor is an app-local integrity record. It is not a publisher signature, does not make an untrusted NCP package trusted, and does not prove Minecraft runtime compatibility.

## Implemented platform-neutral contract

The patch layer currently contains:

- `NcpActivationSnapshotDescriptor.kt`: descriptor/package data classes, structural validation, and deterministic canonical UTF-8 encoder.
- `NcpActivationSnapshotDescriptorDecoder.kt`: bounded strict UTF-8 decoder, LF-only record handling, canonical decimal parsing, schema validation, and byte-for-byte canonical re-encoding check.
- `NcpActivationSnapshotDescriptorSelfTest.kt` and `NcpActivationSnapshotDescriptorDecoderSelfTest.kt`: JVM self-test entry points wired into the Android CI workflow.

The decoder currently limits input to 64 KiB and package rows to 1–256. It rejects malformed UTF-8, CRLF, unknown header/version, malformed field counts, empty fields, non-canonical decimals, numeric overflow, non-contiguous package order, invalid model values, and any byte representation that does not exactly match the canonical encoder.

These are code-level capabilities; CI results must be checked on the corresponding workflow run. They do not imply that a descriptor is authenticated or persisted safely.

## Canonical descriptor fields

Version 1 encodes, in order:

- format marker and format version;
- `snapshotId`: canonical UUID;
- `profileId`: validated NeoMod profile identifier;
- `gamePackageName`: expected candidate `com.mojang.minecraftpe`;
- `gameVersionCode`: independently collected Android PackageManager long version code; never infer it from versionName or a UI label;
- `gameApkSha256`: lowercase SHA-256 of the installed game APK identity used by the reviewed-build policy;
- `neoModApiVersion`: explicit API version used by the resolver;
- `manifestSha256`: lowercase SHA-256 of exact canonical `snapshot.manifest` bytes;
- `packages`: ordered package ID, semantic version, and contiguous order index;
- `createdAtEpochMillis`: informational creation time, never a trust decision.

The current codec rejects duplicate package IDs, gaps or reordered indexes, malformed hashes, invalid identifiers/versions, negative timestamps, and package counts outside 1–256.

## Authentication and storage — implemented, device tests pending

Do not authenticate the descriptor with a plain hash stored beside it: an attacker able to replace both can recompute both.

The Android patch currently includes `AndroidActivationDescriptorAuthenticator.kt`, an app-installation-local HMAC-SHA-256 primitive backed by `AndroidKeyStore`, and `AndroidActivationDescriptorStore.kt`, which persists canonical descriptor bytes and the 32-byte HMAC tag together in one bounded `AtomicFile` envelope. Key creation is explicit; an existing alias is not silently overwritten, and missing keys fail closed. The Store validates envelope magic and lengths, rejects trailing bytes, verifies HMAC before decoding, and serializes access across Store instances in the same process. The production factory `AndroidActivationDescriptorStore.fromContext(context)` derives its directory from `context.applicationContext.noBackupFilesDir/neomod/activation`. The lower-level `File` constructor remains available for controlled tests and callers that enforce this boundary themselves. Cross-process access is unsupported.

The Android integration patch specifies `minSdk = 26`. CI Run #346 (commit `2c7c17ed60fdf533652ec2216a9cb7b60f517b8d`) completed `:app:assembleDebug`, confirming compilation of the Authenticator and Store sources in that build. Actual key generation on a physical device, process-restart behavior, corruption handling, interruption recovery, and Android instrumentation tests remain unverified. The `fromContext()` factory has been added after Run #346; its inclusion in a successful Android compilation has not yet been confirmed by a later CI run. A successful compile does not prove hardware-backed key protection.

The HMAC proves only that this app installation authenticated the descriptor while holding its Keystore key. It does not prove who published an NCP package. Publisher authenticity requires a separate publisher-key trust and signature policy.

## Verification sequence before any future runtime hand-off

1. Read the descriptor with strict byte and field-count limits.
2. Recompute and constant-time compare its HMAC using the Keystore key.
3. Decode and validate schema, canonical encoding, IDs, and contiguous package order.
4. Re-read installed game identity from PackageManager and hash the actual installed APK set required by the build policy; compare package name, versionCode, and digest exactly.
5. Resolve the profile again against the current package store; do not reuse a saved plan as authorization.
6. Verify snapshot directory ID and exact manifest digest.
7. Independently enumerate the snapshot tree without following links; reject symlinks, non-regular files, extra or missing files, and path traversal.
8. Recompute every payload size and SHA-256 and verify package order against the descriptor.
9. Recheck game identity immediately before handing the immutable snapshot to a future runtime adapter.
10. If any check fails, abort and remove only app-owned incomplete staging data; require a fresh snapshot.

No mutable package-store path may be passed to a runtime adapter. The runtime must consume only the verified snapshot.

## Required tests before authentication can be accepted

- Valid descriptor round-trip and deterministic canonical bytes.
- Modified descriptor bytes and modified HMAC tag are rejected.
- Descriptor copied to an installation without the Keystore key is rejected.
- Missing/lost key causes fail-closed rebuild, not fallback to unhashed metadata.
- Game package, PackageManager versionCode, or installed APK digest mismatch is rejected.
- Manifest mutation, payload mutation, extra/missing file, symlink, traversal, duplicate package, and non-contiguous order are rejected.
- Snapshot ID directory substitution is rejected.
- Process restart can load and verify descriptor without trusting an in-memory Builder result.
- Android instrumentation tests validate Keystore behavior on supported API levels and verify that no secret key bytes are exportable.

## Explicit non-goals

This descriptor does not execute JavaScript, DEX, native libraries, or arbitrary package code. It does not patch Minecraft private files, inject into the game process, enable offline authentication, implement LAN discovery/transport, or approve a game build. Those require separate compatibility, security, and device tests.

## Current candidate game identity

Minecraft PE Patched 1.26.13.1 remains unreviewed. Existing archived evidence records package `com.mojang.minecraftpe`, a candidate manifest versionCode, and a signer fingerprint previously observed on the device. The user-facing number `792601301` is not confirmed as Android versionCode. Do not add this candidate to `ReviewedGameBuilds` until installed PackageManager identity and signing certificate are freshly collected and a harmless version-specific compatibility probe passes.


## Android Keystore authenticator — first implementation

`patches/AndroidActivationDescriptorAuthenticator.kt` now provides an Android-module HMAC-SHA-256 primitive backed by the `AndroidKeyStore` provider. Key creation is explicit and refuses to overwrite an existing alias. `authenticate()` requires an existing key and never creates a replacement; a missing key fails closed. `verify()` rejects empty descriptor bytes and tags with a length other than 32 bytes, then compares the computed tag with `MessageDigest.isEqual`. Key deletion is exposed as an explicit destructive operation.

The Android APK workflow copies this source into `android-integration` so the normal Android build compiles it. This is not yet a persistence layer: canonical descriptor bytes and HMAC tags are not stored by this class. Android instrumentation tests, process-restart tests, device validation, and authenticated descriptor storage remain pending. A successful compile would establish API integration only, not hardware-backed key protection or runtime security.


## Authenticated descriptor store — first implementation (2026-12-21)

`patches/AndroidActivationDescriptorStore.kt` stores the canonical descriptor bytes and 32-byte HMAC tag together in one bounded envelope using Android `AtomicFile`. Call `AndroidActivationDescriptorStore.fromContext(context)` for the standard integration path; it places the store under `context.applicationContext.noBackupFilesDir/neomod/activation` and does not retain an Activity. The lower-level `File` constructor remains available for controlled tests and callers that enforce the directory boundary themselves. `save()` requires an existing Keystore key and commits the envelope through `finishWrite`; `load()` checks envelope magic, descriptor/tag lengths, rejects trailing bytes, verifies HMAC before decoding, and returns null only when neither base nor backup file exists. Missing Keystore keys and authentication failures fail closed. `delete()` removes the descriptor file only and does not delete the Keystore key.

The Android APK workflow copies the store into `android-integration`. CI Run #346 (commit `2c7c17ed60fdf533652ec2216a9cb7b60f517b8d`) completed successfully on 2026-12-22, including the Android `:app:assembleDebug` step; this confirms source compilation in that build only. Android instrumentation tests, process-restart/device validation, and corruption tests remain pending. The factory source exists, but a successful CI build containing that later change has not yet been confirmed. The store is not yet used by a runtime activation path. Access to the same store file is serialized across `AndroidActivationDescriptorStore` instances within one app process using a shared process lock. Cross-process access is not supported; the integration must keep this store single-process. This lock does not replace `AtomicFile` crash-safe commit handling.


## No-backup directory factory (2026-12-26)

`AndroidActivationDescriptorStore.fromContext(context)` is the preferred production entry point. It derives the storage directory from `context.applicationContext.noBackupFilesDir` and uses the dedicated `neomod/activation` child directory. This removes the need for ordinary callers to manually choose a path and avoids retaining an Activity in the store. The lower-level `File` constructor remains available for controlled tests; its caller remains responsible for supplying an appropriate private no-backup directory.

This factory is a storage-path convenience, not a claim that the store is already wired into profile creation or runtime activation. That lifecycle integration and Android instrumentation coverage remain pending.
