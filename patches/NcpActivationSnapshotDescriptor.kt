package org.neocraft.neomod.core

import java.nio.charset.StandardCharsets
import java.util.UUID

data class NcpActivationDescriptorPackage(
    val id: String,
    val version: String,
    val order: Int,
)

data class NcpActivationSnapshotDescriptor(
    val snapshotId: String,
    val profileId: String,
    val gameBuild: NcpGameBuildIdentity,
    val neoModApiVersion: String,
    val manifestSha256: String,
    val packages: List<NcpActivationDescriptorPackage>,
    val createdAtEpochMillis: Long,
)

/**
 * Platform-neutral descriptor contract. Authentication is deliberately not
 * implemented here; Android Keystore HMAC belongs in the Android module.
 */
object NcpActivationSnapshotDescriptorCodec {
    private val profileId = Regex("^[a-z][a-z0-9_-]{1,47}$")
    private val packageId = Regex("^[a-z][a-z0-9_]{1,47}$")
    private val sha256 = Regex("^[a-f0-9]{64}$")
    private const val MAX_PACKAGES = 256

    fun validate(value: NcpActivationSnapshotDescriptor): NcpActivationSnapshotDescriptor {
        val uuid = runCatching { UUID.fromString(value.snapshotId) }.getOrNull()
        if (uuid == null || uuid.toString() != value.snapshotId) invalid("snapshotId must be a canonical UUID")
        if (!profileId.matches(value.profileId)) invalid("profileId is invalid")
        val game = value.gameBuild
        if (game.packageName != "com.mojang.minecraftpe" || game.versionCode <= 0 ||
            !sha256.matches(game.apkSha256)) invalid("game build identity is invalid")
        NcpVersion.parse(value.neoModApiVersion)
        if (!sha256.matches(value.manifestSha256)) invalid("manifestSha256 is invalid")
        if (value.createdAtEpochMillis < 0) invalid("createdAtEpochMillis cannot be negative")
        if (value.packages.isEmpty() || value.packages.size > MAX_PACKAGES) invalid("package count is outside bounds")
        if (value.packages.map { it.id }.distinct().size != value.packages.size) invalid("package IDs must be unique")
        value.packages.forEachIndexed { index, item ->
            if (!packageId.matches(item.id) || item.order != index) invalid("package IDs and contiguous order are required")
            NcpVersion.parse(item.version)
        }
        return value
    }

    /** Deterministic UTF-8 bytes. Every field is restricted to delimiter-safe tokens. */
    fun canonicalBytes(value: NcpActivationSnapshotDescriptor): ByteArray {
        validate(value)
        val text = buildString {
            append("NEOCRAFT-ACTIVATION-DESCRIPTOR\\t1\\n")
            append(value.snapshotId).append('\\t').append(value.profileId).append('\\n')
            append(value.gameBuild.packageName).append('\\t').append(value.gameBuild.versionCode)
                .append('\\t').append(value.gameBuild.apkSha256).append('\\n')
            append(value.neoModApiVersion).append('\\t').append(value.manifestSha256).append('\\n')
            append(value.createdAtEpochMillis).append('\\n')
            value.packages.forEach { append(it.order).append('\\t').append(it.id)
                .append('\\t').append(it.version).append('\\n') }
        }
        return text.toByteArray(StandardCharsets.UTF_8)
    }

    private fun invalid(message: String): Nothing =
        throw NcpValidationException("NCP_DESCRIPTOR_INVALID", message)
}
