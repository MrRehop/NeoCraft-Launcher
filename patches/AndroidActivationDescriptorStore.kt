package org.neocraft.neomod.android

import android.util.AtomicFile
import org.neocraft.neomod.core.NcpActivationSnapshotDescriptor
import org.neocraft.neomod.core.NcpActivationSnapshotDescriptorCodec
import org.neocraft.neomod.core.NcpActivationSnapshotDescriptorDecoder
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/**
 * Atomic, app-private persistence for an authenticated activation descriptor.
 *
 * The caller must provide a directory under Context.noBackupFilesDir. This class
 * stores one bounded envelope so descriptor bytes and their HMAC cannot be
 * independently replaced by a partial two-file update.
 */
class AndroidActivationDescriptorStore(
    noBackupDirectory: File,
    private val authenticator: AndroidActivationDescriptorAuthenticator =
        AndroidActivationDescriptorAuthenticator(),
) {
    private val file: AtomicFile

    init {
        require(noBackupDirectory.isDirectory || noBackupDirectory.mkdirs()) {
            "Unable to create NeoCraft no-backup directory"
        }
        require(noBackupDirectory.canonicalFile == noBackupDirectory.absoluteFile.canonicalFile) {
            "Invalid storage directory"
        }
        file = AtomicFile(File(noBackupDirectory, FILE_NAME))
    }

    /** Authenticates before writing and commits the complete envelope atomically. */
    @Synchronized
    fun save(descriptor: NcpActivationSnapshotDescriptor) {
        val bytes = NcpActivationSnapshotDescriptorCodec.canonicalBytes(descriptor)
        require(bytes.isNotEmpty() && bytes.size <= MAX_DESCRIPTOR_BYTES) {
            "Descriptor size outside storage bounds"
        }
        val tag = authenticator.authenticate(bytes)
        val output = file.startWrite()
        try {
            DataOutputStream(output).use { stream ->
                stream.writeInt(MAGIC)
                stream.writeInt(bytes.size)
                stream.write(bytes)
                stream.writeInt(tag.size)
                stream.write(tag)
                stream.flush()
            }
            file.finishWrite(output)
        } catch (error: Throwable) {
            file.failWrite(output)
            throw error
        }
    }

    /**
     * Returns null only when no descriptor exists. Corruption, invalid HMAC,
     * missing Keystore key, or non-canonical content throws and fails closed.
     */
    @Synchronized
    fun load(): NcpActivationSnapshotDescriptor? {
        if (!file.baseFile.exists() && !file.backupFile.exists()) return null
        DataInputStream(file.openRead()).use { stream ->
            if (stream.readInt() != MAGIC) throw IOException("Unknown activation descriptor envelope")
            val length = stream.readInt()
            if (length !in 1..MAX_DESCRIPTOR_BYTES) throw IOException("Descriptor length outside bounds")
            val bytes = ByteArray(length)
            stream.readFully(bytes)
            val tagLength = stream.readInt()
            if (tagLength != HMAC_BYTES) throw IOException("Invalid descriptor HMAC length")
            val tag = ByteArray(tagLength)
            stream.readFully(tag)
            if (stream.read() != -1) throw IOException("Trailing activation descriptor data")
            if (!authenticator.verify(bytes, tag)) throw SecurityException("Activation descriptor authentication failed")
            return NcpActivationSnapshotDescriptorDecoder.decode(bytes)
        }
    }

    /** Explicitly removes the stored descriptor; does not delete or rotate the Keystore key. */
    @Synchronized
    fun delete() {
        file.delete()
    }

    companion object {
        private const val FILE_NAME = "activation-descriptor-v1.bin"
        private const val MAGIC = 0x4E434431 // NCD1
        private const val MAX_DESCRIPTOR_BYTES = 64 * 1024
        private const val HMAC_BYTES = 32
    }
}
