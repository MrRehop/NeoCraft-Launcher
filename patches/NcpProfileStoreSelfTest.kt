package org.neocraft.neomod.core

import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

private fun storeManifest(id: String, version: String, dependencies: List<NcpDependency> = emptyList()) =
    NcpManifest(id, id, "test", version, ">=1.0.0 <2.0.0", emptySet(), dependencies, emptyList(), emptySet(), emptyList(), emptyList(), emptyMap())

private fun storeInstalled(manifest: NcpManifest) =
    NcpPackageStore.InstalledPackage(manifest.id, manifest.version, manifest.name, File("store/${manifest.id}/${manifest.version}"), manifest, emptyList())

private fun storePlan(rootVersion: String = "1.0.0"): NcpInstalledPackagePlan {
    val root = storeManifest("root", rootVersion, listOf(NcpDependency("library", ">=1.0.0 <2.0.0")))
    val library = storeManifest("library", "1.2.0")
    return NcpInstalledPackagePlanResolver.resolve(
        listOf(storeInstalled(root), storeInstalled(library)),
        listOf(NcpDependency("root", ">=1.0.0 <2.0.0")),
        "1.0.0",
    )
}

private fun storeSnapshot(plan: NcpInstalledPackagePlan, name: String = "Survival") = NcpProfileSnapshot(
    profileId = "survival",
    displayName = name,
    gameBuild = NcpGameBuildIdentity("com.mojang.minecraftpe", 972601301L, "a".repeat(64)),
    neoModApiVersion = "1.0.0",
    requestedPackages = listOf(NcpDependency("root", ">=1.0.0 <2.0.0")),
    resolvedPackages = plan.selectedPackages.mapIndexed { index, item -> NcpProfilePackage(item.id, item.version, index) },
)

private fun expectStoreError(code: String, block: () -> Unit) {
    val error = runCatching(block).exceptionOrNull()
    check(error is NcpValidationException && error.code == code) {
        "expected $code, got ${error?.javaClass?.simpleName}: ${error?.message}"
    }
}

fun main() {
    val tests = listOf(
        "save and load preserve a validated profile" to {
            val root = Files.createTempDirectory("ncp-profile-roundtrip-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                val snapshot = storeSnapshot(plan)
                check(store.save(snapshot, plan) == snapshot)
                check(store.load("survival", plan) == snapshot)
                check(store.listProfiles().single().profileId == "survival")
            } finally {
                root.deleteRecursively()
            }
        },
        "inspect returns structurally valid metadata before dependency resolution" to {
            val root = Files.createTempDirectory("ncp-profile-inspect-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                val snapshot = storeSnapshot(plan)
                store.save(snapshot, plan)
                check(store.inspect("survival") == snapshot)
            } finally {
                root.deleteRecursively()
            }
        },
        "inspect rejects structurally invalid metadata without a dependency plan" to {
            val root = Files.createTempDirectory("ncp-profile-inspect-invalid-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                store.save(storeSnapshot(plan), plan)
                val file = root.resolve("profiles/survival.ncp-profile")
                val original = file.readText()
                val corrupted = original.replace("name\tU3Vydml2YWw\n", "name\t\n")
                check(corrupted != original) { "test must change the saved display-name record" }
                file.writeText(corrupted)
                expectStoreError("NCP_PROFILE_INVALID") { store.inspect("survival") }
            } finally {
                root.deleteRecursively()
            }
        },
        "save atomically replaces an existing profile" to {
            val root = Files.createTempDirectory("ncp-profile-replace-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                store.save(storeSnapshot(plan), plan)
                val replacement = storeSnapshot(plan, "Survival Updated")
                store.save(replacement, plan)
                check(store.load("survival", plan) == replacement)
                check(store.listProfiles().single().displayName == "Survival Updated")
            } finally {
                root.deleteRecursively()
            }
        },
        "no-replace publication preserves an existing destination" to {
            val root = Files.createTempDirectory("ncp-profile-no-replace-").toFile()
            val staged = root.toPath().resolve(".tmp-profile")
            val destination = root.toPath().resolve("survival.ncp-profile")
            try {
                Files.writeString(staged, "staged profile")
                Files.writeString(destination, "existing profile")
                val error = runCatching {
                    NcpProfileStoreFileCommit.publishNew(destination, staged)
                }.exceptionOrNull()
                check(error is FileAlreadyExistsException) {
                    "publishing a new profile must fail when the destination already exists"
                }
                check(Files.readString(destination) == "existing profile") {
                    "existing profile contents must remain unchanged"
                }
                check(Files.readString(staged) == "staged profile") {
                    "staged profile must remain available after a rejected publication"
                }
            } finally {
                root.deleteRecursively()
            }
        },
        "create never overwrites an existing profile when store instances race" to {
            val root = Files.createTempDirectory("ncp-profile-create-race-").toFile()
            val executor = Executors.newFixedThreadPool(2)
            try {
                val firstStore = NcpProfileStore(root)
                val secondStore = NcpProfileStore(root)
                val plan = storePlan()
                val first = storeSnapshot(plan, "Survival One")
                val second = storeSnapshot(plan, "Survival Two")
                val start = CountDownLatch(1)
                val futures = listOf(
                    executor.submit<Result<NcpProfileSnapshot>> {
                        start.await()
                        runCatching { firstStore.create(first, plan) }
                    },
                    executor.submit<Result<NcpProfileSnapshot>> {
                        start.await()
                        runCatching { secondStore.create(second, plan) }
                    },
                )
                start.countDown()
                val outcomes = futures.map { it.get() }
                check(outcomes.count { it.isSuccess } == 1) {
                    "exactly one concurrent create must succeed"
                }
                check(outcomes.count {
                    (it.exceptionOrNull() as? NcpValidationException)?.code == "NCP_PROFILE_ALREADY_EXISTS"
                } == 1) {
                    "the losing create must report NCP_PROFILE_ALREADY_EXISTS"
                }
                val stored = firstStore.load("survival", plan)
                check(stored.displayName == "Survival One" || stored.displayName == "Survival Two") {
                    "the winning profile must remain intact"
                }
            } finally {
                executor.shutdownNow()
                root.deleteRecursively()
            }
        },
        "invalid snapshot is rejected before profile is written" to {
            val root = Files.createTempDirectory("ncp-profile-invalid-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                expectStoreError("NCP_PROFILE_INVALID") { store.save(storeSnapshot(plan).copy(profileId = "../escape"), plan) }
                check(store.listProfiles().isEmpty())
            } finally {
                root.deleteRecursively()
            }
        },
        "load rejects resolved package plan mismatch" to {
            val root = Files.createTempDirectory("ncp-profile-plan-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                store.save(storeSnapshot(plan), plan)
                val otherPlan = NcpInstalledPackagePlanResolver.resolve(
                    listOf(storeInstalled(storeManifest("root", "1.1.0", listOf(NcpDependency("library", ">=1.0.0 <2.0.0")))), storeInstalled(storeManifest("library", "1.2.0"))),
                    listOf(NcpDependency("root", ">=1.0.0 <2.0.0")),
                    "1.0.0",
                )
                expectStoreError("NCP_PROFILE_PLAN_MISMATCH") { store.load("survival", otherPlan) }
            } finally {
                root.deleteRecursively()
            }
        },
        "load with current build accepts exact game identity" to {
            val root = Files.createTempDirectory("ncp-profile-current-build-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                val snapshot = storeSnapshot(plan)
                store.save(snapshot, plan)
                check(store.load("survival", plan, snapshot.gameBuild) == snapshot)
            } finally {
                root.deleteRecursively()
            }
        },
        "load rejects profile for a different current game package" to {
            val root = Files.createTempDirectory("ncp-profile-current-package-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                val snapshot = storeSnapshot(plan)
                store.save(snapshot, plan)
                val otherBuild = snapshot.gameBuild.copy(packageName = "com.example.othergame")
                expectStoreError("NCP_PROFILE_GAME_PACKAGE_MISMATCH") {
                    store.load("survival", plan, otherBuild)
                }
            } finally {
                root.deleteRecursively()
            }
        },
        "load rejects profile for a different current game version" to {
            val root = Files.createTempDirectory("ncp-profile-current-version-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                val snapshot = storeSnapshot(plan)
                store.save(snapshot, plan)
                val otherBuild = snapshot.gameBuild.copy(versionCode = snapshot.gameBuild.versionCode + 1)
                expectStoreError("NCP_PROFILE_GAME_VERSION_MISMATCH") {
                    store.load("survival", plan, otherBuild)
                }
            } finally {
                root.deleteRecursively()
            }
        },
        "load rejects profile for a different current APK fingerprint" to {
            val root = Files.createTempDirectory("ncp-profile-current-fingerprint-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                val snapshot = storeSnapshot(plan)
                store.save(snapshot, plan)
                val otherBuild = snapshot.gameBuild.copy(apkSha256 = "b".repeat(64))
                expectStoreError("NCP_PROFILE_GAME_FINGERPRINT_MISMATCH") {
                    store.load("survival", plan, otherBuild)
                }
            } finally {
                root.deleteRecursively()
            }
        },
        "corrupted profile record is rejected" to {
            val root = Files.createTempDirectory("ncp-profile-corrupt-").toFile()
            try {
                val store = NcpProfileStore(root)
                val file = root.resolve("profiles/survival.ncp-profile")
                file.writeText("NEOCRAFT_PROFILE\t1\nid\t%%%\n")
                expectStoreError("NCP_PROFILE_STORE_INVALID") { store.load("survival", storePlan()) }
                expectStoreError("NCP_PROFILE_STORE_INVALID") { store.listProfiles() }
            } finally {
                root.deleteRecursively()
            }
        },
        "oversized profile is rejected" to {
            val root = Files.createTempDirectory("ncp-profile-large-").toFile()
            try {
                val store = NcpProfileStore(root)
                root.resolve("profiles/survival.ncp-profile").writeBytes(ByteArray(64 * 1024 + 1))
                expectStoreError("NCP_PROFILE_STORE_LIMIT") { store.load("survival", storePlan()) }
            } finally {
                root.deleteRecursively()
            }
        },
        "symbolic-link profile is rejected without reading target" to {
            val root = Files.createTempDirectory("ncp-profile-link-").toFile()
            val outside = Files.createTempFile("ncp-profile-outside-", ".txt")
            try {
                Files.writeString(outside, "outside")
                val store = NcpProfileStore(root)
                val link = root.resolve("profiles/survival.ncp-profile")
                Files.createSymbolicLink(link.toPath(), outside)
                expectStoreError("NCP_PROFILE_STORE_INVALID") { store.load("survival", storePlan()) }
                expectStoreError("NCP_PROFILE_STORE_INVALID") { store.listProfiles() }
                check(Files.readString(outside) == "outside")
            } finally {
                root.deleteRecursively()
                Files.deleteIfExists(outside)
            }
        },
        "replaced profile root symlink is rejected by load and delete" to {
            val root = Files.createTempDirectory("ncp-profile-root-link-").toFile()
            val outside = Files.createTempDirectory("ncp-profile-outside-dir-")
            val profileRoot = root.resolve("profiles").toPath()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                store.save(storeSnapshot(plan), plan)
                val storedProfile = profileRoot.resolve("survival.ncp-profile")
                val externalProfile = outside.resolve("survival.ncp-profile")
                Files.copy(storedProfile, externalProfile)
                Files.delete(storedProfile)
                Files.delete(profileRoot)
                Files.createSymbolicLink(profileRoot, outside)

                expectStoreError("NCP_PROFILE_STORE_INVALID") { store.load("survival", plan) }
                expectStoreError("NCP_PROFILE_STORE_INVALID") { store.delete("survival") }
                check(Files.exists(externalProfile)) { "external profile must remain untouched" }
            } finally {
                if (Files.isSymbolicLink(profileRoot)) Files.deleteIfExists(profileRoot)
                root.deleteRecursively()
                outside.toFile().deleteRecursively()
            }
        },
        "delete removes only the selected profile" to {
            val root = Files.createTempDirectory("ncp-profile-delete-").toFile()
            try {
                val store = NcpProfileStore(root)
                val plan = storePlan()
                store.save(storeSnapshot(plan), plan)
                val second = storeSnapshot(plan).copy(profileId = "creative", displayName = "Creative")
                store.save(second, plan)
                store.delete("survival")
                check(store.listProfiles().map { it.profileId } == listOf("creative"))
                expectStoreError("NCP_PROFILE_NOT_FOUND") { store.load("survival", plan) }
            } finally {
                root.deleteRecursively()
            }
        },
        "unsafe profile ID is rejected" to {
            val root = Files.createTempDirectory("ncp-profile-path-").toFile()
            try {
                val store = NcpProfileStore(root)
                expectStoreError("NCP_PROFILE_INVALID") { store.load("../survival", storePlan()) }
                expectStoreError("NCP_PROFILE_INVALID") { store.delete("../survival") }
            } finally {
                root.deleteRecursively()
            }
        },
    )
    tests.forEach { (name, test) ->
        test()
        println("PASS: " + name)
    }
    println("NCP PROFILE STORE RESULT: ${tests.size}/${tests.size} tests passed")
}
