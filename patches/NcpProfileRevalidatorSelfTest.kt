package org.neocraft.neomod.core

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private data class RevalidationFixture(
    val root: File,
    val packageStore: NcpPackageStore,
    val profileStore: NcpProfileStore,
    val currentBuild: NcpGameBuildIdentity,
    val snapshot: NcpProfileSnapshot,
)

private fun revalidationHash(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun revalidationArchive(
    root: File,
    id: String,
    version: String,
    payload: String,
    dependencies: List<NcpDependency> = emptyList(),
): File {
    val bytes = payload.toByteArray(Charsets.UTF_8)
    val dependencyJson = dependencies.joinToString(",") { dependency ->
        "{\"id\":\"" + dependency.id + "\",\"versionRange\":\"" + dependency.versionRange + "\"}"
    }
    val manifest = """
        {
          "format":"org.neocraft.ncp",
          "formatVersion":1,
          "id":"__ID__",
          "name":"__ID__",
          "publisher":"NeoCraft Revalidation Tests",
          "version":"__VERSION__",
          "api":{"versionRange":">=1.0.0 <2.0.0"},
          "capabilities":[],
          "dependencies":[__DEPENDENCIES__],
          "optionalDependencies":[],
          "conflicts":[],
          "content":[],
          "files":[{"path":"content/data.txt","size":__SIZE__,"sha256":"__HASH__"}],
          "extensions":{}
        }
    """.trimIndent()
        .replace("__ID__", id)
        .replace("__VERSION__", version)
        .replace("__DEPENDENCIES__", dependencyJson)
        .replace("__SIZE__", bytes.size.toString())
        .replace("__HASH__", revalidationHash(bytes))
        .toByteArray(Charsets.UTF_8)
    val archive = File.createTempFile("ncp-revalidation-", ".ncp", root)
    ZipOutputStream(archive.outputStream()).use { zip ->
        zip.putNextEntry(ZipEntry("manifest.json"))
        zip.write(manifest)
        zip.closeEntry()
        zip.putNextEntry(ZipEntry("content/data.txt"))
        zip.write(bytes)
        zip.closeEntry()
    }
    return archive
}

private fun installRevalidationPackage(
    root: File,
    store: NcpPackageStore,
    id: String,
    version: String,
    payload: String,
    dependencies: List<NcpDependency> = emptyList(),
) {
    val archive = revalidationArchive(root, id, version, payload, dependencies)
    try {
        store.install(archive)
    } finally {
        archive.delete()
    }
}

private fun newRevalidationFixture(): RevalidationFixture {
    val root = Files.createTempDirectory("ncp-profile-revalidation-").toFile()
    val packageStore = NcpPackageStore(File(root, "ncp-store"))
    val currentBuild = NcpGameBuildIdentity(
        "com.mojang.minecraftpe",
        972601301L,
        "a".repeat(64),
    )
    installRevalidationPackage(
        root,
        packageStore,
        "root",
        "1.0.0",
        "root",
        listOf(NcpDependency("library", ">=1.0.0 <2.0.0")),
    )
    installRevalidationPackage(root, packageStore, "library", "1.0.0", "library")
    val profileStore = NcpProfileStore(File(root, "profile-store"))
    val draft = NcpProfileDraft(
        profileId = "survival",
        displayName = "Survival",
        gameBuild = currentBuild,
        neoModApiVersion = "1.0.0",
        requestedPackages = listOf(NcpDependency("root", "1.0.0")),
    )
    val composition = NcpProfileComposer.compose(draft, packageStore)
    profileStore.create(composition.snapshot, composition.plan)
    return RevalidationFixture(root, packageStore, profileStore, currentBuild, composition.snapshot)
}

private fun expectRevalidationError(code: String, block: () -> Unit) {
    val error = runCatching(block).exceptionOrNull()
    check(error is NcpValidationException && error.code == code) {
        "expected " + code + ", got " + error?.javaClass?.simpleName + ": " + error?.message
    }
}

fun main() {
    val tests = listOf(
        "revalidation returns a fresh dependency-first plan for the exact saved profile" to {
            val fixture = newRevalidationFixture()
            try {
                val result = NcpProfileRevalidator.revalidate(
                    "survival",
                    fixture.profileStore,
                    fixture.packageStore,
                    fixture.currentBuild,
                )
                check(result.snapshot == fixture.snapshot)
                check(result.plan.selectedPackages.map { it.id to it.version } == listOf(
                    "library" to "1.0.0",
                    "root" to "1.0.0",
                ))
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "revalidation rejects a missing mandatory dependency" to {
            val fixture = newRevalidationFixture()
            try {
                fixture.packageStore.uninstall("library", "1.0.0")
                expectRevalidationError("NCP_DEPENDENCY_UNSATISFIED") {
                    NcpProfileRevalidator.revalidate(
                        "survival",
                        fixture.profileStore,
                        fixture.packageStore,
                        fixture.currentBuild,
                    )
                }
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "revalidation rejects a changed selected dependency version" to {
            val fixture = newRevalidationFixture()
            try {
                fixture.packageStore.uninstall("library", "1.0.0")
                installRevalidationPackage(fixture.root, fixture.packageStore, "library", "1.1.0", "new-library")
                expectRevalidationError("NCP_PROFILE_PLAN_MISMATCH") {
                    NcpProfileRevalidator.revalidate(
                        "survival",
                        fixture.profileStore,
                        fixture.packageStore,
                        fixture.currentBuild,
                    )
                }
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "revalidation rejects modified installed payload bytes" to {
            val fixture = newRevalidationFixture()
            try {
                val payload = File(fixture.root, "ncp-store/packages/root/1.0.0/content/data.txt")
                payload.writeText("evil")
                expectRevalidationError("NCP_HASH_MISMATCH") {
                    NcpProfileRevalidator.revalidate(
                        "survival",
                        fixture.profileStore,
                        fixture.packageStore,
                        fixture.currentBuild,
                    )
                }
            } finally {
                fixture.root.deleteRecursively()
            }
        },
        "revalidation rejects a different current Minecraft versionCode" to {
            val fixture = newRevalidationFixture()
            try {
                val changedBuild = fixture.currentBuild.copy(versionCode = fixture.currentBuild.versionCode + 1)
                expectRevalidationError("NCP_PROFILE_GAME_VERSION_MISMATCH") {
                    NcpProfileRevalidator.revalidate(
                        "survival",
                        fixture.profileStore,
                        fixture.packageStore,
                        changedBuild,
                    )
                }
            } finally {
                fixture.root.deleteRecursively()
            }
        },
    )
    tests.forEach { (name, testCase) ->
        testCase()
        println("PASS: " + name)
    }
    println("NCP PROFILE REVALIDATOR RESULT: " + tests.size + "/" + tests.size + " tests passed")
}
