package org.neocraft.neomod.core

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.FileVisitResult
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.UUID

/**
 * Creates a private, data-only copy of a verified dependency plan.
 *
 * The result is an integrity-checked snapshot, not an executable mod loader.
 * Callers must keep the returned directory immutable after publication.
 */
object NcpActivationSnapshotBuilder {
    data class SnapshotFile(
        val packageId: String,
        val packageVersion: String,
        val packageOrder: Int,
        val path: String,
        val size: Long,
        val sha256: String,
    )

    data class Snapshot(
        val id: String,
        val directory: File,
        val files: List<SnapshotFile>,
    )

    fun build(plan: NcpInstalledPackagePlan, snapshotsDirectory: File): Snapshot {
        val root = snapshotsDirectory.toPath().toAbsolutePath().normalize()
        ensureDirectory(root)
        if (Files.isSymbolicLink(root) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            fail("NCP_SNAPSHOT_PATH_INVALID", "snapshot root must be a regular directory")
        }

        val id = UUID.randomUUID().toString()
        val staging = root.resolve(".staging-$id")
        val destination = root.resolve(id)
        Files.createDirectory(staging)
        var published = false
        try {
            val result = ArrayList<SnapshotFile>()
            val seen = HashSet<String>()
            for ((packageOrder, installed) in plan.selectedPackages.withIndex()) {
                if (installed.id != installed.manifest.id || installed.version != installed.manifest.version) {
                    fail("NCP_STORE_INVALID", "package identity differs from its manifest")
                }
                val sourceRoot = installed.directory.toPath().toAbsolutePath().normalize()
                if (Files.isSymbolicLink(sourceRoot) ||
                    !Files.isDirectory(sourceRoot, LinkOption.NOFOLLOW_LINKS)) {
                    fail("NCP_STORE_INVALID", "package directory is not a regular directory")
                }
                verifyPackageTree(sourceRoot, installed.files.map { it.path }.toSet() + "manifest.json")
                val packageTarget = staging.resolve(installed.id).resolve(installed.version)
                Files.createDirectories(packageTarget)

                for (record in installed.files) {
                    val relative = Path.of(record.path)
                    if (relative.isAbsolute || relative.any { it.toString() == "." || it.toString() == ".." }) {
                        fail("NCP_PATH_UNSAFE", "non-canonical package path")
                    }
                    val source = sourceRoot.resolve(relative).normalize()
                    if (!source.startsWith(sourceRoot) || source == sourceRoot) {
                        fail("NCP_PATH_UNSAFE", "package file escapes its package directory")
                    }
                    var parent = sourceRoot
                    for (part in sourceRoot.relativize(source)) {
                        parent = parent.resolve(part)
                        if (Files.isSymbolicLink(parent)) {
                            fail("NCP_STORE_INVALID", "symbolic link in installed package")
                        }
                    }
                    if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
                        fail("NCP_STORE_INVALID", "listed package file is missing or not regular")
                    }

                    val key = installed.id + "/" + installed.version + "/" + record.path
                    if (!seen.add(key)) fail("NCP_FILE_INVENTORY_MISMATCH", "duplicate snapshot path")
                    val target = packageTarget.resolve(relative).normalize()
                    if (!target.startsWith(packageTarget)) fail("NCP_PATH_UNSAFE", "snapshot path escapes destination")
                    Files.createDirectories(target.parent)

                    val digest = MessageDigest.getInstance("SHA-256")
                    var count = 0L
                    Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS).use { input ->
                        Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                count += read
                                if (count > record.size) fail("NCP_FILE_INVENTORY_MISMATCH", "file grew while snapshotting")
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    val hash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (count != record.size || hash != record.sha256) {
                        fail("NCP_HASH_MISMATCH", "package file changed while creating activation snapshot")
                    }
                    result += SnapshotFile(installed.id, installed.version, packageOrder, record.path, count, hash)
                }
            }

            // Preserve the resolver's dependency-first package order. Sort only
            // paths inside each package so the manifest remains deterministic.
            val manifest = result.sortedWith(compareBy<SnapshotFile> { it.packageOrder }
                .thenBy { it.path })
            val manifestText = buildString {
                append("NEOCRAFT-ACTIVATION-SNAPSHOT\t1\n")
                for (file in manifest) {
                    append(file.packageOrder).append('\t').append(file.packageId).append('\t')
                        .append(file.packageVersion).append('\t').append(file.path).append('\t').append(file.size).append('\t')
                        .append(file.sha256).append('\n')
                }
            }
            Files.writeString(staging.resolve("snapshot.manifest"), manifestText,
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
            try {
                Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                fail("NCP_SNAPSHOT_IO", "filesystem does not support atomic snapshot publication")
            }
            published = true
            return Snapshot(id, destination.toFile(), manifest)
        } catch (error: NcpValidationException) {
            throw error
        } catch (error: IOException) {
            throw NcpValidationException("NCP_SNAPSHOT_IO", error.message ?: "snapshot I/O failed")
        } finally {
            if (!published) deleteTree(staging)
        }
    }

    /**
     * Rejects package-tree drift relative to the installed manifest inventory.
     * Empty directories are tolerated; every file must be either manifest.json
     * or a listed, verified payload file. The walk does not follow symlinks.
     */
    private fun verifyPackageTree(sourceRoot: Path, expectedFiles: Set<String>) {
        val actualFiles = LinkedHashSet<String>()
        Files.walkFileTree(sourceRoot, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (Files.isSymbolicLink(dir) || !attrs.isDirectory) {
                    fail("NCP_STORE_INVALID", "unsafe directory in installed package")
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (Files.isSymbolicLink(file) || !attrs.isRegularFile) {
                    fail("NCP_STORE_INVALID", "non-regular file in installed package")
                }
                val relative = sourceRoot.relativize(file).joinToString("/") { it.toString() }
                if (!actualFiles.add(relative)) {
                    fail("NCP_FILE_INVENTORY_MISMATCH", "duplicate installed package path")
                }
                return FileVisitResult.CONTINUE
            }
        })
        if (actualFiles != expectedFiles) {
            fail("NCP_FILE_INVENTORY_MISMATCH", "installed package tree differs from verified inventory")
        }
    }

    private fun ensureDirectory(path: Path) {
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(path) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                fail("NCP_SNAPSHOT_PATH_INVALID", "snapshot root is not a regular directory")
            }
        } else {
            Files.createDirectories(path)
        }
    }

    private fun deleteTree(path: Path) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
        Files.walk(path).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    private fun fail(code: String, message: String): Nothing =
        throw NcpValidationException(code, message)
}
