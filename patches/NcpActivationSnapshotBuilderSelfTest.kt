package org.neocraft.neomod.core

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private fun snapshotTestHash(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun snapshotTestPackage(
    root: File,
    payload: ByteArray,
    id: String = "sample_mod",
    dependenciesJson: String = "[]",
): File {
    val manifest = """
        {
          "format":"org.neocraft.ncp",
          "formatVersion":1,
          "id":"$id",
          "name":"Sample",
          "publisher":"NeoCraft Tests",
          "version":"1.0.0",
          "api":{"versionRange":">=1.0.0 <2.0.0"},
          "capabilities":[],
          "dependencies":$dependenciesJson,
          "optionalDependencies":[],
          "conflicts":[],
          "content":[],
          "files":[{"path":"content/data.bin","size":${payload.size},"sha256":"${snapshotTestHash(payload)}"}],
          "extensions":{}
        }
    """.trimIndent()
    val archive = File.createTempFile("ncp-snapshot-", ".ncp", root)
    ZipOutputStream(archive.outputStream()).use { zip ->
        zip.putNextEntry(ZipEntry("manifest.json"))
        zip.write(manifest.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        zip.putNextEntry(ZipEntry("content/data.bin"))
        zip.write(payload)
        zip.closeEntry()
    }
    return archive
}

private data class SnapshotFixture(
    val root: File,
    val store: NcpPackageStore,
    val plan: NcpInstalledPackagePlan,
    val sourceFile: File,
)

private fun newSnapshotFixture(): SnapshotFixture {
    val root = Files.createTempDirectory("ncp-activation-snapshot-test-").toFile()
    val store = NcpPackageStore(File(root, "store"))
    val payload = "verified-payload".toByteArray(Charsets.UTF_8)
    val archive = snapshotTestPackage(root, payload)
    try {
        store.install(archive)
    } finally {
        archive.delete()
    }
    val plan = NcpInstalledPackagePlanResolver.resolve(
        store,
        listOf(NcpDependency("sample_mod", "1.0.0")),
        "1.0.0",
    )
    return SnapshotFixture(
        root,
        store,
        plan,
        File(root, "store/packages/sample_mod/1.0.0/content/data.bin"),
    )
}

private fun expectSnapshotError(code: String, block: () -> Unit) {
    val error = runCatching(block).exceptionOrNull()
    check(error is NcpValidationException && error.code == code) {
        "expected $code, got ${error?.javaClass?.simpleName}: ${error?.message}"
    }
}

fun main() {
    val tests = listOf(
        "snapshot copies exact verified bytes and publishes a manifest" to {
            val fixture = newSnapshotFixture()
            try {
                val output = File(fixture.root, "snapshots")
                val snapshot = NcpActivationSnapshotBuilder.build(fixture.plan, output)
                val copied = File(snapshot.directory, "sample_mod/1.0.0/content/data.bin")
                check(copied.readBytes().contentEquals(fixture.sourceFile.readBytes()))
                check(snapshot.files.size == 1)
                check(snapshot.files.single().sha256 == snapshotTestHash(copied.readBytes()))
                check(snapshot.files.single().packageOrder == 0)
                val manifestLine = File(snapshot.directory, "snapshot.manifest").readLines().last { it.isNotEmpty() }
                check(manifestLine.startsWith("0\tsample_mod\t1.0.0\tcontent/data.bin\t"))
                check(File(snapshot.directory, "snapshot.manifest").isFile)
                check(snapshot.directory.parentFile == output)
                check(output.listFiles()!!.map { it.name } == listOf(snapshot.id))
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "snapshot preserves dependency-first order across multiple packages" to {
            val root = Files.createTempDirectory("ncp-activation-order-test-").toFile()
            try {
                val store = NcpPackageStore(File(root, "store"))
                val libraryPayload = "library-payload".toByteArray(Charsets.UTF_8)
                val rootPayload = "root-payload".toByteArray(Charsets.UTF_8)
                val libraryArchive = snapshotTestPackage(root, libraryPayload, id = "core_lib")
                val rootArchive = snapshotTestPackage(
                    root, rootPayload, id = "sample_mod",
                    dependenciesJson = """[{"id":"core_lib","versionRange":"1.0.0"}]""",
                )
                try {
                    store.install(rootArchive)
                    store.install(libraryArchive)
                } finally {
                    rootArchive.delete()
                    libraryArchive.delete()
                }
                val plan = NcpInstalledPackagePlanResolver.resolve(
                    store, listOf(NcpDependency("sample_mod", "1.0.0")), "1.0.0",
                )
                check(plan.selectedPackages.map { it.id } == listOf("core_lib", "sample_mod"))
                val snapshot = NcpActivationSnapshotBuilder.build(plan, File(root, "snapshots"))
                check(snapshot.files.map { it.packageId }.distinct() == listOf("core_lib", "sample_mod"))
                check(snapshot.files.map { it.packageOrder }.distinct() == listOf(0, 1))
                val rows = File(snapshot.directory, "snapshot.manifest").readLines().filter { it.isNotEmpty() }.drop(1)
                check(rows.size == 2)
                check(rows[0].startsWith("0\tcore_lib\t1.0.0\t"))
                check(rows[1].startsWith("1\tsample_mod\t1.0.0\t"))
            } finally {
                root.deleteRecursively()
            }
        },
        "snapshot rejects payload changed after plan verification and removes staging" to {
            val fixture = newSnapshotFixture()
            try {
                fixture.sourceFile.writeText("tampered")
                val output = File(fixture.root, "snapshots")
                expectSnapshotError("NCP_HASH_MISMATCH") {
                    NcpActivationSnapshotBuilder.build(fixture.plan, output)
                }
                check(!output.exists() || output.listFiles().orEmpty().isEmpty())
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "snapshot rejects an unlisted file added after package verification" to {
            val fixture = newSnapshotFixture()
            try {
                File(fixture.sourceFile.parentFile, "unexpected.bin").writeText("unlisted")
                expectSnapshotError("NCP_FILE_INVENTORY_MISMATCH") {
                    NcpActivationSnapshotBuilder.build(fixture.plan, File(fixture.root, "snapshots"))
                }
                val output = File(fixture.root, "snapshots")
                check(!output.exists() || output.listFiles().orEmpty().isEmpty())
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "snapshot rejects a symbolic link in installed package payload" to {
            val fixture = newSnapshotFixture()
            try {
                val outside = File(fixture.root, "outside.bin")
                outside.writeText("outside")
                Files.delete(fixture.sourceFile.toPath())
                Files.createSymbolicLink(fixture.sourceFile.toPath(), outside.toPath())
                expectSnapshotError("NCP_STORE_INVALID") {
                    NcpActivationSnapshotBuilder.build(fixture.plan, File(fixture.root, "snapshots"))
                }
            } finally {
                fixture.root.deleteRecursively()
            }
        },

        "snapshot verifier accepts an intact published snapshot" to {
            val fixture = newSnapshotFixture()
            try {
                val snapshot = NcpActivationSnapshotBuilder.build(fixture.plan, File(fixture.root, "snapshots"))
                NcpActivationSnapshotVerifier.verify(snapshot)
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "snapshot verifier rejects changed payload bytes" to {
            val fixture = newSnapshotFixture()
            try {
                val snapshot = NcpActivationSnapshotBuilder.build(fixture.plan, File(fixture.root, "snapshots"))
                File(snapshot.directory, "sample_mod/1.0.0/content/data.bin").writeText("changed")
                expectSnapshotError("NCP_HASH_MISMATCH") { NcpActivationSnapshotVerifier.verify(snapshot) }
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "snapshot verifier rejects unlisted files" to {
            val fixture = newSnapshotFixture()
            try {
                val snapshot = NcpActivationSnapshotBuilder.build(fixture.plan, File(fixture.root, "snapshots"))
                File(snapshot.directory, "unexpected.bin").writeText("extra")
                expectSnapshotError("NCP_FILE_INVENTORY_MISMATCH") { NcpActivationSnapshotVerifier.verify(snapshot) }
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "snapshot verifier rejects traversal in manifest" to {
            val fixture = newSnapshotFixture()
            try {
                val snapshot = NcpActivationSnapshotBuilder.build(fixture.plan, File(fixture.root, "snapshots"))
                val manifest = File(snapshot.directory, "snapshot.manifest")
                manifest.writeText(manifest.readText().replace("content/data.bin", "content/../escape.bin"))
                expectSnapshotError("NCP_PATH_UNSAFE") { NcpActivationSnapshotVerifier.verify(snapshot) }
            } finally {
                fixture.root.deleteRecursively()
            }
        },
    )
    tests.forEach { (name, testCase) ->
        testCase()
        println("PASS: $name")
    }
    println("NCP ACTIVATION SNAPSHOT RESULT: ${tests.size}/${tests.size} tests passed")
}
