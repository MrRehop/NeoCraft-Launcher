# CI Source Migration Inventory

Branch: `feature/ncp-package-reader`

This document records source files currently injected by
`.github/workflows/android-apk.yml`. It is a migration checklist, not
a claim that these files have already been moved or that the workflow is
reproducible without its patch/archive inputs.

## Existing source archive dependency

The workflow first extracts `NeoCraft-NeoMod-Stage9-clean.zip` and applies
`patches/NeoModJson-resource-limits.patch`.

The extracted archive remains a build input until its tracked contents are
represented directly in the repository's normal source tree.

## Files copied into the Gradle project by CI

### NeoMod core production sources

Destination:
`NeoCraft/neomod-core/src/main/kotlin/org/neocraft/neomod/core/`

- ReviewedGameBuilds.kt
- NcpManifest.kt
- NcpVersionRange.kt
- NcpPackageReader.kt
- NcpPackageStore.kt
- NcpZipMetadataGuard.kt
- NcpDependencyResolver.kt
- NcpInstalledPackagePlanResolver.kt
- NcpProfileComposer.kt
- NcpProfileRevalidator.kt
- NcpActivationSnapshotBuilder.kt
- NcpActivationSnapshotVerifier.kt
- NcpActivationSnapshotDescriptor.kt
- NcpActivationSnapshotDescriptorDecoder.kt
- NcpProfileIdGenerator.kt
- NcpProfileSnapshot.kt
- NcpProfileStore.kt

### NeoMod core test sources

Destination:
`NeoCraft/neomod-core/src/test/kotlin/org/neocraft/neomod/core/`

- NcpManifestSelfTest.kt
- NcpVersionRangeSelfTest.kt
- NcpPackageReaderSelfTest.kt
- NcpPackageStoreSelfTest.kt
- NcpDependencyResolverSelfTest.kt
- NcpInstalledPackagePlanResolverSelfTest.kt
- NcpProfileSnapshotSelfTest.kt
- NcpProfileStoreSelfTest.kt
- NcpProfileComposerSelfTest.kt
- NcpProfileRevalidatorSelfTest.kt
- NcpActivationSnapshotDescriptorSelfTest.kt
- NcpActivationSnapshotDescriptorDecoderSelfTest.kt
- NcpActivationSnapshotBuilderSelfTest.kt

### Android integration

- `patches/android-integration-build.gradle.kts`
  -> `NeoCraft/android-integration/build.gradle.kts`
- `patches/AndroidGameDiscovery-artifact-digests.kt`
  -> `NeoCraft/android-integration/src/main/kotlin/org/neocraft/neomod/android/AndroidGameDiscovery.kt`
- `patches/AndroidActivationDescriptorAuthenticator.kt`
  -> `NeoCraft/android-integration/src/main/kotlin/org/neocraft/neomod/android/AndroidActivationDescriptorAuthenticator.kt`
- `patches/AndroidActivationDescriptorStore.kt`
  -> `NeoCraft/android-integration/src/main/kotlin/org/neocraft/neomod/android/AndroidActivationDescriptorStore.kt`

### Application entry point

- `patches/MainActivity-diagnostics.kt`
  -> `NeoCraft/app/src/main/java/org/neocraft/launcher/MainActivity.kt`

## Build logic generated during CI

The workflow appends JavaExec self-test task registrations to
`NeoCraft/neomod-core/build.gradle.kts`. These registrations should be
moved into a tracked Gradle build file or convention plugin before removing
the append step.

## Safe migration order

1. Obtain and inspect the exact archive and every referenced patch.
2. Compare each source against the extracted destination; detect duplicate
   declarations, package mismatches, and overwritten base files.
3. Add reviewed files to the normal source tree without deleting the old CI
   inputs yet.
4. Move generated self-test task registrations into tracked Gradle config.
5. Change CI to build directly from the checkout, with no archive extraction,
   patch application, or source-copy steps.
6. Run the full existing self-test set and `:app:assembleDebug`.
7. Compare the resulting APK metadata and SHA-256; test installation on a
   physical device separately.

Do not remove the archive or patches until a clean-checkout build passes.
