# NeoMod architecture baseline

Status: NCP PACKAGE CORE IMPLEMENTED ON PR BRANCH; ANDROID VALIDATION UI BUILDS; RUNTIME NOT IMPLEMENTED

This document records the current architectural direction for NeoCraft. Successful package validation and Android compilation do not prove Minecraft runtime integration.

## 1. Product boundary

NeoCraft launches the user's already-installed Minecraft Bedrock package. It does not bundle a separate Minecraft distribution and does not replace the game with a fork.

NeoMod is a separate modification platform. It must not depend on importing `.mcpack` or `.mcaddon` as its native package format.

The launcher, package manager, compatibility services, and Minecraft-specific runtime adapter must remain separate components.

## 2. Native package format

The native package extension is `.ncp` (NeoCraft Package).

An NCP package describes content and its requirements. The package format must be independent of any particular Minecraft build and independent of the implementation language used by a mod.

**NCP v1 container:** ZIP with the `.ncp` extension, root `manifest.json`, and payload under `content/`. The contract is documented in [NCP_FORMAT_V1.md](NCP_FORMAT_V1.md).

The PR #1 branch supplies:
- a strict NCP v1 manifest decoder and stable version-range evaluator;
- a read-only ZIP validator and ZIP metadata guard;
- exact payload inventory, uncompressed-size, and SHA-256 verification;
- a transactional data-only package store with staging, re-verification, atomic commit, listing, tamper detection, and uninstall;
- Android NCP UI actions for read-only validation, explicit data-only installation, installed-package listing, and uninstall. The Android UI is compile-verified by CI run #212; physical-device verification is still pending.

These changes are delivered through the CI source overlay on `feature/ncp-package-reader`; they are not yet merged into `main`.

## 3. Namespaced registry

Every registered object must have a fully qualified identifier:

`<package-id>:<local-id>`

For example:
- `copper_expansion:copper_ingot`
- `uranium_expansion:uranium_ingot`

The registry must reject duplicate fully qualified identifiers. Equal local IDs in different package namespaces are not collisions.

A namespace prevents accidental identifier collisions; it does not by itself isolate executable code or guarantee that two mods are behaviorally compatible.

## 4. Dependencies and shared libraries

Dependencies must be explicit and version-constrained.

A shared library is resolved once to a single compatible version for a selected profile. If two packages require incompatible versions, the resolver must report an unsatisfied dependency rather than silently choosing one.

Optional integrations must be declared separately from mandatory dependencies.

The NCP v1 manifest decoder and version-range evaluator validate dependency declarations and range semantics. A platform-neutral dependency resolver has now been added on the PR branch: it accepts requested ranges and caller-supplied installed manifests, backtracks across candidate versions, checks API compatibility and declared conflicts, rejects mandatory cycles, and returns dependency-first order. It caps candidate manifests at 4,096, selected packages at 256, and search states at 10,000. Optional dependencies are not auto-selected. It also caps requested packages at 256 and distinct dependency constraint IDs at 4,096. The new `NcpInstalledPackagePlanResolver` bridge accepts a verified store snapshot, runs the resolver, and maps the dependency-first result back to installed package records. Its seven self-tests and the resolver's 18 self-tests passed in CI run #212.

## 5. Conflict model

NeoMod must distinguish at least these cases:

1. Identifier collision — two packages claim the same fully qualified ID.
2. Resource collision — packages target the same exclusive resource slot.
3. Dependency conflict — version constraints cannot be satisfied together.
4. Capability conflict — packages request incompatible or unavailable runtime capabilities.
5. Declared incompatibility — a package explicitly declares that it cannot coexist with another package/version.
6. Unknown interaction — the system has insufficient metadata to prove compatibility.

The system must not label two packages "compatible" merely because their IDs differ. Namespacing avoids one class of collision, not all behavioral conflicts.

Any override or cross-package interaction must be explicit, attributable, and deterministic. Silent last-write-wins behavior is prohibited.

## 6. Profiles and isolation

A profile is an immutable, ordered selection of package IDs and resolved versions, plus the target Minecraft build identity and NeoMod API/runtime version.

The NCP package store stores verified package payloads by ID and version. `NcpProfileStore` separately persists validated profile-selection metadata; neither store activates packages or changes Minecraft files.

For the Android profile-selection flow, `NcpProfileStore.inspect(profileId)` returns structurally validated metadata before dependency resolution. The caller must resolve the saved requested package ranges against the current verified package store. `load(profileId, plan)` checks the saved resolved package list against that plan; the overload `load(profileId, plan, currentBuild)` additionally compares the saved game identity with the currently installed build using `NcpProfileGameBuildMatcher`. Use the three-argument overload before presenting a profile as eligible for any future activation flow. Metadata inspection alone is not activation or compatibility proof.

Installing or updating a package must not mutate another profile.

Before activation, NeoMod must resolve dependencies, validate package integrity, detect known conflicts, and produce a human-readable plan. Failed validation must leave the active profile unchanged.

## 7. Runtime boundary

Minecraft Bedrock does not natively understand NCP. The launcher cannot create in-game items, blocks, entities, recipes, or behaviors merely by storing files in a directory.

Those features require a compatible runtime integration that can register and execute content against the exact installed game build. That integration is a separate, version-specific adapter behind a stable NeoMod interface.

The core package parser, dependency resolver, registry model, and profile manager must not contain hard-coded offsets or game-build-specific native hooks.

Static review of the archived Minecraft PE Patched 1.26.13.1 APK found a direct `MainActivity.onCreate` call to `com.modscraft.mcpepatch.Patches.patch(Context)`. The reviewed method edits the game's private `external_servers.txt` and `options.txt` configuration files and contains two external server entries. It does not expose an NCP loader or NeoMod runtime interface. See [the build-specific review](MINECRAFT_BUILD_1_26_13_1.md).

This patch obtains its file paths from Minecraft's own `Context`. NeoCraft is a separate Android package and must not assume its own app context can write Minecraft's private files. Any future file-based integration needs an explicit, supported access mechanism and must remain separate from the generic NCP store.

A separate `KillerApplication` class contains signature-metadata override logic, but the supplied manifest diagnostic identifies the default Android Application class and no direct DEX callsite to that class was found. Its execution is not established; NeoCraft must not copy signature-spoofing behavior.

The two configured server entries are not LAN discovery or offline hosting. The archived APK review has produced inconsistent notes about POSIX socket imports: one review recorded their presence, while a later review did not find the common socket functions in the dynamic-symbol table. Until the same archived APK and exact ELF table are rechecked reproducibly, direct POSIX socket imports must be treated as unconfirmed. PlayFab lobby-function linkage was separately observed, but symbol imports alone do not prove local discovery, hosting, or an offline path. No native hook or stable NeoMod extension interface has been identified. A game build is not supported until its identity has been reviewed and a harmless runtime probe has passed on that exact build. Package discovery or successful launcher-side validation is not proof of in-game loading.

## 8. Security requirements

- Reject path traversal and absolute paths in package entries.
- Enforce package size, entry count, nesting, and decompression limits.
- Verify hashes before activation.
- Treat package metadata and scripts as untrusted input.
- Do not execute package code during import or validation.
- Require explicit capabilities for access to files, network, or other privileged services.
- Keep validation, storage, and activation as separate operations.
- Preserve rollback to the previously active profile after failed activation.

## 9. Compatibility and evolution

The NeoMod API and NCP format have independent version numbers.

The core must expose capability negotiation rather than relying only on a single version string.

Breaking changes require a new major API version and an explicit migration path. Deprecated APIs must have a documented support window. Runtime adapters may be updated for a new Minecraft build without forcing a redesign of the package format or dependency resolver.


## 10. Profile snapshot model

The PR branch adds a platform-neutral `NcpProfileSnapshot` metadata model and validator. A snapshot records a stable profile ID, display name, exact Minecraft package/versionCode/APK SHA-256 identity, NeoMod API version, requested package ranges, and the dependency-first resolved package ID/version/order list. Validation compares the resolved list against a previously verified `NcpInstalledPackagePlan` and rejects incomplete game fingerprints, invalid identifiers, duplicate requests, malformed version ranges, and mismatched package order or versions. `NcpProfileStore` persists these snapshots in a private `.ncp-profile` text format with strict UTF-8/base64 decoding, size/record limits, symbolic-link checks, and fsync. Explicit `save()` uses same-directory atomic replacement; user-facing `create()` publishes a fully synced staging file with `Files.createLink()` so an existing destination name is never replaced. Save/load require a verified package plan; listing performs structural validation; delete is profile-ID scoped. The store revalidates its profile root before listing, load, and delete. A separate `NcpProfileGameBuildMatcher` compares a saved profile with the currently installed game identity by Android package name, PackageManager versionCode, and APK SHA-256. The three-argument `load(profileId, plan, currentBuild)` path now composes package-plan validation with this exact-build check. This remains metadata-only: it does not persist package payloads, activate profiles, or modify Minecraft.

`NcpProfileComposer` adds a platform-neutral profile-creation step. Given a draft and a `NcpPackageStore`, it obtains a fresh integrity-checked installed-package listing, resolves the draft's requested package ranges, records the exact selected versions in dependency-first order, validates the resulting snapshot, and returns both the snapshot and the plan. The Android create flow uses `NcpProfileStore.create()`, which refuses to overwrite an existing profile ID; `save()` remains the explicit upsert API for intentional replacement. Optional dependencies remain resolver notices and are not silently selected. The caller must supply a current `NcpGameBuildIdentity` obtained from Android package discovery; composition does not itself establish game compatibility or activation eligibility. Eight composer self-tests cover dependency ordering, selected versions, missing dependencies, duplicate requests, invalid identity, and optional-dependency behavior. Android profile-creation UI was added in commit `ad52e836b199facb29b72cdd085b3c44826f1dc3`: it selects one exact installed version per package ID, re-reads current Minecraft identity and `base.apk` digest, resolves mandatory dependencies through the composer, and saves only profile metadata. The UI uses NeoMod API version `1.0.0`; it passed CI in run #222 and is included in successful branch-head run #225. Physical-device verification remains pending. On 2026-11-28, `NcpProfileIdGenerator` was extracted as a platform-neutral helper and seven self-tests were added; the Android UI now uses it and Kotlin string interpolation in its labels/status messages was corrected. CI run #229 is still in progress, so those latest changes are not yet verified. Profile editing and activation are not implemented. On 2026-11-28, `NcpProfileStore.create()` was added for user-initiated creation: it shares the normalized-root in-process lock across store instances and rejects an existing ID with `NCP_PROFILE_ALREADY_EXISTS`. On 2026-11-29, its final publication step was changed to `Files.createLink(destination, staged)` rather than `ATOMIC_MOVE`: Java specifies that `ATOMIC_MOVE` ignores other options and leaves replacement of an existing target implementation-specific, while link creation fails if the destination entry already exists. Filesystems that do not support hard links fail closed with `NCP_PROFILE_STORE_IO`; `save()` remains the explicit atomic upsert. The Android creation flow calls `create()`. The current `NcpProfileStoreSelfTest` source contains 18 cases, including a filesystem-level no-replace test and the concurrent two-store regression. GitHub Actions run #259 on 2026-11-30 passed all 18 Profile Store cases, all 13 snapshot/matcher cases, and all seven Profile ID Generator cases. The same run passed five new Profile Revalidator cases.

## 11. Current implementation status

The repository contains launcher-side Minecraft discovery and diagnostics, a reviewed-build allow-list that remains empty, and a legacy `.nmod` package reader/manager from the Stage 9 source archive. The legacy `.nmod` reader is not an NCP reader and must not be treated as accepting `.ncp` files.

The PR #1 branch adds the NCP v1 manifest decoder, version-range evaluator, ZIP metadata guard, read-only package validator, transactional data-only package store, Android NCP validation/install/manage UI, dependency resolver, installed-package plan bridge, profile snapshot validator, and metadata-only profile store.

GitHub Actions [run #212](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/45836074866), commit `dd2c0dd286eb9fab3ee66d8753bc0ad92369e2e5`, completed successfully on 2026-11-25. Its job logs confirm 12 self-test groups passed (150/150 cases):
- NeoMod core: 14/14
- legacy package reader: 14/14
- package manager: 11/11
- game-build identity: 9/9
- NCP manifest: 14/14
- NCP version range: 12/12
- NCP package reader: 12/12
- NCP package store: 10/10
- NCP dependency resolver: 18/18
- NCP installed-package plan: 7/7
- NCP profile snapshot/game-build matcher: 13/13
- NCP profile store: 16/16

The Android `:app:assembleDebug` task also succeeded and uploaded `neocraft-debug-apk` (artifact ZIP 950,953 bytes; SHA-256 of the artifact ZIP `a904e7ff10e660920c129862e23df12ca362c0c9ec217e0d4d32ec5f2a1450ab`). This verifies the current PR-branch source at commit `1bb191c`, including the three-argument profile-load overload and its four integration tests.

Run #202 includes the profile-root revalidation and its symlink regression test. Run #208 includes `NcpProfileGameBuildMatcher`, `NcpProfileStore.load(profileId, plan, currentBuild)`, and the integration tests for exact identity plus package, versionCode, and fingerprint mismatch rejection.

The Minecraft PE 1.26.13.1 identity report is recorded as a discovered candidate. It is not reviewed or enabled: the APK/signing identity has not been independently re-hashed in the current build environment, and no NeoMod compatibility probe has passed. `ReviewedGameBuilds` must remain empty for this candidate.

The following remain unimplemented or unverified:
- NCP publisher signature/trust model;
- profile editing, dependency re-resolution in the UI after a profile has been saved, and activation; profile-creation UI passed CI, but physical-device verification remains pending;
- NCP namespaced content registry;
- NCP conflict engine;
- profile activation and rollback;
- version-specific Minecraft runtime adapter and in-game NeoMod loading;
- runtime compatibility with Minecraft 1.26.13.1;
- offline/LAN support.

The Android NCP package-management UI and read-only NeoMod profile browser have compile verification in the PR-branch CI. The browser lists structurally validated profiles, displays saved snapshots through inspect(), and supports explicit confirmation-based deletion of one profile metadata file through delete(profileId). A separate profile-creation flow selects exact installed NCP versions, resolves mandatory dependencies, captures the current Minecraft identity, and saves metadata only. Commit `1c91f9fefc70b809c005ac5dd4c7034be278f6e4` adds **Повторно проверить профиль** to the profile detail dialog; it runs `NcpProfileRevalidator` as a point-in-time preflight against the current game identity and integrity-checked package store. This Android UI change is compile-verified in run #266 and the later branch head is verified by run #267. Physical-device verification of the button remains pending. Profile editing and activation are not implemented. The NCP package store and profile store are data-only: they do not execute package code, activate mods, or prove in-game compatibility. Offline/LAN must be treated as unimplemented until a working transport/session design and device-to-device test demonstrate it.

This status must be updated only when code and tests demonstrate the feature.


## 12. Archived Minecraft candidate APK: static identity evidence

The Library artifact com.mojang.minecraftpe-972601301.apk (452,964,617 bytes) was independently read from the Library and analyzed in the build container on 2026-11-26.

- APK SHA-256: 6a50dea2136f8620a6d72a00f9b117f87dc1dd3f4839b8363c520d8e79d8a916.
- Decoded AndroidManifest.xml: package com.mojang.minecraftpe, versionName 1.26.13.1, manifest versionCode 972601301.
- APK Signing Block contains v2 and v3 signer records. The DER certificate SHA-256 extracted from both records is b369922ee3e720f359b9eec13af554dc87a0ec09f3ac49e7e123bc94fb985890, matching the fingerprint previously reported from the device screen.
- The Stage10 device-evidence archive contains a user-provided NeoCraft diagnostic report dated 2026-11-15 that records PackageManager versionCode 972601301 and the same signer/base.apk digests as this archived APK. It was not freshly re-collected in this run. The separately mentioned number 792601301 differs from both sources and must not be treated as versionCode.
- This is static evidence for the archived file only. A prior user-provided on-device PackageManager diagnostic matches this file, but the installed identity has not been freshly re-collected during this run. The APK signature was not cryptographically re-verified in this analysis, and no NeoMod runtime compatibility probe has passed.

Keep this build out of ReviewedGameBuilds until the installed device identity and a harmless version-specific runtime probe are both verified.


## 13. Native multiplayer linkage and LAN separation (2026-11-30)

Read-only ELF inspection of the archived ARM64 APK libraries confirmed that `libminecraftpe.so` imports PlayFab multiplayer APIs from `libPlayFabMultiplayer.so`, including initialization, lobby creation/joining, lobby discovery, invitations, and lobby state processing. The PlayFab library contains cloud lobby REST/WebSocket/PubSub implementation strings. This supports classifying PlayFab as a cloud lobby/matchmaking subsystem; it does not establish local LAN discovery.

The same dynamic-symbol inspection did not find direct undefined imports for common POSIX socket entry points in `libminecraftpe.so`. Because the library is a large stripped native binary and networking may be statically linked or delegated, this is not evidence that LAN/UDP is absent.

Architecture decision: keep cloud lobbies, local discovery, and game transport/hosting as separate services. Android NSD/mDNS may be evaluated as a discovery mechanism, but must not be treated as a Bedrock-compatible session transport without packet/protocol and device validation. No game-specific hooks or network protocol assumptions are approved by this evidence.


## 14. Previous branch verification (2026-11-30; superseded by run #259)

GitHub Actions [run #255](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46358379770) completed successfully for PR head `521342d687f0264740652a1b5137e849c7aac875`. The job log confirms 167/167 self-test cases passed, including all 18 `NcpProfileStoreSelfTest` cases and all seven `NcpProfileIdGenerator` cases. Android `:app:assembleDebug` and artifact upload also succeeded.

The uploaded [neocraft-debug-apk artifact](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46358379770/artifacts/15349566194) is a 960,621-byte ZIP (SHA-256 `9bc2774b77dcab6f4236f8c7c9879139fa4c5deef0a35a38ed1dda97e49d9079`) containing a 967,596-byte `app-debug.apk` (SHA-256 `9b766abe837cd3b4b865e600803c3bf010ce71157472a42351e8f7a40a399e57`). The APK was extracted from the downloaded artifact and its digest recomputed locally. This is a CI-built Debug APK from the unmerged PR branch; physical-device verification remains pending.

The no-replace profile creation path uses `Files.createLink(destination, staged)`. Its existing-destination regression test and the concurrent two-store create test both passed in run #255. This confirms host CI filesystem behavior; Android device/filesystem behavior still requires a physical-device test.

Minecraft PE Patched 1.26.13.1 remains an unreviewed candidate. The archived APK's static identity and the earlier user-provided device report agree, but no fresh PackageManager report has been collected in this run and no harmless version-specific runtime compatibility probe has passed. Keep `ReviewedGameBuilds` empty. Offline/LAN remains unimplemented.


## 15. Saved-profile revalidation (2026-11-30)

The PR branch adds `NcpProfileRevalidator` and `NcpProfileRevalidation`. Revalidation reads the saved profile through `NcpProfileStore.inspect()`, obtains a fresh integrity-checked package-store listing through `NcpInstalledPackagePlanResolver.resolve(store, ...)`, then calls `NcpProfileStore.load(profileId, freshPlan, currentBuild)`. This checks the saved resolved package list against the newly resolved dependency-first plan and compares the saved Minecraft identity with the current package name, PackageManager versionCode, and APK SHA-256.

Five self-tests cover exact-plan success, missing mandatory dependency, a changed selected dependency version, modified installed payload bytes, and a different current Minecraft versionCode. All five passed in GitHub Actions [run #259](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/46443201137); the complete workflow passed 172/172 cases and Android `:app:assembleDebug`.

The returned plan is a point-in-time validation result, not an activation token. The package store is not locked after the call returns; any future activation layer must address time-of-check/time-of-use changes and revalidate immediately before consuming package files. No profile activation, runtime loading, or Minecraft modification is implemented by this component.


## 16. Activation boundary and TOCTOU requirements (2026-12-03)

A source review of `NcpProfileRevalidator.kt`, `NcpPackageStore.kt`, and `NcpProfileStore.kt` confirms that profile revalidation is intentionally a sequence of reads, not a transaction spanning the profile store, package store, and any future game consumer:

1. `NcpProfileRevalidator.revalidate()` structurally inspects the saved profile.
2. `NcpInstalledPackagePlanResolver.resolve()` obtains a fresh installed-package plan; package-store listing verifies the installed payload inventory and SHA-256 values while reading it.
3. `NcpProfileStore.load()` compares the saved plan and Minecraft identity.
4. The method returns a plan containing package records and filesystem locations. Its documentation explicitly says those files are not guaranteed to remain unchanged after return.

The package store serializes its own operations for a normalized store root, and the profile store serializes its own operations for its profile root. There is no shared lock or immutable hand-off covering both stores and a future activation consumer. Therefore a successful revalidation must not be used as a durable authorization to load files later. The existing five revalidation tests cover stale/missing dependencies, payload tampering before validation, and game-version mismatch; they do not cover mutation after revalidation returns.

### Required design before any runtime activation implementation

- Treat revalidation output as a diagnostic/preflight result only; never persist it as an activation grant.
- At activation time, resolve the profile again and verify the current Minecraft identity again.
- Materialize the exact dependency-first payload set into a fresh NeoCraft-owned staging directory, copying only manifest-listed files. Recompute each file's size and SHA-256 while copying; reject missing, extra, changed, symbolic-link, or non-regular entries.
- Build an immutable activation manifest for that staged snapshot, recording profile ID, game identity, NeoMod API version, package IDs/versions, dependency order, relative paths, sizes, and digests.
- Make the staged snapshot read-only to ordinary app code after commit, and ensure the runtime consumer reads only from that snapshot—not from mutable package-store paths.
- Recheck the target game identity immediately before handing off to any runtime adapter. If the game or staged snapshot changes, abort and discard the staging directory.
- Keep cleanup/recovery explicit: incomplete staging directories are never considered active; activation must be idempotent and must not modify Minecraft's private data unless a separately validated, supported integration mechanism is established.

This is a design constraint, not an implementation claim. Android filesystem semantics, runtime adapter capabilities, and the actual Minecraft 1.26.13.1 loading mechanism remain unverified. No code, APK, or activation behavior was added by this review.


## 17. Activation snapshot input contract (2026-12-07)

The current source defines the hand-off from profile validation as:

- `NcpInstalledPackagePlan.resolution`: the dependency resolution result;
- `NcpInstalledPackagePlan.selectedPackages`: dependency-ordered `NcpPackageStore.InstalledPackage` records;
- each installed record exposes `directory`, `manifest`, and `files: List<NcpVerifiedFile>`;
- each `NcpVerifiedFile` contains a relative `path`, byte `size`, and lowercase SHA-256 digest.

`NcpProfileRevalidator.revalidate()` obtains that plan from `NcpPackageStore.listInstalled()`, which re-inspects package directories and verifies the declared inventory and payload digests before returning. The plan remains point-in-time data; it is not a lock or activation capability.

### Builder boundary

The first snapshot builder should accept the resolved plan and a caller-selected snapshot root, but must treat every path in the plan as untrusted input. It must not expose package-store paths as runtime paths. For each selected package it should:

1. derive the source only from the installed package directory plus a validated manifest-relative file path;
2. reject symbolic links and non-regular files using no-follow checks;
3. stream-copy each file while computing SHA-256 and byte count, comparing both with the corresponding `NcpVerifiedFile`;
4. enumerate the completed staging tree without following links and require its regular-file inventory to equal the expected inventory exactly;
5. write a deterministic snapshot manifest containing package ID/version, dependency order, relative paths, sizes, and digests;
6. publish the completed directory under a new unique name on the same filesystem, without replacing an existing snapshot; remove staging on every failed attempt.

The builder must not call profile-store or package-store internals, mutate installed packages, or launch Minecraft. A successful snapshot proves only that an isolated data copy matches the verified plan. It does not prove that Minecraft can consume the content format.

### Concurrency limitation

The package store serializes its own operations, while the profile store has a separate lock. The current public plan object does not retain either lock. Therefore the builder must revalidate the source tree while copying and must fail closed on any mismatch. This does not provide a cross-store transaction or protection against an external process changing files during the copy; the final staged inventory and hashes are the acceptance boundary. A future runtime adapter must consume only the published snapshot, never the mutable package-store directory.

### Error contract

Use the existing `NcpValidationException(code, message)` convention. Preserve specific existing codes where applicable (`NCP_PATH_UNSAFE`, `NCP_HASH_MISMATCH`, `NCP_FILE_INVENTORY_MISMATCH`, `NCP_STORE_INVALID`); add a dedicated snapshot I/O/publication code only if the implementation needs to distinguish it. Failed attempts must leave no published destination.

This is an implementation contract, not a claim that `NcpActivationSnapshotBuilder` exists. CI wiring and adversarial self-tests remain required before the component can be treated as implemented.

## 18. Activation snapshot implementation and independent verification (2026-12-12)

The PR branch now contains `NcpActivationSnapshotBuilder`. It accepts a resolved `NcpInstalledPackagePlan`, copies only the plan's installed package files into a unique staging directory, rejects symlinks and package-tree inventory drift, rechecks byte counts and SHA-256 while streaming, writes a deterministic tab-separated manifest with the resolver's dependency-first package order, and publishes only by an atomic same-filesystem move. It fails closed if atomic publication is unavailable. A successful build remains a data-integrity result only; it is not Minecraft activation.

The branch also adds `NcpActivationSnapshotVerifier` as an independent read-back boundary. It reparses the published manifest, checks header/record shape, package IDs and versions, nondecreasing dependency order, canonical relative paths, duplicate records, exact on-disk file inventory, regular-file/no-symlink constraints, and each payload's actual byte count and SHA-256. It compares parsed records with the immutable snapshot metadata returned by the builder. The verifier does not execute or activate package content.

Four verifier cases were added to the existing snapshot self-test: accept an intact snapshot; reject changed payload bytes; reject an unlisted file; reject traversal in the manifest. These checks are wired into the existing `ncpActivationSnapshotBuilderSelfTest` CI task. GitHub Actions run [#48988019958](https://github.com/MrRehop/NeoCraft-Launcher/actions/runs/48988019958) completed successfully on 2026-12-12. The `build-debug-apk` job completed all 13 listed steps, including NeoMod core self-tests, Android `:app:assembleDebug`, and artifact upload. The uploaded `neocraft-debug-apk` artifact is ZIP ID `16622712061`, 975,651 bytes, with GitHub-reported SHA-256 `d51b509db4985ab8815a5cab471ef1fb45bd9e7662325c6ec5d088aeb600a00a`. This confirms CI compilation and the wired self-test command; it does not by itself prove physical-device behavior.

The verifier is not yet wired to an Android UI or runtime consumer. No Minecraft runtime adapter, NCP content activation, build compatibility approval, or Offline/LAN implementation is implied.



### Verifier trust boundary clarification (2026-12-13)

`NcpActivationSnapshotVerifier.verify(snapshot)` compares the on-disk manifest and payload tree against the `Snapshot.files` metadata supplied by the caller. In the current flow that metadata is returned in memory by `NcpActivationSnapshotBuilder`; the verifier is therefore an independent read-back/integrity check against the builder result, not a self-authenticating snapshot format. The manifest and payload hashes alone do not establish publisher identity or authenticity, because an attacker able to replace both can recompute the hashes. Do not deserialize an arbitrary caller-supplied `Snapshot` and treat it as trusted. Before snapshots can survive process restarts or cross a trust boundary, NeoCraft needs a separately protected descriptor or authenticated manifest (with a defined publisher/app trust model), plus a fresh game-identity check at hand-off. The verifier is currently not wired to UI or a runtime consumer.
