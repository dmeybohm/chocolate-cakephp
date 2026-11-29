package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ResolvedRouteTarget
import com.daveme.chocolateCakePHP.cake.RouteControllerName
import com.daveme.chocolateCakePHP.cake.RouteKey
import com.daveme.chocolateCakePHP.cake.routeScopeOf
import com.daveme.chocolateCakePHP.cake.routeTargetFromString
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbService
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIcons
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Completes the strings of a route target: the `controller`, `action`, `plugin` and `prefix`
 * keys of a target array, the `Controller::action` string of a route, and the controller name
 * of `resources()`.
 */
class RouteTargetCompletionContributor : CompletionContributor() {

    init {
        val provider = RouteTargetCompletionProvider()
        extend(CompletionType.BASIC, RouteTargetPatterns.stringForCompletion, provider)
        extend(CompletionType.SMART, RouteTargetPatterns.stringForCompletion, provider)
    }

    private class RouteTargetCompletionProvider : CompletionProvider<CompletionParameters>() {

        override fun addCompletions(
            parameters: CompletionParameters,
            context: ProcessingContext,
            completionResultSet: CompletionResultSet
        ) {
            val literal = parameters.position.parent as? StringLiteralExpression ?: return
            val project = literal.project
            if (DumbService.getInstance(project).isDumb) {
                return
            }
            val settings = Settings.getInstance(project)
            val rules = routeRulesOf(project, settings, literal.containingFile?.originalFile?.virtualFile) ?: return
            val position = routeTargetPositionOf(literal) ?: return

            // Target strings contain `.`, `/` and `::`, so match against all of the typed text:
            val valueRange = literal.valueRange
            val caretInLiteral = (parameters.offset - literal.textRange.startOffset)
                .coerceIn(valueRange.startOffset, valueRange.endOffset)
            val typed = literal.text.substring(valueRange.startOffset, caretInLiteral)
            val completion = Completion(rules, completionResultSet.withPrefixMatcher(typed))

            when (position) {
                is RouteTargetPosition.ArrayKey -> completion.arrayKey(position)
                is RouteTargetPosition.StringTarget -> completion.stringTarget(position, typed)
                is RouteTargetPosition.Resources -> completion.resources(position)
            }
        }
    }

    private class Completion(private val rules: RouteRules, private val resultSet: CompletionResultSet) {

        fun arrayKey(position: RouteTargetPosition.ArrayKey) {
            // The key being completed holds the typed text, so resolve without it:
            val targets = rules.resolve(position) {
                when (position.key) {
                    "controller" -> it.copy(controller = null)
                    "action" -> it.copy(action = null)
                    "plugin" -> it.copy(plugin = RouteKey.Absent)
                    else -> it.copy(prefix = RouteKey.Absent)
                }
            }
            when (position.key) {
                "controller" -> controllerNames(targets)
                "action" -> actions(targets) { it }
                "plugin" -> folders(
                    rules.pluginNames(
                        when (position.kind) {
                            RouteTargetCallKind.ROUTE_BUILDER -> routeScopeOf(position.array)
                            RouteTargetCallKind.URL_BUILDER -> null
                        }
                    )
                )
                "prefix" -> folders(rules.prefixNames(targets))
            }
        }

        private fun controllerNames(targets: List<ResolvedRouteTarget>) {
            for ((phpClass, name) in rules.controllers) {
                if (targets.any { rules.matches(it.copy(controller = null), name) }) {
                    addController(rules.controllerKey(name), phpClass, name)
                }
            }
        }

        // The actions of [targets], each offered as [spelling] writes its name:
        private fun actions(targets: List<ResolvedRouteTarget>, spelling: (String) -> String) {
            val seen = HashSet<String>()
            for (target in targets) {
                for (controllerClass in rules.controllersOf(target)) {
                    for (action in rules.actionsOf(controllerClass, target)) {
                        if (seen.add(action.name)) {
                            resultSet.addElement(
                                LookupElementBuilder.create(spelling(action.name))
                                    .withPresentableText(action.name)
                                    .withIcon(PhpIcons.METHOD)
                                    .withTypeText(action.method.containingClass?.name)
                            )
                        }
                    }
                }
            }
        }

        private fun folders(names: Collection<String>) {
            for (name in names) {
                resultSet.addElement(LookupElementBuilder.create(name).withIcon(AllIcons.Nodes.Folder))
            }
        }

        // `[Plugin.][Prefix/]Controller::action`
        fun stringTarget(position: RouteTargetPosition.StringTarget, typed: String) {
            val scope = routeScopeOf(position.call)
            if (typed.contains("::")) {
                val controllerPart = typed.substringBefore("::")
                val target = routeTargetFromString("$controllerPart::index") ?: return
                val resolved = rules.resolveInScope(target, scope) ?: return
                actions(listOf(resolved)) { "$controllerPart::$it" }
                return
            }
            for ((phpClass, name) in rules.controllers) {
                val spelling = rules.stringTargetName(scope, name) ?: continue
                addController(spelling, phpClass, name)
            }
        }

        fun resources(position: RouteTargetPosition.Resources) {
            val resolved = rules.resolveResources(null, routeScopeOf(position.call)) ?: return
            for ((phpClass, name) in rules.controllers) {
                if (rules.matches(resolved, name)) {
                    addController(rules.resourcesName(name), phpClass, name)
                }
            }
        }

        private fun addController(lookupString: String, phpClass: PhpClass, name: RouteControllerName) {
            resultSet.addElement(
                LookupElementBuilder.create(lookupString)
                    .withIcon(PhpIcons.CLASS)
                    .withTypeText(rules.controllerTypeText(phpClass, name))
            )
        }
    }
}
