package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ResolvedRouteTarget
import com.daveme.chocolateCakePHP.cake.RouteControllerName
import com.daveme.chocolateCakePHP.cake.RouteKey
import com.daveme.chocolateCakePHP.cake.RouteTarget
import com.daveme.chocolateCakePHP.cake.RouteValue
import com.daveme.chocolateCakePHP.cake.cakeTwoFormCreateController
import com.daveme.chocolateCakePHP.cake.cakeTwoMatches
import com.daveme.chocolateCakePHP.cake.cakeTwoResolveInContext
import com.daveme.chocolateCakePHP.cake.cakeTwoResolveInRoute
import com.daveme.chocolateCakePHP.cake.cakeTwoRouteActions
import com.daveme.chocolateCakePHP.cake.cakeTwoRouteContextOf
import com.daveme.chocolateCakePHP.cake.cakeTwoRouteControllers
import com.daveme.chocolateCakePHP.cake.cakeTwoRouteTargetFromArray
import com.daveme.chocolateCakePHP.cake.cakeTwoRoutingPrefixes
import com.daveme.chocolateCakePHP.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.cake.cakeTwoUnits
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * The route targets of a project under the CakePHP 2 rules, for completing and navigating
 * their strings.
 */
internal class CakeTwoRouteTargets(private val project: Project, private val settings: Settings) {

    private val phpIndex = PhpIndex.getInstance(project)

    private val prefixes: Set<String> by lazy { cakeTwoRoutingPrefixes(project, settings) }

    private val controllers: List<Pair<PhpClass, RouteControllerName>> by lazy {
        cakeTwoRouteControllers(phpIndex, settings)
    }

    /**
     * The targets the array of [position] resolves to, read with [edit] applied to it first.
     */
    private fun resolve(
        position: RouteTargetPosition.ArrayKey,
        edit: (RouteTarget) -> RouteTarget = { it },
    ): List<ResolvedRouteTarget> {
        val call = position.call
        return when (position.kind) {
            RouteTargetCallKind.ROUTE_BUILDER -> {
                val target = cakeTwoRouteTargetFromArray(position.array, prefixes, inConnect = call.name == "connect")
                listOf(cakeTwoResolveInRoute(edit(target)))
            }
            RouteTargetCallKind.URL_BUILDER -> {
                val target = edit(cakeTwoRouteTargetFromArray(position.array, prefixes, inConnect = false))
                val contexts = cakeTwoRouteContextOf(settings, position.array, prefixes)
                if (call.name == "create") {
                    cakeTwoResolveInContext(target, contexts) { cakeTwoFormCreateController(call, it) }
                } else {
                    cakeTwoResolveInContext(target, contexts)
                }
            }
        }
    }

    private fun controllersOf(target: ResolvedRouteTarget): List<PhpClass> {
        if (target.controller == null) {
            return emptyList()
        }
        return controllers.filter { (_, name) -> target.cakeTwoMatches(name) }.map { it.first }
    }

    fun complete(position: RouteTargetPosition, resultSet: CompletionResultSet) {
        when (position) {
            is RouteTargetPosition.ArrayKey -> completeArrayKey(position, resultSet)
            is RouteTargetPosition.Resources -> completeResources(resultSet)
            is RouteTargetPosition.StringTarget -> {}
        }
    }

    private fun completeArrayKey(position: RouteTargetPosition.ArrayKey, resultSet: CompletionResultSet) {
        // The key being completed holds the typed text, so resolve without it:
        val targets = resolve(position) {
            when (position.key) {
                "controller" -> it.copy(controller = null)
                "action" -> it.copy(action = null)
                "plugin" -> it.copy(plugin = RouteKey.Absent)
                else -> it
            }
        }
        when (position.key) {
            "controller" -> for ((phpClass, name) in controllers) {
                if (targets.any { it.copy(controller = null).cakeTwoMatches(name) }) {
                    addController(resultSet, name.name.camelCaseToUnderscore(), phpClass, name)
                }
            }
            "action" -> {
                val seen = HashSet<String>()
                for (target in targets) {
                    for (controllerClass in controllersOf(target)) {
                        for (action in cakeTwoRouteActions(phpIndex, controllerClass, target.prefix, prefixes)) {
                            if (seen.add(action.name)) {
                                resultSet.addElement(
                                    LookupElementBuilder.create(action.name)
                                        .withIcon(PhpIcons.METHOD)
                                        .withTypeText(action.method.containingClass?.name)
                                )
                            }
                        }
                    }
                }
            }
            "plugin" -> for (name in cakeTwoUnits(settings).mapNotNull { it.plugin }.map { it.camelCaseToUnderscore() }.distinct()) {
                resultSet.addElement(LookupElementBuilder.create(name).withIcon(AllIcons.Nodes.Folder))
            }
            "prefix" -> for (prefix in prefixes) {
                resultSet.addElement(LookupElementBuilder.create(prefix).withIcon(AllIcons.Nodes.Folder))
            }
        }
    }

    // The app's controllers underscored, and each plugin's as `Plugin.name`:
    private fun completeResources(resultSet: CompletionResultSet) {
        for ((phpClass, name) in controllers) {
            val lookup = name.plugin?.let { "$it." }.orEmpty() + name.name.camelCaseToUnderscore()
            addController(resultSet, lookup, phpClass, name)
        }
    }

    private fun addController(resultSet: CompletionResultSet, lookup: String, phpClass: PhpClass, name: RouteControllerName) {
        resultSet.addElement(
            LookupElementBuilder.create(lookup)
                .withIcon(PhpIcons.CLASS)
                .withTypeText(name.plugin?.let { "$it.${phpClass.name}" } ?: phpClass.name)
        )
    }

    fun gotoTargets(position: RouteTargetPosition, literal: StringLiteralExpression): List<PsiElement> =
        when (position) {
            is RouteTargetPosition.ArrayKey -> when (position.key) {
                "controller" -> resolve(position).flatMap { controllersOf(it.copy(action = null)) }
                "action" -> resolve(position).flatMap { actionsOf(it) }
                else -> emptyList()
            }
            is RouteTargetPosition.Resources -> {
                val contents = literal.contents
                val plugin = contents.substringBeforeLast('.', "").ifEmpty { null }
                val target = ResolvedRouteTarget(
                    plugin = RouteValue.Known(plugin),
                    prefix = RouteValue.Known(null),
                    controller = contents.substringAfterLast('.'),
                    action = null,
                )
                controllersOf(target)
            }
            is RouteTargetPosition.StringTarget -> emptyList()
        }

    private fun actionsOf(target: ResolvedRouteTarget): List<PsiElement> {
        val action = target.action ?: return emptyList()
        return controllersOf(target).flatMap { controllerClass ->
            cakeTwoRouteActions(phpIndex, controllerClass, target.prefix, prefixes)
                .filter { it.name.equals(action, ignoreCase = true) }
                .map { it.method }
        }
    }
}
