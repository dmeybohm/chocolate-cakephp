package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ResolvedRouteTarget
import com.daveme.chocolateCakePHP.cake.RouteAction
import com.daveme.chocolateCakePHP.cake.RouteControllerName
import com.daveme.chocolateCakePHP.cake.RouteScope
import com.daveme.chocolateCakePHP.cake.RouteTarget
import com.daveme.chocolateCakePHP.cake.RouteValue
import com.daveme.chocolateCakePHP.cake.matches as targetMatches
import com.daveme.chocolateCakePHP.cake.resolveInContext as resolveTargetInContext
import com.daveme.chocolateCakePHP.cake.resolveInScope as resolveTargetInScope
import com.daveme.chocolateCakePHP.cake.routeActions
import com.daveme.chocolateCakePHP.cake.routeContextOf
import com.daveme.chocolateCakePHP.cake.routeControllerNameFromClass
import com.daveme.chocolateCakePHP.cake.routeTargetControllers
import com.daveme.chocolateCakePHP.cake.routeTargetFromArray
import com.daveme.chocolateCakePHP.effectivePluginName
import com.daveme.chocolateCakePHP.getControllerSubclasses
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.jetbrains.php.lang.psi.elements.PhpClass

private val methodKey = RouteTargetKey("_method", "HTTP method", RouteTargetKeyValue.STRING)

/**
 * The route target rules of CakePHP 3 and later.
 */
internal class CakeThreeRouteRules(project: Project, settings: Settings) : RouteRules(project, settings) {

    override val controllers: List<Pair<PhpClass, RouteControllerName>> by lazy {
        phpIndex.getControllerSubclasses(settings).mapNotNull { phpClass ->
            routeControllerNameFromClass(settings, phpClass)?.let { phpClass to it }
        }
    }

    override fun targetFromArray(position: RouteTargetPosition.ArrayKey): RouteTarget =
        routeTargetFromArray(position.array)

    override fun resolveInScope(target: RouteTarget, scope: RouteScope): ResolvedRouteTarget? =
        resolveTargetInScope(settings, target, scope)

    override fun resolveInContext(
        position: RouteTargetPosition.ArrayKey,
        target: RouteTarget,
    ): List<ResolvedRouteTarget> = resolveTargetInContext(target, routeContextOf(settings, position.array))

    override fun resolveResources(name: String?, scope: RouteScope): ResolvedRouteTarget? =
        resolveTargetInScope(settings, RouteTarget(controller = name), scope)

    override fun matches(target: ResolvedRouteTarget, name: RouteControllerName): Boolean =
        target.targetMatches(settings, name)

    override fun controllersOf(target: ResolvedRouteTarget): List<PhpClass> =
        routeTargetControllers(phpIndex, settings, target.copy(action = null)).toList()

    override fun actionsOf(controllerClass: PhpClass, target: ResolvedRouteTarget): List<RouteAction> =
        routeActions(phpIndex, controllerClass).map { RouteAction(it, it.name) }

    override fun controllerKey(name: RouteControllerName): String = name.name

    override fun resourcesName(name: RouteControllerName): String = name.name

    /**
     * `[Plugin.][Prefix/]Controller`. A plugin part is only written outside a plugin scope, and
     * a prefix part replaces the scope's prefix, so the spelling is the one that reaches the
     * controller from the scope.
     */
    override fun stringTargetName(scope: RouteScope, name: RouteControllerName): String? {
        val plugin = when {
            scope.plugin == null -> name.plugin?.let { "$it." } ?: ""
            name.plugin.equals(scope.plugin, ignoreCase = true) -> ""
            else -> return null
        }
        val prefix = when {
            name.prefix == null -> if (scope.prefix == null) "" else return null
            matches(ResolvedRouteTarget(RouteValue.Unknown, RouteValue.Known(scope.prefix), null, null), name) -> ""
            else -> "${name.prefix}/"
        }
        return "$plugin$prefix${name.name}"
    }

    override fun controllerTypeText(phpClass: PhpClass, name: RouteControllerName): String =
        phpClass.fqn.removePrefix("\\")

    // A route inside a plugin() scope may only name that plugin; elsewhere any plugin:
    override fun pluginNames(scope: RouteScope?): Collection<String> {
        val names = linkedSetOf<String>()
        val scopePlugin = scope?.plugin
        if (scopePlugin != null) {
            names.add(scopePlugin)
        } else {
            settings.cakeThreePluginConfigs.mapTo(names) { it.effectivePluginName() }
            controllers.mapNotNullTo(names) { it.second.plugin }
        }
        return names.filter { it.isNotBlank() }
    }

    override fun prefixNames(targets: List<ResolvedRouteTarget>): Collection<String> {
        val prefixes = linkedSetOf<String>()
        for ((_, name) in controllers) {
            val prefix = name.prefix ?: continue
            if (targets.any { matches(it.copy(controller = null, prefix = RouteValue.Unknown), name) }) {
                prefixes.add(prefix)
            }
        }
        return prefixes
    }

    // A verb method overwrites `_method`, and redirect() builds its target as a URL:
    override fun targetKeys(kind: RouteTargetCallKind, method: String): List<RouteTargetKey> {
        val targetKeys = listOf(controllerTargetKey, actionTargetKey, pluginTargetKey, prefixTargetKey)
        return when {
            kind == RouteTargetCallKind.URL_BUILDER || method == "redirect" -> targetKeys + urlKeys()
            method == "connect" -> targetKeys + methodKey
            else -> targetKeys
        }
    }

    private fun urlKeys(): List<RouteTargetKey> {
        val version = settings.cakeMajorVersion
        return listOfNotNull(
            RouteTargetKey("_name", "named route", RouteTargetKeyValue.STRING),
            RouteTargetKey("_ext", "extension", RouteTargetKeyValue.STRING),
            RouteTargetKey("_full", "full URL", RouteTargetKeyValue.TRUE),
            RouteTargetKey("_base", "base path", RouteTargetKeyValue.FALSE),
            queryTargetKey,
            fragmentTargetKey,
            RouteTargetKey("_host", "host", RouteTargetKeyValue.STRING),
            RouteTargetKey("_port", "port", RouteTargetKeyValue.STRING),
            RouteTargetKey("_scheme", "scheme", RouteTargetKeyValue.STRING),
            RouteTargetKey("_https", "https", RouteTargetKeyValue.TRUE).takeIf { version >= 4 },
            RouteTargetKey("_ssl", if (version >= 4) "https (deprecated in 4.5)" else "https", RouteTargetKeyValue.TRUE)
                .takeIf { version <= 4 },
            RouteTargetKey("_path", "route path", RouteTargetKeyValue.STRING).takeIf { version >= 4 },
            methodKey,
        )
    }

    // The directory of the prefix's namespace, found through the controllers in it:
    override fun prefixDirectoriesOf(target: ResolvedRouteTarget): List<PsiElement> {
        if (target.prefix !is RouteValue.Known || target.prefix.name == null) {
            return emptyList()
        }
        val inPrefix = target.copy(controller = null, action = null)
        return controllers
            .filter { (_, name) -> matches(inPrefix, name) }
            .mapNotNull { it.first.containingFile?.containingDirectory }
            .distinct()
    }
}
