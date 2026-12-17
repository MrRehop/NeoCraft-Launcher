package org.neocraft.neomod.core

fun main() {
    val descriptor = NcpActivationSnapshotDescriptor(
        snapshotId = "123e4567-e89b-12d3-a456-426614174000",
        profileId = "decoder_test",
        gameBuild = NcpGameBuildIdentity("com.mojang.minecraftpe", 1L, "a".repeat(64)),
        neoModApiVersion = "1.0.0",
        manifestSha256 = "b".repeat(64),
        packages = listOf(
            NcpActivationDescriptorPackage("core_lib", "1.0.0", 0),
            NcpActivationDescriptorPackage("sample_mod", "2.0.0", 1),
        ),
        createdAtEpochMillis = 1L,
    )
    val bytes = NcpActivationSnapshotDescriptorCodec.canonicalBytes(descriptor)
    check(NcpActivationSnapshotDescriptorDecoder.decode(bytes) == descriptor)
    check(runCatching { NcpActivationSnapshotDescriptorDecoder.decode(bytes + byteArrayOf(0)) }.isFailure)
    check(runCatching { NcpActivationSnapshotDescriptorDecoder.decode(bytes.copyOf(bytes.size - 1)) }.isFailure)
    check(runCatching { NcpActivationSnapshotDescriptorDecoder.decode(byteArrayOf(0xC3.toByte(), 0x28)) }.isFailure)
    val reordered = bytes.toString(Charsets.UTF_8).replace("0\tcore_lib", "1\tcore_lib")
        .replace("1\tsample_mod", "0\tsample_mod").toByteArray(Charsets.UTF_8)
    check(runCatching { NcpActivationSnapshotDescriptorDecoder.decode(reordered) }.isFailure)
    check(runCatching { NcpActivationSnapshotDescriptorDecoder.decode(ByteArray(64 * 1024 + 1)) }.isFailure)

    // Additional strictness cases: line endings, field counts, decimal canonicality and overflow.
    val text = bytes.toString(Charsets.UTF_8)
    check(runCatching {
        NcpActivationSnapshotDescriptorDecoder.decode(text.replace("\\n", "\\r\\n").toByteArray(Charsets.UTF_8))
    }.isFailure) { "CRLF must be rejected" }

    val extraField = text.replaceFirst(
        "com.mojang.minecraftpe\\t1\\t",
        "com.mojang.minecraftpe\\t1\\t" + "a".repeat(64) + "\\textra",
    )
    check(runCatching {
        NcpActivationSnapshotDescriptorDecoder.decode(extraField.toByteArray(Charsets.UTF_8))
    }.isFailure) { "extra game identity field must be rejected" }

    val rows = text.split('\\n').toMutableList()
    rows[4] = "01"
    check(runCatching {
        NcpActivationSnapshotDescriptorDecoder.decode(rows.joinToString("\\n").toByteArray(Charsets.UTF_8))
    }.isFailure) { "leading-zero timestamp must be rejected" }

    val overflowRows = text.split('\\n').toMutableList()
    overflowRows[4] = "9223372036854775808"
    check(runCatching {
        NcpActivationSnapshotDescriptorDecoder.decode(overflowRows.joinToString("\\n").toByteArray(Charsets.UTF_8))
    }.isFailure) { "overflow timestamp must be rejected" }

    val noPackageRows = text.split('\\n').dropLast(2).toMutableList().apply { add("") }
    check(runCatching {
        NcpActivationSnapshotDescriptorDecoder.decode(noPackageRows.joinToString("\\n").toByteArray(Charsets.UTF_8))
    }.isFailure) { "descriptor without package rows must be rejected" }

    println("NCP ACTIVATION DESCRIPTOR DECODER RESULT: 11/11 tests passed")
}
