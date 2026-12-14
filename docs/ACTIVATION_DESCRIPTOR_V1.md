# NeoMod Activation Descriptor v1 — design only

Status: proposed contract; not implemented and not an activation grant.

Date: 2026-12-14

## Purpose and trust boundary

The activation descriptor binds one published, data-only activation snapshot to the exact profile and game-build identity that were checked when the snapshot was created. It closes the current limitation where `NcpActivationSnapshotVerifier.verify(snapshot)` compares disk contents with caller-supplied in-memory `Snapshot.files` metadata.

The descriptor is an app-local integrity record. It is not a publisher signature, does not make an untrusted NCP package trusted, and does not prove Minecraft runtime compatibility.

## Canonical descriptor fields

Version 1 must encode these fields in a deterministic, bounded format:

- `format`: literal `NEOCRAFT-ACTIVATION-DESCRIPTOR`
- `formatVersion`: integer `1`
- `snapshotId`: exact UUID directory name
- `profileId`: validated NeoMod profile identifier
- `gamePackageName`: Android package name (expected candidate: `com.mojang.minecraftpe`)
- `gameVersionCode`: independently collected Android PackageManager long version code; never infer it from versionName or a UI label
- `gameApkSha256`: lowercase SHA-256 of the installed base APK (and, if split APK identity is later supported, a canonical digest over all relevant splits)
- `neoModApiVersion`: explicit API version used by the resolver
- `manifestSha256`: lowercase SHA-256 of the exact canonical `snapshot.manifest` bytes
- `packages`: ordered list of package ID, semantic version, and order index; order must be contiguous from zero and match the manifest
- `createdAtEpochMillis`: informational creation time, never used as a trust decision

The descriptor must reject unknown required-version fields, duplicate package IDs, duplicate order indexes, gaps in indexes, malformed hashes, oversized input, and non-canonical encodings. Optional extension fields must live under a namespaced extension object and be ignored only when explicitly marked optional.

## Authentication and storage

Do not authenticate the descriptor with a plain hash stored beside it: an attacker able to replace both can recompute both.

The Android implementation should use an app-scoped Android Keystore HMAC-SHA-256 key, generated on first use and never exported. Store the canonical descriptor bytes and the HMAC tag in app-private, non-cache storage. Prefer a no-backup location; if the key is lost or unavailable after restore, reject the descriptor and rebuild the snapshot rather than silently accepting it.

The HMAC proves only that this app installation created or authenticated the descriptor while holding its Keystore key. It does not prove who published an NCP package. Publisher authenticity requires a separate publisher-key trust and signature policy, which remains out of scope.

## Verification sequence before any future runtime hand-off

1. Read the descriptor with strict byte and field-count limits.
2. Recompute and constant-time compare its HMAC using the Keystore key.
3. Validate descriptor schema, canonical encoding, IDs, and contiguous package order.
4. Re-read the installed game identity from PackageManager and hash the actual installed base APK; compare package name, versionCode, and digest exactly.
5. Resolve the profile again against the current package store; do not reuse a saved plan as authorization.
6. Verify the snapshot directory ID and exact manifest digest.
7. Independently enumerate the snapshot tree without following links; reject symlinks, non-regular files, extra or missing files, and path traversal.
8. Recompute every payload size and SHA-256 and verify package order against the descriptor.
9. Recheck game identity immediately before handing the immutable snapshot to a future runtime adapter.
10. If any check fails, abort, remove only the app-owned incomplete staging data, and require a fresh snapshot.

No mutable package-store path may be passed to a runtime adapter. The runtime must consume only the verified snapshot.

## Required tests before implementation can be accepted

- Valid descriptor round-trip and deterministic canonical bytes.
- Modified descriptor bytes and modified HMAC tag are rejected.
- Descriptor copied to an installation without the Keystore key is rejected.
- Missing/lost key causes fail-closed rebuild, not fallback to unhashed metadata.
- Game package, PackageManager versionCode, or base-APK digest mismatch is rejected.
- Manifest mutation, payload mutation, extra/missing file, symlink, traversal, duplicate package, and non-contiguous order are rejected.
- Snapshot ID directory substitution is rejected.
- Process restart can load and verify the descriptor without trusting an in-memory Builder result.
- Android instrumentation tests validate Keystore behavior on supported API levels.

## Explicit non-goals

This descriptor does not execute JavaScript, DEX, native libraries, or arbitrary package code. It does not patch Minecraft private files, inject into the game process, enable offline authentication, implement LAN discovery/transport, or approve a game build. Those require separate compatibility, security, and device tests.

## Current candidate game identity

Minecraft PE Patched 1.26.13.1 remains unreviewed. The archived APK evidence records package `com.mojang.minecraftpe`, manifest versionCode `972601301`, and a signer certificate fingerprint previously observed on the device. The user-facing number `792601301` is not the confirmed Android versionCode. Do not add this candidate to `ReviewedGameBuilds` until the installed PackageManager identity and signature are freshly collected and a harmless version-specific compatibility probe passes.
