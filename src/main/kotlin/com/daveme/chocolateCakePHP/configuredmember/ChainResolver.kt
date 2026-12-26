package com.daveme.chocolateCakePHP.configuredmember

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
