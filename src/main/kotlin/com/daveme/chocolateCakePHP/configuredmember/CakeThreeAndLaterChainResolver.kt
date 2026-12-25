package com.daveme.chocolateCakePHP.configuredmember

/**
 * The `initialize()` loads of an alias in one class, with the configuration of that class.
 */
private class InitializeLoads(val configuration: ClassConfiguration, val loads: List<MemberLoad>)

/**
 * Resolves the members of a CakePHP 3 or later class chain, most-derived class first, where an
 * `initialize()` load or a property array replaces an ancestor's load of the same alias.
 */
internal class CakeThreeAndLaterChainResolver(private val configurations: List<ClassConfiguration>) : ChainResolver {

    override fun resolve(
        kinds: Set<MemberKind>,
        alias: String?,
        resolveLoad: (MemberLoad) -> List<String>,
    ): ChainResolution {
        val loadsByClass = configurations.map { configuration ->
            configuration.loads.filter { it.kind in kinds && (alias == null || it.alias == alias) }
        }
        val allLoads = loadsByClass.flatten()

        val members = allLoads.map { it.alias }.distinct().associateWith { eachAlias ->
            val nearest = configurations.zip(loadsByClass).firstNotNullOfOrNull { (configuration, loads) ->
                loads.filter { it.alias == eachAlias && it.isInitializeLoad }
                    .ifEmpty { null }
                    ?.let { InitializeLoads(configuration, it) }
            }
            val initializeLoads = nearest?.loads.orEmpty()
            val otherLoads = allLoads.filter { it.alias == eachAlias && !it.isInitializeLoad }
            val fqns = (initializeLoads + otherLoads).flatMap(resolveLoad).toSet()
            ChainMember(
                classFqns = fqns,
                isDetermined = nearest != null &&
                    initializeLoads.all { determinesMember(it, nearest.configuration) },
            )
        }
        val incompleteKinds = configurations.flatMap { it.declarations }.filter { !it.isComplete }.map { it.kind }
        val initializeKinds = allLoads.filter { it.isInitializeLoad }.map { it.kind }.toSet() - incompleteKinds.toSet()
        return ChainResolution(members, initializeKinds)
    }

    private fun determinesMember(load: MemberLoad, configuration: ClassConfiguration): Boolean =
        !load.hasUnreadClassName && (
            load.source != LoadSource.PROPERTY_ARRAY ||
                configuration.declarations.none { it.property == load.property && !it.isComplete }
        )
}
