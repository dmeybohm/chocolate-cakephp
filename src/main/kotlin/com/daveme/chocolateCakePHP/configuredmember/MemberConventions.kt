package com.daveme.chocolateCakePHP.configuredmember

import com.daveme.chocolateCakePHP.cake.CakeTwoClassConventions
import com.daveme.chocolateCakePHP.cake.componentOrModelTypeOfFieldName
import com.daveme.chocolateCakePHP.core.CakeThreeOrLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.absoluteClassName
import com.daveme.chocolateCakePHP.core.pluginPrefixOf
import com.intellij.openapi.project.Project
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * The classes a single load resolves to.
 */
fun classesOfLoad(project: Project, load: MemberLoad): List<PhpClass> {
    val phpIndex = PhpIndex.getInstance(project)
    return classFqnsOfLoad(Settings.getInstance(project), phpIndex, load)
        .flatMap { phpIndex.getClassesByFQN(it) }
}

internal fun classFqnsOfLoad(settings: Settings, phpIndex: PhpIndex, load: MemberLoad): List<String> {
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

internal fun cakeTwoClassFqnsOfLoad(load: MemberLoad): List<String> =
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
