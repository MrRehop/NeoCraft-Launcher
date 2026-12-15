package org.neocraft.neomod.core

import java.util.UUID

private fun descriptorFixture() = NcpActivationSnapshotDescriptor(
    snapshotId = "123e4567-e89b-12d3-a456-426614174000",
    profileId = "survival_profile",
    gameBuild = NcpGameBuildIdentity(
        "com.mojang.minecraftpe", 972601301L, "a".repeat(64),
    ),
    neoModApiVersion = "1.0.0",
    manifestSha256 = "b".repeat(64),
    packages = listOf(
        NcpActivationDescriptorPackage("core_lib", "1.0.0", 0),
        NcpActivationDescriptorPackage("sample_mod", "2.1.0", 1),
    ),
    createdAtEpochMillis = 1_797_000_000_000L,
)

fun main() {
    val valid = descriptorFixture()
    val first = NcpActivationSnapshotDescriptorCodec.canonicalBytes(valid)
    val second = NcpActivationSnapshotDescriptorCodec.canonicalBytes(valid.copy())
    check(first.contentEquals(second)) { "canonical bytes must be deterministic" }
    check(first.toString(Charsets.UTF_8).contains("0\\tcore_lib\\t1.0.0"))
    check(first.toString(Charsets.UTF_8).contains("1\\tsample_mod\\t2.1.0"))
    check(runCatching {
        NcpActivationSnapshotDescriptorCodec.validate(valid.copy(packages = valid.packages.reversed()))
    }.exceptionOrNull() is NcpValidationException)
    check(runCatching {
        NcpActivationSnapshotDescriptorCodec.validate(valid.copy(manifestSha256 = "ABC"))
    }.exceptionOrNull() is NcpValidationException)
    check(runCatching {
        NcpActivationSnapshotDescriptorCodec.validate(valid.copy(
            packages = valid.packages + valid.packages.first(),
        ))
    }.exceptionOrNull() is NcpValidationException)
    check(runCatching {
        NcpActivationSnapshotDescriptorCodec.validate(valid.copy(snapshotId = "not-a-uuid"))
    }.exceptionOrNull() is NcpValidationException)
    println("NCP ACTIVATION DESCRIPTOR RESULT: 6/6 tests passed")
}
