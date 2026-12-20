# NeoMod activation gate contract

Status: DESIGN ONLY — no runtime activation is implemented.

This document defines the boundary required before a future Runtime Adapter may receive an activation snapshot. It does not authorize any Minecraft build and does not describe a working mod-loading mechanism.

## Existing components and limits

- `NcpActivationSnapshotBuilder` creates a data-only snapshot from an installed package plan.
- `NcpActivationSnapshotVerifier` independently re-reads the published snapshot and checks its manifest, inventory, file sizes, and SHA-256 digests.
- `NcpActivationSnapshotDescriptorCodec` validates and deterministically encodes descriptor metadata, including snapshot/profile IDs, `NcpGameBuildIdentity`, NeoMod API version, manifest digest, and ordered package identities.
- `NcpProfileRevalidator` is a point-in-time profile/package-store preflight. Its own API documentation explicitly says its result is not an activation token.

The descriptor codec is not an authenticator. A valid descriptor is not proof that the descriptor was created by a trusted launcher instance, and a successful snapshot verification does not prove Minecraft compatibility.

## Required activation-gate sequence

A future gate must fail closed and perform these checks in one controlled operation:

1. Load the descriptor from NeoCraft-private storage using bounded, strict decoding. Reject symlinks, non-regular files, oversized input, unknown format versions, and non-canonical encodings.
2. Read the current installed Minecraft identity from Android at gate time. Compare the package name, PackageManager versionCode, and independently computed installed APK/base APK digest with the descriptor. Do not trust a cached identity or version name alone.
3. Verify the snapshot directory and manifest with `NcpActivationSnapshotVerifier`. Recompute the manifest digest and compare it with `descriptor.manifestSha256`.
4. Compare the descriptor's ordered package IDs and versions with the exact package inventory parsed from the verified snapshot. Require contiguous order values and reject missing, extra, duplicate, or reordered packages.
5. Check the descriptor's profile ID against the selected saved profile and verify that the profile's requested package constraints still resolve to the same ordered package plan.
6. Require an explicit, versioned runtime-compatibility record for the exact game identity and NeoMod API. The allow-list must remain empty for Minecraft PE Patched 1.26.13.1 until a harmless, build-specific runtime probe passes on a real device.
7. Only after all checks succeed may a future adapter receive a short-lived, in-process result. Do not persist or expose that result as a reusable activation token.

Any I/O error, parse error, digest mismatch, profile mismatch, unsupported API, missing compatibility record, or uncertain game identity must stop the operation. No partial activation is permitted.

## Descriptor-to-snapshot comparison rules

The snapshot manifest is file-oriented: one package can contribute multiple file rows. The descriptor is package-oriented: one record per package with a contiguous package order. A future verifier must therefore derive the package list from the verified manifest rather than compare descriptor entries one-to-one with manifest rows.

- Group verified manifest rows by the pair `(packageId, packageVersion)`.
- Require every row for one package to carry the same package-order value.
- Require package-order values to be exactly `0..packageCount-1`, with no gaps.
- Derive one package identity per group, ordered by package-order value.
- Compare that derived sequence exactly with descriptor `(id, version, order)` entries.
- Reject a package ID appearing with multiple versions in one snapshot unless the package format explicitly defines and validates that case. NCP v1 activation should treat it as invalid.
- Do not trust the in-memory `Snapshot.files` list alone; use the records parsed by the independent snapshot verifier.

This avoids a common integration error: treating each file row as a separate package or silently accepting inconsistent order values within one package.

## Installed game identity: unresolved field semantics

The current descriptor carries a singular `gameBuild.apkSha256` value. Before implementing the Android-side verifier, the project must define exactly which bytes this digest represents. The existing device evidence mentions a `base.apk` digest, but that does not by itself establish whether the installed package is a single APK or a split-APK installation.

Do not silently alternate between hashing the downloaded archive, the base APK, every split APK, or a reconstructed APK. The implementation must choose and version one canonical identity rule, document how Android supplies the relevant paths, and add tests for missing/unreadable APK paths. Until that rule is settled, a game identity comparison must fail closed rather than claim an exact match. The signing-certificate fingerprint should also be considered as a separate identity field; it must not be substituted for the APK content digest.

## Authentication and freshness

If descriptor authenticity is later required, implement it in the Android module using Android Keystore-backed MAC/signature material. Define key creation, key invalidation, backup/restore behavior, format versioning, and tamper handling before enabling it. A MAC protects integrity/authenticity under its key assumptions; it does not establish game compatibility or prevent stale-but-valid descriptors from being replayed.

The gate must re-read the installed game and snapshot immediately before hand-off. A point-in-time check cannot guarantee that files remain unchanged afterward. The future adapter must either consume an immutable/private snapshot under a documented filesystem threat model or independently reopen and verify the exact files it uses.

## Runtime adapter boundary

The adapter must not:
- write into another app's private data directory without a supported Android-mediated capability;
- assume that a patch class, external-server-list edit, PlayFab linkage, or Android NSD discovery is a mod-loader interface;
- use hard-coded native offsets or undocumented hooks;
- execute package scripts or load native libraries merely because an NCP package passed structural validation.

The adapter contract remains undefined until a legitimate, build-specific game integration point is identified and tested.

## Required tests before implementation is enabled

- Descriptor/snapshot ID mismatch.
- Manifest digest mismatch.
- Missing, extra, reordered, or version-mismatched package records.
- Multiple file rows belonging to one package derive exactly one descriptor entry.
- Inconsistent order values within one package are rejected.
- Package IDs repeated with different versions are rejected for NCP v1 activation.
- Current game package, versionCode, and APK digest mismatch.
- Missing/unreadable installed APK path and ambiguous split-APK identity fail closed.
- Stale profile or changed dependency resolution.
- Missing or unsupported runtime-compatibility record.
- Malformed, oversized, non-canonical, or tampered descriptor.
- Snapshot mutation between preflight and adapter hand-off, with behavior documented and tested.
- Fail-closed behavior for every I/O and verification error.

## Current project decision

Minecraft PE Patched 1.26.13.1 remains an unreviewed candidate. Static DEX/ELF inspection has not identified a supported NeoMod loader interface. Keep runtime activation disabled and keep the reviewed-build allow-list empty. Offline/LAN is a separate unfinished workstream; cloud PlayFab lobby linkage and Android local discovery must not be represented as proof of compatible LAN hosting.


## Canonical Android game identity v1 decision

For the first Android activation-gate implementation, define `gameBuild.apkSha256` as the lowercase SHA-256 of the installed package's `ApplicationInfo.sourceDir` file (the installed `base.apk`), read at gate time. It is not the digest of a downloaded archive, an APK bundle, a reconstructed package, or the signing certificate. The certificate fingerprint remains a separate identity attribute and must not be substituted for this digest.

The v1 identity tuple is therefore:

- exact package name `com.mojang.minecraftpe`;
- Android PackageManager `longVersionCode` (serialized in the existing positive `versionCode` field);
- SHA-256 of the installed `base.apk` at `ApplicationInfo.sourceDir`.

**Split-install limitation:** this tuple does not identify the contents of configuration or feature split APKs. Until the identity model is extended and versioned to include a deterministic inventory of every installed APK path and digest, the gate must reject an installation for which `ApplicationInfo.splitSourceDirs` is non-empty. It must also fail closed if `sourceDir` is missing, unreadable, not a regular file, or changes while being hashed. Do not silently hash only `base.apk` for a split installation and call the whole installed package identity verified.

The Android implementation must obtain paths from the current PackageManager result at gate time, canonicalize and validate each path, and stream the file into SHA-256 without loading the whole APK into memory. Tests must cover missing paths, I/O failure, split-install rejection, and a digest mismatch. A future identity format that includes splits must use an explicit format/version change; it must not reinterpret existing v1 digests.
