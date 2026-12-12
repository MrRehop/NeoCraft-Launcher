package org.neocraft.neomod.core

import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

/** Independently re-reads a published snapshot before a future runtime hand-off. */
object NcpActivationSnapshotVerifier {
    private const val MAX_MANIFEST_BYTES = 4 * 1024 * 1024
    private const val MAX_FILES = 65_536
    private val idPattern = Regex("^[a-z][a-z0-9_]{1,47}$")
    private val versionPattern = Regex("^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$")
    private val hashPattern = Regex("^[a-f0-9]{64}$")

    fun verify(snapshot: NcpActivationSnapshotBuilder.Snapshot) {
        val root = snapshot.directory.toPath().toAbsolutePath().normalize()
        if (Files.isSymbolicLink(root) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) ||
            root.fileName.toString() != snapshot.id) {
            fail("NCP_SNAPSHOT_INVALID", "snapshot directory is missing, unsafe, or has the wrong ID")
        }
        val manifest = root.resolve("snapshot.manifest")
        if (Files.isSymbolicLink(manifest) || !Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS)) {
            fail("NCP_SNAPSHOT_INVALID", "snapshot manifest is missing or unsafe")
        }
        val size = Files.size(manifest)
        if (size <= 0 || size > MAX_MANIFEST_BYTES) fail("NCP_SNAPSHOT_INVALID", "manifest size outside bounds")
        val text = try { Files.readString(manifest, Charsets.UTF_8) }
        catch (error: IOException) {
            throw NcpValidationException("NCP_SNAPSHOT_IO", error.message ?: "cannot read snapshot manifest")
        }
        if ('\r' in text || !text.endsWith('\n')) fail("NCP_SNAPSHOT_INVALID", "manifest must use canonical LF records")
        val lines = text.split('\n').dropLast(1)
        if (lines.firstOrNull() != "NEOCRAFT-ACTIVATION-SNAPSHOT\t1") {
            fail("NCP_SNAPSHOT_INVALID", "unsupported snapshot manifest header")
        }
        val rows = lines.drop(1)
        if (rows.size > MAX_FILES || rows.size != snapshot.files.size) {
            fail("NCP_FILE_INVENTORY_MISMATCH", "manifest record count differs from snapshot metadata or limit")
        }
        val parsed = ArrayList<NcpActivationSnapshotBuilder.SnapshotFile>(rows.size)
        var previousOrder = -1
        val seen = HashSet<String>()
        for (row in rows) {
            val fields = row.split('\t')
            if (fields.size != 6) fail("NCP_SNAPSHOT_INVALID", "malformed manifest row")
            val order = fields[0].toIntOrNull() ?: fail("NCP_SNAPSHOT_INVALID", "invalid package order")
            val packageId = fields[1]
            val version = fields[2]
            val relative = fields[3]
            val fileSize = fields[4].toLongOrNull() ?: fail("NCP_SNAPSHOT_INVALID", "invalid file size")
            val hash = fields[5]
            if (order < 0 || order < previousOrder || !idPattern.matches(packageId) ||
                !versionPattern.matches(version) || fileSize < 0 || !hashPattern.matches(hash)) {
                fail("NCP_SNAPSHOT_INVALID", "invalid or unordered manifest record")
            }
            previousOrder = order
            val parts = relative.split('/')
            if (!relative.startsWith("content/") || '\\' in relative || ':' in relative ||
                parts.any { it.isEmpty() || it == "." || it == ".." }) {
                fail("NCP_PATH_UNSAFE", "manifest contains an unsafe relative path")
            }
            if (!seen.add("$packageId/$version/$relative")) {
                fail("NCP_FILE_INVENTORY_MISMATCH", "duplicate manifest path")
            }
            parsed += NcpActivationSnapshotBuilder.SnapshotFile(packageId, version, order, relative, fileSize, hash)
        }
        val metadata = snapshot.files.sortedWith(
            compareBy<NcpActivationSnapshotBuilder.SnapshotFile> { it.packageOrder }.thenBy { it.path },
        )
        if (parsed != metadata) fail("NCP_FILE_INVENTORY_MISMATCH", "manifest differs from snapshot metadata")

        val expectedPaths = parsed.map { "${it.packageId}/${it.packageVersion}/${it.path}" }.toSet()
        val actualPaths = LinkedHashSet<String>()
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (Files.isSymbolicLink(dir) || !attrs.isDirectory) {
                    fail("NCP_SNAPSHOT_INVALID", "unsafe directory in snapshot")
                }
                return FileVisitResult.CONTINUE
            }
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (Files.isSymbolicLink(file) || !attrs.isRegularFile) {
                    fail("NCP_SNAPSHOT_INVALID", "non-regular file in snapshot")
                }
                val relative = root.relativize(file).joinToString("/") { it.toString() }
                if (relative != "snapshot.manifest" && !actualPaths.add(relative)) {
                    fail("NCP_FILE_INVENTORY_MISMATCH", "duplicate snapshot file")
                }
                return FileVisitResult.CONTINUE
            }
        })
        if (actualPaths != expectedPaths) fail("NCP_FILE_INVENTORY_MISMATCH", "snapshot inventory differs from manifest")

        for (record in parsed) {
            val file = root.resolve(record.packageId).resolve(record.packageVersion).resolve(record.path).normalize()
            if (!file.startsWith(root) || Files.isSymbolicLink(file) ||
                !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                fail("NCP_SNAPSHOT_INVALID", "snapshot payload is missing or unsafe")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var count = 0L
            try {
                Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS).use { input ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        count += read
                        if (count > record.size) fail("NCP_HASH_MISMATCH", "payload exceeds manifest size")
                        digest.update(buffer, 0, read)
                    }
                }
            } catch (error: IOException) {
                throw NcpValidationException("NCP_SNAPSHOT_IO", error.message ?: "cannot read snapshot payload")
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (count != record.size || hash != record.sha256) {
                fail("NCP_HASH_MISMATCH", "payload does not match manifest size and SHA-256")
            }
        }
    }

    private fun fail(code: String, message: String): Nothing =
        throw NcpValidationException(code, message)
}
