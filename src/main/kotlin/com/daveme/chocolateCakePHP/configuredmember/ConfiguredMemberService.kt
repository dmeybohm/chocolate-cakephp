package com.daveme.chocolateCakePHP.configuredmember

import com.daveme.chocolateCakePHP.cake.CONTROLLER_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.CakeTwoClassConventions
import com.daveme.chocolateCakePHP.cake.HELPER_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.TABLE_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.VIEW_CLASS
import com.daveme.chocolateCakePHP.cake.cakeTwoUnitOf
import com.daveme.chocolateCakePHP.cake.componentOrModelTypeOfFieldName
import com.daveme.chocolateCakePHP.core.CakeThreeOrLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.absoluteClassName
import com.daveme.chocolateCakePHP.core.pluginPrefixOf
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.indexing.FileBasedIndex
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * The resolved type of one configured member, whether an `initialize()` load (or a property
 * array) in the receiver's chain determined it, and the kinds the member cannot be because
 * every receiver's configuration of them is known and does not load it.
 */
data class MemberTypeResult(
    val classFqns: Set<String>,
    val classes: List<PhpClass>,
    val hasInitializeLoad: Boolean,
    val excludedKinds: Set<MemberKind> = emptySet(),
) {
    val type: PhpType
        get() = PhpType().apply { classFqns.forEach { add(it) } }
}

/**
 * The configured members of a set of receiver classes, by alias, together with the kinds
 * that every receiver's chain loads in `initialize()` or a property array.
 */
data class LoadedMembers(
    val members: Map<String, MemberTypeResult>,
    val initializeKinds: Set<MemberKind>,
)

/**
 * The classes a class chain resolves one member to, and whether its configuration determines them.
 */
internal data class ChainMember(val classFqns: Set<String>, val isDetermined: Boolean)

/**
 * The members one receiver's class chain configures, by alias, and the kinds it determines
 * completely.
 */
internal class ChainResolution(
    val members: Map<String, ChainMember>,
    val initializeKinds: Set<MemberKind>,
    val excludesUnloaded: Set<MemberKind> = emptySet(),
)

/**
 * The rule for which members a receiver's class chain configures.
 */
internal interface ChainResolver {
    fun resolve(kinds: Set<MemberKind>, alias: String?, resolveLoad: (MemberLoad) -> List<String>): ChainResolution
}

/**
 * An association configured on a table class, with the class in the table's chain that configures it.
 */
data class TableAssociationLoad(
    val declaringClassFqn: String,
    val load: MemberLoad,
)

/**
 * The components, helpers, tables and associations a class loads, with those of its ancestors, read
 * from [ConfiguredMemberIndexExtension].
 */
object ConfiguredMemberService {

    private val frameworkBaseClasses = setOf(
        CONTROLLER_PARENT_CLASS,
        VIEW_CLASS,
        HELPER_PARENT_CLASS,
        TABLE_PARENT_CLASS,
    ).map { it.lowercase() }.toSet()

    /**
     * The type of [alias] on receivers of type [classFqns], or null when no class in any
     * receiver's chain loads it. [ignoredProperties] gives the configuring properties that have
     * no effect on a receiver.
     */
    fun memberType(
        project: Project,
        classFqns: Collection<String>,
        kinds: Set<MemberKind>,
        alias: String,
        ignoredProperties: (String) -> Set<String> = { emptySet() }
    ): MemberTypeResult? {
        val resolutions = specificReceivers(classFqns).map {
            resolveChain(project, it, kinds, alias, ignoredProperties(it))
        }
        return combine(project, resolutions, kinds, alias)
    }

    /**
     * The type of [alias] on [classFqn], leaving out what the chain's `initialize()` methods load.
     */
    fun memberTypeOutsideInitialize(
        project: Project,
        classFqn: String,
        kinds: Set<MemberKind>,
        alias: String,
        ignoredProperties: Set<String> = emptySet()
    ): MemberTypeResult? {
        val resolution = resolveChain(project, classFqn, kinds, alias, ignoredProperties) {
            it.source == LoadSource.PROPERTY_ARRAY || !it.isInitializeLoad
        }
        return combine(project, listOf(resolution), kinds, alias)
    }

    fun loadedMembers(
        project: Project,
        classFqns: Collection<String>,
        kinds: Set<MemberKind>,
        ignoredProperties: (String) -> Set<String> = { emptySet() }
    ): LoadedMembers {
        val resolutions = specificReceivers(classFqns).map {
            resolveChain(project, it, kinds, null, ignoredProperties(it))
        }
        val aliases = resolutions.flatMap { it.members.keys }.toSet()
        val members = aliases.mapNotNull { alias ->
            combine(project, resolutions, kinds, alias)?.let { alias to it }
        }.toMap()
        // A receiver without initialize loads of a kind still has that kind's members by convention:
        val initializeKinds = resolutions.map { it.initializeKinds }
            .reduceOrNull { common, other -> common intersect other }
            .orEmpty()
        return LoadedMembers(members, initializeKinds)
    }

    /**
     * The classes a single load resolves to.
     */
    fun loadClasses(project: Project, load: MemberLoad): List<PhpClass> {
        val phpIndex = PhpIndex.getInstance(project)
        return resolveLoad(Settings.getInstance(project), phpIndex, load)
            .flatMap { phpIndex.getClassesByFQN(it) }
    }

    /**
     * The associations configured by the chains of [tableFqns]. As in [CakeThreeOrLaterChainResolver],
     * the nearest class's `initialize()` loads of an alias replace its ancestors', and loads
     * outside `initialize()` are kept from every class.
     */
    fun associationLoads(project: Project, tableFqns: Collection<String>): List<TableAssociationLoad> {
        val phpIndex = PhpIndex.getInstance(project)
        val fileBasedIndex = FileBasedIndex.getInstance()
        val scope = GlobalSearchScope.allScope(project)
        return tableFqns.flatMap { tableFqn ->
            val nearestInitialize = mutableMapOf<String, String>()
            classChain(phpIndex, tableFqn).flatMap { fqn ->
                val loads = fileBasedIndex.getValues(CONFIGURED_MEMBER_INDEX_KEY, fqn, scope)
                    .flatMap { it.loads }
                    .filter { it.kind == MemberKind.ASSOCIATION && it.associationType != null }
                loads.filter { it.isInitializeLoad }.forEach { nearestInitialize.putIfAbsent(it.alias, fqn) }
                loads.filter { !it.isInitializeLoad || nearestInitialize[it.alias] == fqn }
                    .map { TableAssociationLoad(fqn, it) }
            }
        }
    }

    /**
     * The aliases of [kinds] that the class chain of [classFqn] loads, leaving out the load
     * written at [exceptOffset] in [classFqn] itself.
     */
    fun loadedAliases(project: Project, classFqn: String, kinds: Set<MemberKind>, exceptOffset: Int): Set<String> {
        val phpIndex = PhpIndex.getInstance(project)
        val fileBasedIndex = FileBasedIndex.getInstance()
        val scope = GlobalSearchScope.allScope(project)
        return classChain(phpIndex, classFqn).flatMap { fqn ->
            fileBasedIndex.getValues(CONFIGURED_MEMBER_INDEX_KEY, fqn, scope)
                .flatMap { it.loads }
                .filter { it.kind in kinds && !(it.offset == exceptOffset && fqn.equals(classFqn, ignoreCase = true)) }
                .map { it.alias }
        }.toSet()
    }

    // The framework base classes say nothing about which members a receiver has.
    private fun specificReceivers(classFqns: Collection<String>): List<String> =
        classFqns.filter { it.lowercase() !in frameworkBaseClasses }

    // A receiver whose chain does not load the alias falls back to convention, unless its
    // configuration rules the alias out, so the result only counts as an initialize load when
    // every receiver had one or ruled it out.
    private fun combine(
        project: Project,
        resolutions: List<ChainResolution>,
        kinds: Set<MemberKind>,
        alias: String
    ): MemberTypeResult? {
        val perReceiver = resolutions.map { it.members[alias] }
        val excluded = resolutions.map { it.excludesUnloaded.containsAll(kinds) }
        val excludedKinds = if (perReceiver.all { it == null }) {
            resolutions.map { it.excludesUnloaded intersect kinds }
                .reduceOrNull { all, other -> all intersect other }
                .orEmpty()
        } else {
            emptySet()
        }
        if (perReceiver.all { it == null } && excludedKinds.isEmpty()) {
            return null
        }
        val fqns = perReceiver.filterNotNull().flatMap { it.classFqns }.toSet()
        val phpIndex = PhpIndex.getInstance(project)
        return MemberTypeResult(
            classFqns = fqns,
            classes = fqns.flatMap { phpIndex.getClassesByFQN(it) },
            hasInitializeLoad = perReceiver.indices.all { index ->
                perReceiver[index]?.isDetermined ?: excluded[index]
            },
            excludedKinds = excludedKinds,
        )
    }

    private fun resolveChain(
        project: Project,
        classFqn: String,
        kinds: Set<MemberKind>,
        alias: String?,
        ignoredProperties: Set<String>,
        keepLoad: (MemberLoad) -> Boolean = { true }
    ): ChainResolution {
        val phpIndex = PhpIndex.getInstance(project)
        val settings = Settings.getInstance(project)
        val fileBasedIndex = FileBasedIndex.getInstance()
        val scope = GlobalSearchScope.allScope(project)

        // Most-derived class first:
        val chain = classChain(phpIndex, classFqn)
        val ignored = if (isViewChain(phpIndex, chain)) ignoredProperties + HELPERS_PROPERTY else ignoredProperties
        val configurations = chain.map { fqn ->
            val values = fileBasedIndex.getValues(CONFIGURED_MEMBER_INDEX_KEY, fqn, scope)
            ClassConfiguration(
                values.flatMap { it.loads }
                    .filter { (it.source != LoadSource.PROPERTY_ARRAY || it.property !in ignored) && keepLoad(it) },
                values.flatMap { it.declarations }.filter { it.property !in ignored },
            )
        }
        val cakeTwoBase = if (settings.cakeTwoEnabled) CakeTwoBase.ofChain(phpIndex, chain) else null
        if (cakeTwoBase != null) {
            val pluginName = if (cakeTwoBase == CakeTwoBase.CONTROLLER) {
                cakeTwoPluginOfClass(settings, phpIndex, classFqn)
            } else {
                null
            }
            return CakeTwoChainResolver(cakeTwoBase, chain, configurations, pluginName)
                .resolve(kinds, alias) { resolveCakeTwoLoad(it) }
        }
        return CakeThreeOrLaterChainResolver(configurations)
            .resolve(kinds, alias) { resolveLoad(settings, phpIndex, it) }
    }

    /**
     * Whether [chain] extends the framework's view class. A view class resolves as the framework
     * renders it: the view builder always passes helpers, which replaces its `$helpers` property.
     */
    private fun isViewChain(phpIndex: PhpIndex, chain: List<String>): Boolean =
        chain.any { fqn ->
            phpIndex.getClassesByFQN(fqn).any { it.superFQN.equals(VIEW_CLASS, ignoreCase = true) }
        }

    private fun classChain(phpIndex: PhpIndex, classFqn: String): List<String> {
        val result = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        var current = listOf(classFqn)
        while (current.isNotEmpty()) {
            ProgressManager.checkCanceled()
            val next = mutableListOf<String>()
            for (fqn in current) {
                val lowerFqn = fqn.lowercase()
                if (lowerFqn in frameworkBaseClasses || !visited.add(lowerFqn)) {
                    continue
                }
                val classes = phpIndex.getClassesByFQN(fqn)
                classes.mapTo(result) { it.fqn }
                classes.mapNotNullTo(next) { it.superFQN }
            }
            current = next
        }
        return result.distinct()
    }

    private fun resolveLoad(settings: Settings, phpIndex: PhpIndex, load: MemberLoad): List<String> {
        val className = load.className
        if (className != null && className.contains('\\')) {
            return listOf(className.absoluteClassName())
        }
        val name = className ?: load.loadedName
        val dotIndex = name.indexOf('.')
        if (dotIndex > 0) {
            val shortName = name.substring(dotIndex + 1)
            val pluginPrefix = settings.pluginPrefixOf(name)
            val pluginConfig = pluginPrefix?.config
            if (pluginConfig is CakeThreeOrLaterPluginConfig) {
                return listOf(classFqn(pluginConfig.namespace, load.kind, pluginPrefix.rest))
            }
            return conventionCandidates(settings, phpIndex, load.kind, shortName)
        }
        return conventionCandidates(settings, phpIndex, load.kind, name)
    }

    private fun cakeTwoPluginOfClass(settings: Settings, phpIndex: PhpIndex, classFqn: String): String? =
        phpIndex.getClassesByFQN(classFqn).firstNotNullOfOrNull { phpClass ->
            phpClass.containingFile?.virtualFile?.let { cakeTwoUnitOf(settings, it) }?.plugin
        }

    private fun resolveCakeTwoLoad(load: MemberLoad): List<String> =
        listOf(cakeTwoClassFqn(load.kind, (load.className ?: load.loadedName).substringAfterLast('.')))

    private fun conventionCandidates(
        settings: Settings,
        phpIndex: PhpIndex,
        kind: MemberKind,
        name: String
    ): List<String> {
        val namespaces = mutableListOf<String>()
        if (kind == MemberKind.COMPONENT || kind == MemberKind.HELPER) {
            namespaces += "\\Cake"
        }
        namespaces += settings.appNamespace
        settings.cakeThreeOrLaterPluginConfigs.mapTo(namespaces) { it.namespace }

        val candidates = namespaces.map { classFqn(it, kind, name) }.toMutableList()
        if (settings.cakeTwoEnabled) {
            candidates += cakeTwoClassFqn(kind, name)
        }
        val distinct = candidates.distinct()
        val existing = distinct.filter { phpIndex.getClassesByFQN(it).isNotEmpty() }
        return existing.ifEmpty { distinct }
    }

    // CakePHP 2 classes are global, whichever plugin they come from.
    private fun cakeTwoClassFqn(kind: MemberKind, name: String): String =
        when (kind) {
            MemberKind.COMPONENT -> "\\${name}Component"
            MemberKind.HELPER -> "\\${name}Helper"
            MemberKind.TABLE, MemberKind.ASSOCIATION -> "\\$name"
        }

    // A slash in the name selects a sub-namespace:
    private fun classFqn(namespace: String, kind: MemberKind, slashedName: String): String {
        val name = slashedName.replace('/', '\\')
        val path = when (kind) {
            MemberKind.COMPONENT -> "Controller\\Component\\${name}Component"
            MemberKind.HELPER -> "View\\Helper\\${name}Helper"
            MemberKind.TABLE, MemberKind.ASSOCIATION -> "Model\\Table\\${name}Table"
        }
        return "${namespace.absoluteClassName()}\\$path"
    }
}

/**
 * The type a controller field has by convention, leaving out [excludedKinds]. Only CakePHP 2
 * configuration rules kinds out, and its classes are global.
 */
fun controllerConventionType(settings: Settings, fieldName: String, excludedKinds: Set<MemberKind>): PhpType {
    if (excludedKinds.isEmpty()) {
        return componentOrModelTypeOfFieldName(settings, fieldName)
    }
    val result = PhpType()
    if (MemberKind.COMPONENT !in excludedKinds) {
        CakeTwoClassConventions.componentFqns(settings, fieldName).forEach { result.add(it) }
    }
    if (MemberKind.TABLE !in excludedKinds) {
        CakeTwoClassConventions.modelFqns(settings, fieldName).forEach { result.add(it) }
    }
    return result
}
