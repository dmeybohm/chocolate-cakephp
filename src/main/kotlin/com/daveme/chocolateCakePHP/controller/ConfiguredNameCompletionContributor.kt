package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.CELL_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.COMPONENT_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.CONTROLLER_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.HELPER_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.TABLE_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.VIEW_CLASS
import com.daveme.chocolateCakePHP.cake.cakeTwoUnitOf
import com.daveme.chocolateCakePHP.cake.componentSubclasses
import com.daveme.chocolateCakePHP.cake.modelSubclasses
import com.daveme.chocolateCakePHP.cake.tableAliasesFromClassFqn
import com.daveme.chocolateCakePHP.cake.viewHelperSubclasses
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredMemberService
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredNamePosition
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredNameRole
import com.daveme.chocolateCakePHP.configuredmember.ConfiguredNameSource
import com.daveme.chocolateCakePHP.configuredmember.MemberKind
import com.daveme.chocolateCakePHP.configuredmember.configuredNamePosition
import com.daveme.chocolateCakePHP.core.CompleteStringParameter
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.absoluteClassName
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.project.DumbService
import com.intellij.patterns.PlatformPatterns.psiElement
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Completes the names of the components, helpers, tables, models and associations that a
 * string in a configuring call or property array loads.
 */
class ConfiguredNameCompletionContributor : CompletionContributor() {

    init {
        val stringLiteralPattern = psiElement(LeafPsiElement::class.java)
            .withParent(StringLiteralExpression::class.java)
        extend(CompletionType.BASIC, stringLiteralPattern, ConfiguredNameCompletionProvider())
        extend(CompletionType.SMART, stringLiteralPattern, ConfiguredNameCompletionProvider())
    }

    private class ConfiguredNameCompletionProvider : CompletionProvider<CompletionParameters>() {

        override fun addCompletions(
            parameters: CompletionParameters,
            context: ProcessingContext,
            resultSet: CompletionResultSet
        ) {
            val literal = parameters.position.parent as? StringLiteralExpression ?: return
            val project = literal.project
            if (DumbService.getInstance(project).isDumb) {
                return
            }
            val settings = Settings.getInstance(project)
            if (!settings.enabled) {
                return
            }
            val position = configuredNamePosition(literal) ?: return
            if (position.role == ConfiguredNameRole.ALIAS_KEY) {
                return
            }
            val phpClass = PsiTreeUtil.getParentOfType(literal, PhpClass::class.java)
            val phpIndex = PhpIndex.getInstance(project)
            val configuringClass = phpClass?.let { configuringClassOf(phpIndex, it) }
            if (!accepts(position, configuringClass)) {
                return
            }
            if (!hasCalledMethod(position, phpClass, phpIndex)) {
                return
            }
            val isCakeTwo = configuringClass?.isCakeTwo == true &&
                position.source != ConfiguredNameSource.VIEW_BUILDER
            val excludedAliases = when {
                position.role == ConfiguredNameRole.CLASS_NAME -> emptySet()
                position.isInArray -> position.listedNames.map { aliasOf(it) }.toSet()
                phpClass == null -> emptySet()
                else -> ConfiguredMemberService.loadedAliases(
                    project,
                    phpClass.fqn,
                    setOf(position.kind),
                    literal.textOffset,
                )
            }

            val prefixed = resultSet.withPrefixMatcher(literalPrefix(literal, parameters))
            for ((name, classFqn) in candidates(phpIndex, settings, position.kind, isCakeTwo)) {
                if (aliasOf(name) in excludedAliases) {
                    continue
                }
                prefixed.addElement(
                    LookupElementBuilder.create(name)
                        .withIcon(PhpIcons.CLASS)
                        .withTypeText(classFqn.removePrefix("\\"))
                        .withInsertHandler(CompleteStringParameter())
                )
            }
        }

        // A name has `.` and `/` separators, so match against all of it
        private fun literalPrefix(literal: StringLiteralExpression, parameters: CompletionParameters): String {
            val valueRange = literal.valueRange
            val caretInLiteral = (parameters.offset - literal.textRange.startOffset)
                .coerceIn(valueRange.startOffset, valueRange.endOffset)
            return literal.text.substring(valueRange.startOffset, caretInLiteral)
        }

        private fun aliasOf(name: String): String = name.substringAfterLast('.')

        // Not every version's class has the methods that configure helpers and tables:
        private fun hasCalledMethod(
            position: ConfiguredNamePosition,
            phpClass: PhpClass?,
            phpIndex: PhpIndex,
        ): Boolean {
            val methodName = position.methodName ?: return true
            return when (position.source) {
                ConfiguredNameSource.VIEW_BUILDER ->
                    phpIndex.getClassesByFQN(VIEW_BUILDER_CLASS).any { it.findMethodByName(methodName) != null }
                ConfiguredNameSource.METHOD_CALL ->
                    methodName !in methodsNotInEveryVersion || phpClass?.findMethodByName(methodName) != null
                else -> true
            }
        }

        private fun accepts(position: ConfiguredNamePosition, configuringClass: ConfiguringClass?): Boolean {
            val role = configuringClass?.role
            return when (position.source) {
                ConfiguredNameSource.VIEW_BUILDER -> true
                ConfiguredNameSource.ADD_ASSOCIATIONS -> role == ClassRole.TABLE
                ConfiguredNameSource.BIND_MODEL -> role == ClassRole.MODEL
                ConfiguredNameSource.METHOD_CALL -> when (position.kind) {
                    MemberKind.COMPONENT -> role == ClassRole.CONTROLLER || role == ClassRole.COMPONENT
                    MemberKind.HELPER -> role == ClassRole.VIEW
                    MemberKind.TABLE -> role == ClassRole.CONTROLLER
                    MemberKind.ASSOCIATION -> role == ClassRole.TABLE
                }
                ConfiguredNameSource.PROPERTY_ARRAY -> when (position.kind) {
                    MemberKind.COMPONENT -> role == ClassRole.CONTROLLER || role == ClassRole.COMPONENT
                    MemberKind.HELPER ->
                        role == ClassRole.HELPER || role == ClassRole.CONTROLLER || role == ClassRole.CELL
                    MemberKind.TABLE -> role == ClassRole.CONTROLLER && configuringClass.isCakeTwo
                    MemberKind.ASSOCIATION -> role == ClassRole.MODEL
                }
            }
        }
    }
}

// loadModel() is gone from CakePHP 5, and the view's addHelper() came in CakePHP 4:
private val methodsNotInEveryVersion = setOf("loadmodel", "addhelper")

private const val VIEW_BUILDER_CLASS = "\\Cake\\View\\ViewBuilder"

/**
 * The kind of class a configuring call or property is written in.
 */
private enum class ClassRole {
    CONTROLLER,
    COMPONENT,
    VIEW,
    HELPER,
    CELL,
    TABLE,
    MODEL,
}

private class ConfiguringClass(val role: ClassRole, val isCakeTwo: Boolean)

// The CakePHP 2 base classes are global and the later ones are namespaced. The CakePHP 2 app
// classes are listed too, for a project that does not index the framework.
private val configuringBaseClasses: Map<String, ConfiguringClass> = mapOf(
    CONTROLLER_PARENT_CLASS to ConfiguringClass(ClassRole.CONTROLLER, false),
    COMPONENT_PARENT_CLASS to ConfiguringClass(ClassRole.COMPONENT, false),
    VIEW_CLASS to ConfiguringClass(ClassRole.VIEW, false),
    HELPER_PARENT_CLASS to ConfiguringClass(ClassRole.HELPER, false),
    CELL_PARENT_CLASS to ConfiguringClass(ClassRole.CELL, false),
    TABLE_PARENT_CLASS to ConfiguringClass(ClassRole.TABLE, false),
    "\\Controller" to ConfiguringClass(ClassRole.CONTROLLER, true),
    "\\AppController" to ConfiguringClass(ClassRole.CONTROLLER, true),
    "\\Component" to ConfiguringClass(ClassRole.COMPONENT, true),
    "\\View" to ConfiguringClass(ClassRole.VIEW, true),
    "\\Helper" to ConfiguringClass(ClassRole.HELPER, true),
    "\\AppHelper" to ConfiguringClass(ClassRole.HELPER, true),
    "\\Model" to ConfiguringClass(ClassRole.MODEL, true),
    "\\AppModel" to ConfiguringClass(ClassRole.MODEL, true),
).mapKeys { it.key.lowercase() }

private fun configuringClassOf(phpIndex: PhpIndex, phpClass: PhpClass): ConfiguringClass? {
    var current = listOfNotNull(phpClass.superFQN)
    val visited = mutableSetOf<String>()
    while (current.isNotEmpty()) {
        val next = mutableListOf<String>()
        for (fqn in current) {
            val lowerFqn = fqn.lowercase()
            configuringBaseClasses[lowerFqn]?.let { return it }
            if (visited.add(lowerFqn)) {
                phpIndex.getClassesByFQN(fqn).mapNotNullTo(next) { it.superFQN }
            }
        }
        current = next
    }
    return null
}

/**
 * A name a member can be loaded by, with the class it names.
 */
private data class LoadableName(val name: String, val classFqn: String)

// The names of the classes of [kind] that can be loaded.
private fun candidates(
    phpIndex: PhpIndex,
    settings: Settings,
    kind: MemberKind,
    isCakeTwo: Boolean
): List<LoadableName> {
    val classes = when (kind) {
        MemberKind.COMPONENT -> phpIndex.componentSubclasses(settings)
        MemberKind.HELPER -> phpIndex.viewHelperSubclasses(settings)
        MemberKind.TABLE, MemberKind.ASSOCIATION -> phpIndex.modelSubclasses(settings)
    }
    return classes
        .filter { !it.isAbstract && isGlobal(it.fqn) == isCakeTwo }
        .flatMap { phpClass ->
            val names = if (isCakeTwo) {
                listOfNotNull(cakeTwoName(settings, phpClass, kind))
            } else {
                cakeThreeAndLaterNames(settings, phpClass.fqn, kind)
            }
            names.map { LoadableName(it, phpClass.fqn) }
        }
        .distinct()
}

private fun isGlobal(fqn: String): Boolean = fqn.lastIndexOf('\\') == 0

private fun suffixOf(kind: MemberKind): String =
    when (kind) {
        MemberKind.COMPONENT -> "Component"
        MemberKind.HELPER -> "Helper"
        MemberKind.TABLE, MemberKind.ASSOCIATION -> ""
    }

// A CakePHP 2 plugin's class is named with its plugin, since a bare name only reaches it once
// something else has loaded it.
private fun cakeTwoName(
    settings: Settings,
    phpClass: PhpClass,
    kind: MemberKind,
): String? {
    val suffix = suffixOf(kind)
    if (!phpClass.name.endsWith(suffix) || phpClass.name.length == suffix.length) {
        return null
    }
    val name = phpClass.name.removeSuffix(suffix)
    val plugin = phpClass.containingFile?.virtualFile?.let { cakeTwoUnitOf(settings, it) }?.plugin
    return if (plugin == null) name else "$plugin.$name"
}

private fun cakeThreeAndLaterNames(settings: Settings, classFqn: String, kind: MemberKind): List<String> {
    val subNamespace = when (kind) {
        MemberKind.COMPONENT -> "Controller\\Component"
        MemberKind.HELPER -> "View\\Helper"
        MemberKind.TABLE, MemberKind.ASSOCIATION -> return tableAliasesFromClassFqn(settings, classFqn)
    }
    val suffix = suffixOf(kind)
    val namespaces = listOf(null to "\\Cake", null to settings.appNamespace) +
        settings.cakeThreeAndLaterPluginConfigs.map { it.namespace.trim('\\').replace('\\', '/') to it.namespace }
    return namespaces.mapNotNull { (plugin, namespace) ->
        val prefix = "${namespace.absoluteClassName()}\\$subNamespace\\"
        if (!classFqn.startsWith(prefix, ignoreCase = true) || !classFqn.endsWith(suffix)) {
            return@mapNotNull null
        }
        val name = classFqn.substring(prefix.length).removeSuffix(suffix).replace('\\', '/')
        when {
            name.isEmpty() -> null
            plugin == null -> name
            else -> "$plugin.$name"
        }
    }
}
