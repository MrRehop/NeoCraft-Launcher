package org.neocraft.neomod.core

/**
 * Point-in-time validation result for a saved, metadata-only profile.
 *
 * The returned plan contains package records freshly re-read and hash-checked by
 * NcpPackageStore. It is not an activation token: callers must not assume that
 * files remain unchanged after this method returns.
 */
data class NcpProfileRevalidation(
    val snapshot: NcpProfileSnapshot,
    val plan: NcpInstalledPackagePlan,
)

/**
 * Rebuilds a saved profile's dependency plan from the current verified package store
 * and checks that the saved game identity still matches the installed Minecraft build.
 *
 * This performs validation only. It does not activate, execute, or load package content.
 */
object NcpProfileRevalidator {
    fun revalidate(
        profileId: String,
        profileStore: NcpProfileStore,
        packageStore: NcpPackageStore,
        currentBuild: NcpGameBuildIdentity,
    ): NcpProfileRevalidation {
        // inspect() validates the persisted metadata structure and file identity.
        val saved = profileStore.inspect(profileId)

        // listInstalled() re-reads package manifests and verifies every installed payload hash.
        val freshPlan = NcpInstalledPackagePlanResolver.resolve(
            store = packageStore,
            requests = saved.requestedPackages,
            neoModApiVersion = saved.neoModApiVersion,
        )

        // load() compares the persisted resolved list with the fresh plan and current game identity.
        val validated = profileStore.load(profileId, freshPlan, currentBuild)
        return NcpProfileRevalidation(validated, freshPlan)
    }
}
