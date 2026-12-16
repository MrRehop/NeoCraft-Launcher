package org.neocraft.neomod.core

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/** Strict inverse of DescriptorCodec.canonicalBytes; accepts canonical bytes only. */
object NcpActivationSnapshotDescriptorDecoder {
    private const val MAX_BYTES = 64 * 1024
    private const val MAX_PACKAGES = 256
    private const val HEADER = "NEOCRAFT-ACTIVATION-DESCRIPTOR\t1"

    fun decode(bytes: ByteArray): NcpActivationSnapshotDescriptor {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) invalid("descriptor size outside bounds")
        val text = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            invalid("descriptor is not valid UTF-8")
        }
        if ('\r' in text || !text.endsWith('\n')) invalid("descriptor must use canonical LF records")
        val lines = text.split('\n').dropLast(1)
        if (lines.size < 6 || lines.size > 5 + MAX_PACKAGES) invalid("descriptor record count outside bounds")
        if (lines[0] != HEADER) invalid("unsupported descriptor header")
        val identity = fields(lines[1], 2)
        val game = fields(lines[2], 3)
        val api = fields(lines[3], 2)
        val timestamp = decimal(lines[4], "createdAtEpochMillis")
        val packageRows = lines.drop(5)
        if (packageRows.isEmpty() || packageRows.size > MAX_PACKAGES) invalid("package count outside bounds")
        val packages = packageRows.mapIndexed { index, line ->
            val row = fields(line, 3)
            val order = decimal(row[0], "package order")
            if (order != index.toLong()) invalid("package order must be contiguous and canonical")
            NcpActivationDescriptorPackage(row[1], row[2], order.toInt())
        }
        val versionCode = decimal(game[1], "game versionCode")
        val descriptor = NcpActivationSnapshotDescriptor(
            snapshotId = identity[0],
            profileId = identity[1],
            gameBuild = NcpGameBuildIdentity(game[0], versionCode, game[2]),
            neoModApiVersion = api[0],
            manifestSha256 = api[1],
            packages = packages,
            createdAtEpochMillis = timestamp,
        )
        try {
            NcpActivationSnapshotDescriptorCodec.validate(descriptor)
            val canonical = NcpActivationSnapshotDescriptorCodec.canonicalBytes(descriptor)
            if (!canonical.contentEquals(bytes)) invalid("descriptor encoding is not canonical")
        } catch (error: NcpValidationException) {
            throw error
        }
        return descriptor
    }

    private fun fields(line: String, expected: Int): List<String> {
        val result = line.split('\t')
        if (result.size != expected || result.any { it.isEmpty() }) invalid("malformed descriptor record")
        return result
    }

    private fun decimal(value: String, name: String): Long {
        if (!value.matches(Regex("^(0|[1-9][0-9]*)$"))) invalid("$name is not canonical decimal")
        return value.toLongOrNull() ?: invalid("$name is outside numeric bounds")
    }

    private fun invalid(message: String): Nothing =
        throw NcpValidationException("NCP_DESCRIPTOR_INVALID", message)
}
