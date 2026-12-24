package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.cake.CONTROLLER_PARENT_CLASS
import com.daveme.chocolateCakePHP.cake.getControllerSubclasses
import com.daveme.chocolateCakePHP.cake.isAnyCellClass
import com.daveme.chocolateCakePHP.cake.isAnyControllerClass
import com.daveme.chocolateCakePHP.cake.latinCapitalize
import com.daveme.chocolateCakePHP.cake.underscoreToCamelCase
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.effectivePluginName
import com.daveme.chocolateCakePHP.core.findPluginConfigByName
import com.daveme.chocolateCakePHP.view.RenderingControllers
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass

private val methodKey = RouteTargetKey("_method", "HTTP method", RouteTargetKeyValue.STRING)

/**
 * The route target rules of CakePHP 3 and later.
 */
internal class CakeThreeAndLaterRouteRules(project: Project, settings: Settings) : RouteRules(project, settings) {

    override val controllers: List<Pair<PhpClass, RouteControllerName>> by lazy {
        phpIndex.getControllerSubclasses(settings).mapNotNull { phpClass ->
            routeControllerNameFromClass(settings, phpClass)?.let { phpClass to it }
        }
    }

    override fun targetFromArray(position: RouteTargetPosition.ArrayKey): RouteTarget =
        routeTargetFromArray(position.array)

    override fun resolveInScope(target: RouteTarget, scope: RouteScope): ResolvedRouteTarget? =
        resolveInScope(settings, target, scope)

    override fun resolveInContext(
        position: RouteTargetPosition.ArrayKey,
        target: RouteTarget,
    ): List<ResolvedRouteTarget> = resolveInContext(target, routeContextOf(settings, position.array))

    override fun resolveResources(name: String?, scope: RouteScope): ResolvedRouteTarget? =
        resolveInScope(settings, RouteTarget(controller = name), scope)

    override fun matches(target: ResolvedRouteTarget, name: RouteControllerName): Boolean =
        target.matches(settings, name)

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
            settings.cakeThreeAndLaterPluginConfigs.mapTo(names) { it.effectivePluginName() }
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

/**
 * The controllers a URL-building array at [element] may run under: the enclosing controller
 * class, with the enclosing public method as the action, or every controller that renders the
 * view file the array is in, with an unknown action. Cells render in their caller's request, so
 * they are never candidates. Empty anywhere else.
 */
fun routeContextOf(settings: Settings, element: PsiElement): List<RouteContextController> {
    val project = element.project
    val enclosingClass = PsiTreeUtil.getParentOfType(element, PhpClass::class.java)
    if (enclosingClass != null) {
        if (!enclosingClass.fqn.isAnyControllerClass()) {
            return emptyList()
        }
        val name = routeControllerNameFromClass(settings, enclosingClass) ?: return emptyList()
        val method = PsiTreeUtil.getParentOfType(element, Method::class.java)
            ?.takeIf { it.access.isPublic && !it.isStatic }
        return listOf(RouteContextController(name.plugin, name.prefix, name.name, method?.name))
    }
    // During completion the element is in a copy of the file, so look up the original:
    val file = element.containingFile?.originalFile?.virtualFile ?: return emptyList()
    val viewFile = viewFileOf(project, settings, file) ?: return emptyList()
    val phpIndex = PhpIndex.getInstance(project)
    return RenderingControllers.of(project, viewFile)
        .filter { it.isAnyControllerClass() && !it.isAnyCellClass() }
        .flatMap { phpIndex.getClassesByFQN(it) }
        .mapNotNull { routeControllerNameFromClass(settings, it) }
        .map { RouteContextController(it.plugin, it.prefix, it.name, null) }
}

/**
 * [target] as connected inside [scope]: the scope fills in the plugin and prefix the target
 * leaves out, and an explicit none in the target wins. Null for a target the route builder
 * rejects: `'plugin' => false` on every version, and `'prefix' => false` from CakePHP 5 on,
 * where it is an explicit none on 3 and 4.
 */
fun resolveInScope(settings: Settings, target: RouteTarget, scope: RouteScope): ResolvedRouteTarget? {
    if (target.plugin == RouteKey.False || (target.prefix == RouteKey.False && settings.cakeMajorVersion >= 5)) {
        return null
    }
    return ResolvedRouteTarget(
        plugin = resolveKey(target.plugin, RouteValue.Known(scope.plugin)),
        prefix = resolveKey(target.prefix, RouteValue.Known(scope.prefix)),
        controller = target.controller,
        action = target.action,
    )
}

/**
 * [target] as built in the request of each of [candidates], following `Router::url()`: the
 * request fills in the plugin, prefix and controller the target leaves out, and the action when
 * the target's controller is the request's. With no candidate the plugin and prefix stay
 * unknown, as the request may belong to any, and only the explicit keys resolve.
 */
fun resolveInContext(target: RouteTarget, candidates: List<RouteContextController>): List<ResolvedRouteTarget> {
    if (candidates.isEmpty()) {
        return listOf(
            ResolvedRouteTarget(
                plugin = resolveKey(target.plugin, RouteValue.Unknown),
                prefix = resolveKey(target.prefix, RouteValue.Unknown),
                controller = target.controller,
                action = target.action,
            )
        )
    }
    return candidates.map { candidate ->
        val controller = target.controller ?: candidate.controller
        val sameController = target.controller == null ||
            target.controller.equals(candidate.controller, ignoreCase = true)
        ResolvedRouteTarget(
            plugin = resolveKey(target.plugin, RouteValue.Known(candidate.plugin)),
            prefix = resolveKey(target.prefix, RouteValue.Known(candidate.prefix)),
            controller = controller,
            action = target.action ?: if (sameController) candidate.action else "index",
        )
    }.distinct()
}

/**
 * The namespaces controllers live under, paired with the plugin name a route target uses for
 * each: the app namespace (null) and each configured plugin's namespace.
 */
private fun controllerNamespaces(settings: Settings): List<Pair<String?, String>> =
    listOf(null to settings.appNamespace) +
        settings.cakeThreeAndLaterPluginConfigs.map { it.effectivePluginName() to it.namespace }

/**
 * How a route target names [phpClass], or null when the class is not a controller under a
 * `Controller` namespace. A namespace not configured as a plugin is taken as the plugin's name
 * with `\` as `/`, which is how CakePHP maps a plugin name to its namespace.
 */
fun routeControllerNameFromClass(settings: Settings, phpClass: PhpClass): RouteControllerName? {
    val fqn = phpClass.fqn
    if (!fqn.endsWith("Controller") || fqn.length <= "Controller".length) {
        return null
    }
    val separatorIndex = fqn.indexOf("\\Controller\\")
    if (separatorIndex < 0) {
        return null
    }
    val namespace = fqn.substring(0, separatorIndex)
    val plugin = when {
        namespace.equals(settings.appNamespace, ignoreCase = true) -> null
        else -> controllerNamespaces(settings)
            .firstOrNull { (name, ns) -> name != null && ns.equals(namespace, ignoreCase = true) }
            ?.first
            ?: namespace.removePrefix("\\").replace('\\', '/').ifEmpty { return null }
    }
    val rest = fqn.substring(separatorIndex + "\\Controller\\".length)
    val segments = rest.split('\\')
    val name = segments.last().removeSuffix("Controller")
    if (name.isEmpty()) {
        return null
    }
    val prefix = segments.dropLast(1).joinToString("/").ifEmpty { null }
    return RouteControllerName(plugin, prefix, name)
}

/**
 * The class name a route target resolves to when its plugin, prefix and controller are all
 * known, or null otherwise. The controller name is taken as written: `DashedRoute` camelizes
 * a lower case one, but a plain `Route` does not, and the route class is not known here.
 */
fun controllerClassFqn(settings: Settings, target: ResolvedRouteTarget): String? {
    val plugin = when (val value = target.plugin) {
        is RouteValue.Known -> value.name
        RouteValue.Unknown -> return null
    }
    val prefix = when (val value = target.prefix) {
        is RouteValue.Known -> value.name
        RouteValue.Unknown -> return null
    }
    val controller = target.controller ?: return null
    val namespace = when (plugin) {
        null -> settings.appNamespace
        else -> (settings.findPluginConfigByName(plugin) as? CakeThreeAndLaterPluginConfig)?.namespace
            ?: ("\\" + plugin.replace('/', '\\'))
    }
    val prefixPath = prefix?.let { prefixNamespace(settings, it) + "\\" } ?: ""
    return "${namespace}\\Controller\\${prefixPath}${controller}Controller"
}

/**
 * Whether a controller named [name] is one [target] can resolve to. Unknown parts of the target
 * match anything. A prefix matches camelized per segment on CakePHP 3 and 4, which read it
 * that way, and as written from 5 on, where `admin` is a missing controller.
 */
fun ResolvedRouteTarget.matches(settings: Settings, name: RouteControllerName): Boolean {
    if (controller != null && controller != name.name) {
        return false
    }
    val pluginMatches = when (val plugin = plugin) {
        RouteValue.Unknown -> true
        is RouteValue.Known -> plugin.name.equals(name.plugin, ignoreCase = true)
    }
    val prefixMatches = when (val prefix = prefix) {
        RouteValue.Unknown -> true
        is RouteValue.Known -> prefix.name?.let { prefixNamespace(settings, it) } ==
            name.prefix?.let { prefixNamespace(settings, it) }
    }
    return pluginMatches && prefixMatches
}

/**
 * The controller classes [target] resolves to: by name when the target is fully known, and
 * otherwise every controller the unknown parts allow.
 */
fun routeTargetControllers(phpIndex: PhpIndex, settings: Settings, target: ResolvedRouteTarget): Collection<PhpClass> {
    controllerClassFqn(settings, target)?.let { fqn ->
        // The index finds classes case-insensitively, as PHP does, but the autoloader maps the
        // namespace to a path, so only the exact spelling loads:
        return phpIndex.getClassesByFQN(fqn).filter { it.fqn == fqn }
    }
    if (target.controller == null) {
        return emptyList()
    }
    return phpIndex.getControllerSubclasses(settings).filter { phpClass ->
        routeControllerNameFromClass(settings, phpClass)?.let { target.matches(settings, it) } ?: false
    }
}

/**
 * The actions of [controllerClass], as `Controller::isAction()` sees them: its public,
 * non-static methods, inherited ones included, except those `Cake\Controller\Controller` and its
 * traits declare. A method is listed once, from the class nearest to [controllerClass].
 */
fun routeActions(phpIndex: PhpIndex, controllerClass: PhpClass): List<Method> {
    val excluded = phpIndex.getClassesByFQN(CONTROLLER_PARENT_CLASS)
        .flatMap { methodsWithTraits(it) }
        .mapTo(HashSet()) { it.name.lowercase() }
    val seen = HashSet<String>()
    val result = mutableListOf<Method>()
    val visited = mutableSetOf<String>()
    var current: PhpClass? = controllerClass
    while (current != null &&
        visited.add(current.fqn) &&
        !current.fqn.equals(CONTROLLER_PARENT_CLASS, ignoreCase = true)
    ) {
        for (method in methodsWithTraits(current)) {
            val key = method.name.lowercase()
            if (method.access.isPublic && !method.isStatic && key !in excluded && seen.add(key)) {
                result.add(method)
            }
        }
        current = current.superClass
    }
    return result
}

private fun methodsWithTraits(phpClass: PhpClass, visited: MutableSet<String> = mutableSetOf()): List<Method> {
    if (!visited.add(phpClass.fqn)) {
        return emptyList()
    }
    return phpClass.ownMethods.toList() + phpClass.traits.flatMap { methodsWithTraits(it, visited) }
}

// The namespace path a prefix selects: each segment camelized before CakePHP 5, verbatim from 5 on
private fun prefixNamespace(settings: Settings, prefix: String): String =
    prefix.split('/').joinToString("\\") {
        if (settings.cakeMajorVersion >= 5) it else it.underscoreToCamelCase().latinCapitalize()
    }
