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
- Current game package, versionCode, and APK digest mismatch.
- Stale profile or changed dependency resolution.
- Missing or unsupported runtime-compatibility record.
- Malformed, oversized, non-canonical, or tampered descriptor.
- Snapshot mutation between preflight and adapter hand-off, with behavior documented and tested.
- Fail-closed behavior for every I/O and verification error.

## Current project decision

Minecraft PE Patched 1.26.13.1 remains an unreviewed candidate. Static DEX/ELF inspection has not identified a supported NeoMod loader interface. Keep runtime activation disabled and keep the reviewed-build allow-list empty. Offline/LAN is a separate unfinished workstream; cloud PlayFab lobby linkage and Android local discovery must not be represented as proof of compatible LAN hosting.
