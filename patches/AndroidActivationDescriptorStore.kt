package org.neocraft.neomod.android

import android.content.Context
import android.util.AtomicFile
import org.neocraft.neomod.core.NcpActivationSnapshotDescriptor
import org.neocraft.neomod.core.NcpActivationSnapshotDescriptorCodec
import org.neocraft.neomod.core.NcpActivationSnapshotDescriptorDecoder
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Atomic, app-private persistence for an authenticated activation descriptor.
 *
 * Prefer [fromContext] so the store is rooted beneath Context.noBackupFilesDir.
 * The File constructor remains available for controlled tests and callers that
 * already enforce the no-backup directory boundary.
 *
 * Descriptor bytes and HMAC are stored in one bounded envelope. A process-wide
 * lock serializes all instances in this process; cross-process access is unsupported.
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
        file = AtomicFile(File(noBackupDirectory, FILE_NAME))
    }

    /** Authenticates before writing and atomically commits the complete envelope. */
    fun save(descriptor: NcpActivationSnapshotDescriptor) = withProcessLock {
        val bytes = NcpActivationSnapshotDescriptorCodec.canonicalBytes(descriptor)
        require(bytes.isNotEmpty() && bytes.size <= MAX_DESCRIPTOR_BYTES) {
            "Descriptor size outside storage bounds"
        }
        val tag = authenticator.authenticate(bytes)
        val output = file.startWrite()
        try {
            val stream = DataOutputStream(output)
            stream.writeInt(MAGIC)
            stream.writeInt(bytes.size)
            stream.write(bytes)
            stream.writeInt(tag.size)
            stream.write(tag)
            stream.flush()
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
    fun load(): NcpActivationSnapshotDescriptor? = withProcessLock {
        val input = try {
            file.openRead()
        } catch (_: FileNotFoundException) {
            return@withProcessLock null
        }
        DataInputStream(input).use { stream ->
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
            if (!authenticator.verify(bytes, tag)) {
                throw SecurityException("Activation descriptor authentication failed")
            }
            NcpActivationSnapshotDescriptorDecoder.decode(bytes)
        }
    }

    /** Removes only the stored descriptor; the Keystore key remains untouched. */
    fun delete() = withProcessLock {
        file.delete()
    }

    private inline fun <T> withProcessLock(block: () -> T): T =
        synchronized(PROCESS_LOCK, block)

    companion object {
        private val PROCESS_LOCK = Any()
        private const val FILE_NAME = "activation-descriptor-v1.bin"
        private const val MAGIC = 0x4E434431 // NCD1
        private const val MAX_DESCRIPTOR_BYTES = 64 * 1024
        private const val HMAC_BYTES = 32

        /**
         * Creates the store under the app's OS-managed no-backup directory.
         * Uses applicationContext so the store does not retain an Activity.
         */
        @JvmStatic
        @JvmOverloads
        fun fromContext(
            context: Context,
            authenticator: AndroidActivationDescriptorAuthenticator =
                AndroidActivationDescriptorAuthenticator(),
        ): AndroidActivationDescriptorStore {
            val directory = File(context.applicationContext.noBackupFilesDir, "neomod/activation")
            return AndroidActivationDescriptorStore(directory, authenticator)
        }
    }
}
