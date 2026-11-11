package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.isAnyCellClass
import com.daveme.chocolateCakePHP.isAnyControllerClass
import com.daveme.chocolateCakePHP.latinCapitalize
import com.daveme.chocolateCakePHP.pluralize
import com.daveme.chocolateCakePHP.singularize
import com.daveme.chocolateCakePHP.underscoreToCamelCase
import com.daveme.chocolateCakePHP.view.RenderingControllers
import com.daveme.chocolateCakePHP.view.viewFileOf
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ClassReference
import com.jetbrains.php.lang.psi.elements.ConstantReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

const val CAKE_TWO_CONTROLLER_PARENT_CLASS = "\\Controller"
private const val CAKE_TWO_OBJECT_CLASS = "\\CakeObject"

/**
 * A directory CakePHP 2 loads classes from as one application or plugin: the app directory, or
 * a plugin directory with its name. [plugin] is null for the app.
 */
data class CakeTwoUnit(val directory: VirtualFile, val plugin: String?)

/**
 * The CakePHP 2 unit [file] belongs to: the innermost of the app directory, a child of its
 * `Plugin` directory, a child of the `plugins` directory beside it that has no `src` directory,
 * and a configured CakePHP 2 plugin's directory that contains it. Null when there is none.
 */
fun cakeTwoUnitOf(settings: Settings, file: VirtualFile): CakeTwoUnit? {
    val appDirectory = settings.configuredDirectory(settings.cake2AppDirectory) ?: return null
    val configured = cakeTwoConfiguredPlugins(settings)
    var current: VirtualFile? = if (file.isDirectory) file else file.parent
    while (current != null) {
        val directory = current
        configured.firstOrNull { it.directory == directory }?.let { return it }
        if (directory == appDirectory) {
            return CakeTwoUnit(directory, null)
        }
        val parent = directory.parent
        if (parent != null) {
            if (parent.name == "Plugin" && parent.parent == appDirectory) {
                return CakeTwoUnit(directory, directory.name)
            }
            if (parent.name == "plugins" && parent.parent == appDirectory.parent &&
                directory.findChild("src")?.isDirectory != true
            ) {
                return CakeTwoUnit(directory, directory.name)
            }
        }
        current = parent
    }
    return null
}

/**
 * Every CakePHP 2 unit of the project: the app, the plugins under its `Plugin` directory and the
 * `plugins` directory beside it, and the configured CakePHP 2 plugins.
 */
fun cakeTwoUnits(settings: Settings): List<CakeTwoUnit> {
    val appDirectory = settings.configuredDirectory(settings.cake2AppDirectory) ?: return emptyList()
    val result = mutableListOf(CakeTwoUnit(appDirectory, null))
    val pluginRoots = listOfNotNull(appDirectory.findChild("Plugin"), appDirectory.parent?.findChild("plugins"))
    for (root in pluginRoots.filter { it.isDirectory }) {
        for (child in root.children.filter { it.isDirectory }) {
            cakeTwoUnitOf(settings, child)?.takeIf { it.directory == child }?.let { result.add(it) }
        }
    }
    for (plugin in cakeTwoConfiguredPlugins(settings)) {
        if (result.none { it.directory == plugin.directory }) {
            result.add(plugin)
        }
    }
    return result
}

private fun cakeTwoConfiguredPlugins(settings: Settings): List<CakeTwoUnit> =
    settings.pluginConfigs.filterIsInstance<CakeTwoPluginConfig>()
        .filter { it.pluginName.isNotBlank() }
        .mapNotNull { config -> settings.configuredDirectory(config.pluginPath)?.let { CakeTwoUnit(it, config.pluginName) } }

/**
 * Whether the route targets written in [file] follow the CakePHP 2 rules: with one version
 * enabled that version's, and with both those of the version the file's location belongs to.
 */
fun usesCakeTwoRouteRules(settings: Settings, file: VirtualFile?): Boolean = when {
    !settings.cake2Enabled -> false
    !settings.cake3Enabled -> true
    else -> file != null && cakeTwoUnitOf(settings, file) != null
}

/**
 * How a route target names a CakePHP 2 controller class, or null when the class is not one: a
 * class named `...Controller` directly in the `Controller` directory of a unit.
 */
fun cakeTwoRouteControllerName(settings: Settings, phpClass: PhpClass): RouteControllerName? {
    val name = phpClass.name.takeIf { it.endsWith("Controller") }?.removeSuffix("Controller")
        ?.takeIf { it.isNotEmpty() } ?: return null
    // During completion the class is in a copy of the file, so look up the original:
    val directory = phpClass.containingFile?.originalFile?.virtualFile?.parent ?: return null
    if (directory.name != "Controller") {
        return null
    }
    val unit = cakeTwoUnitOf(settings, directory) ?: return null
    if (directory.parent != unit.directory) {
        return null
    }
    return RouteControllerName(unit.plugin, null, name)
}

/**
 * The CakePHP 2 controllers a route target can name, with how it names them: the concrete
 * subclasses of `Controller` in a unit's `Controller` directory, except the app's and each
 * plugin's base controller.
 */
fun cakeTwoRouteControllers(phpIndex: PhpIndex, settings: Settings): List<Pair<PhpClass, RouteControllerName>> =
    phpIndex.getAllSubclasses(CAKE_TWO_CONTROLLER_PARENT_CLASS)
        .filter { !it.isAbstract }
        .mapNotNull { phpClass -> cakeTwoRouteControllerName(settings, phpClass)?.let { phpClass to it } }
        .filter { (_, name) ->
            name.name != "App" && (name.plugin == null || name.name != cakeTwoCamelize(name.plugin) + "App")
        }

/**
 * A route key value as the CakePHP 2 dispatcher reads a controller or plugin name.
 */
fun cakeTwoCamelize(name: String): String = name.underscoreToCamelCase().latinCapitalize()

/**
 * How CakePHP 2 spells a controller or plugin name in a route key.
 */
fun cakeTwoUnderscore(name: String): String = name.camelCaseToUnderscore()

/**
 * The routing prefixes of the project: the literal `Routing.prefixes` written in the app's
 * `Config/core.php`, and the literal `prefix` keys of the `Router::connect()` calls in each
 * unit's `Config/routes.php`.
 */
fun cakeTwoRoutingPrefixes(project: Project, settings: Settings): Set<String> {
    val psiManager = PsiManager.getInstance(project)
    val result = linkedSetOf<String>()
    val appDirectory = settings.configuredDirectory(settings.cake2AppDirectory) ?: return result
    appDirectory.findFileByRelativePath("Config/core.php")?.let { psiManager.findFile(it) }?.let { core ->
        for (call in PsiTreeUtil.findChildrenOfType(core, MethodReference::class.java)) {
            val arguments = call.parameterList?.parameters ?: continue
            if (call.name != "write" || (arguments.getOrNull(0) as? StringLiteralExpression)?.contents != "Routing.prefixes") {
                continue
            }
            val values = arguments.getOrNull(1) as? ArrayCreationExpression ?: continue
            PsiTreeUtil.findChildrenOfType(values, StringLiteralExpression::class.java)
                .mapTo(result) { it.contents }
        }
    }
    for (unit in cakeTwoUnits(settings)) {
        val routes = unit.directory.findFileByRelativePath("Config/routes.php")?.let { psiManager.findFile(it) } ?: continue
        for (call in PsiTreeUtil.findChildrenOfType(routes, MethodReference::class.java)) {
            if (call.name != "connect" || (call.classReference as? ClassReference)?.name != "Router") {
                continue
            }
            val target = call.parameterList?.parameters?.getOrNull(1) as? ArrayCreationExpression ?: continue
            for (element in target.hashElements) {
                if ((element.key as? StringLiteralExpression)?.contents == "prefix") {
                    (element.value as? StringLiteralExpression)?.contents?.let { result.add(it) }
                }
            }
        }
    }
    return result.filter { it.isNotBlank() }.toSet()
}

/**
 * The route target a CakePHP 2 array literal spells out. In `Router::connect()` ([inConnect])
 * the `prefix` key or a true `'{prefix}' => true` flag selects a prefix and a false flag is left
 * out; in a URL array only a flag selects one, a false or null flag is an explicit none, and the
 * `prefix` key is not read. `'plugin' => false` is an explicit none like `null`.
 */
fun cakeTwoRouteTargetFromArray(array: ArrayCreationExpression, prefixes: Set<String>, inConnect: Boolean): RouteTarget {
    var target = RouteTarget()
    for (element in array.hashElements) {
        val key = (element.key as? StringLiteralExpression)?.contents ?: continue
        val value = element.value
        val literal = (value as? StringLiteralExpression)?.contents
        val constant = (value as? ConstantReference)?.name?.lowercase()
        target = when {
            key == "plugin" -> target.copy(
                plugin = when {
                    constant == "null" || constant == "false" -> RouteKey.None
                    literal != null -> RouteKey.Named(literal)
                    else -> RouteKey.Absent
                }
            )
            key == "controller" -> target.copy(controller = literal)
            key == "action" -> target.copy(action = literal)
            key == "prefix" && inConnect && literal != null && target.prefix == RouteKey.Absent ->
                target.copy(prefix = RouteKey.Named(literal))
            key in prefixes && constant == "true" && target.prefix == RouteKey.Absent ->
                target.copy(prefix = RouteKey.Named(key))
            key in prefixes && !inConnect && (constant == "false" || constant == "null") ->
                target.copy(prefix = RouteKey.None)
            else -> target
        }
    }
    return target
}

/**
 * [target] as connected by `Router::connect()` or `Router::redirect()`, with no scope or request
 * to default it: a missing plugin or prefix is none, and a missing controller is the plugin's
 * own name.
 */
fun cakeTwoResolveInRoute(target: RouteTarget): ResolvedRouteTarget {
    val plugin = (target.plugin as? RouteKey.Named)?.name
    return ResolvedRouteTarget(
        plugin = RouteValue.Known(plugin),
        prefix = RouteValue.Known((target.prefix as? RouteKey.Named)?.name),
        controller = target.controller ?: plugin,
        action = target.action,
    )
}

/**
 * A controller a CakePHP 2 URL-building array may run under, with its class.
 */
data class CakeTwoRouteContext(val controller: RouteContextController, val phpClass: PhpClass)

/**
 * The CakePHP 2 controllers a URL-building array at [element] may run under: the enclosing
 * controller class, with the prefix and action from the enclosing public method's name, or every
 * controller of the view file's plugin that renders it, with the prefix from the view file's name
 * and an unknown action. Empty anywhere else.
 */
fun cakeTwoRouteContextOf(settings: Settings, element: PsiElement, prefixes: Set<String>): List<CakeTwoRouteContext> {
    val project = element.project
    val enclosingClass = PsiTreeUtil.getParentOfType(element, PhpClass::class.java)
    if (enclosingClass != null) {
        val name = cakeTwoRouteControllerName(settings, enclosingClass) ?: return emptyList()
        val method = PsiTreeUtil.getParentOfType(element, Method::class.java)
            ?.takeIf { it.access.isPublic && !it.isStatic }
        val (prefix, action) = method?.name?.let { splitPrefix(it, prefixes) } ?: (null to null)
        return listOf(CakeTwoRouteContext(RouteContextController(name.plugin, prefix, name.name, action), enclosingClass))
    }
    // During completion the element is in a copy of the file, so look up the original:
    val file = element.containingFile?.originalFile?.virtualFile ?: return emptyList()
    val viewFile = viewFileOf(project, settings, file) ?: return emptyList()
    val (prefix, _) = splitPrefix(viewFile.templateKey.substringAfterLast('/'), prefixes)
    val phpIndex = PhpIndex.getInstance(project)
    return RenderingControllers.of(project, viewFile)
        .filter { it.isAnyControllerClass() && !it.isAnyCellClass() }
        .flatMap { phpIndex.getClassesByFQN(it) }
        .mapNotNull { phpClass ->
            val name = cakeTwoRouteControllerName(settings, phpClass) ?: return@mapNotNull null
            if (!samePlugin(name.plugin, viewFile.plugin)) {
                return@mapNotNull null
            }
            CakeTwoRouteContext(RouteContextController(name.plugin, prefix, name.name, null), phpClass)
        }
        .distinctBy { it.phpClass }
}

// `admin_index` with `admin` listed is the action `index` with the prefix `admin`:
private fun splitPrefix(name: String, prefixes: Set<String>): Pair<String?, String> {
    val prefix = prefixes.firstOrNull { name.startsWith(it + "_") && name.length > it.length + 1 }
        ?: return null to name
    return prefix to name.substring(prefix.length + 1)
}

private fun samePlugin(a: String?, b: String?): Boolean = when {
    a == null || b == null -> a == b
    else -> cakeTwoCamelize(a) == cakeTwoCamelize(b)
}

/**
 * [target] as built in the request of each of [candidates], following CakePHP 2's
 * `Router::url()`: the request fills in the plugin, prefix and controller the target leaves out,
 * and the action when the target's controller is absent or written as the request's. An action
 * written with the resolved prefix is the action without it. [controller] stands in for a
 * missing `controller` key when the call supplies its own default, as `Form->create()` does.
 */
fun cakeTwoResolveInContext(
    target: RouteTarget,
    candidates: List<CakeTwoRouteContext>,
    controller: (CakeTwoRouteContext) -> FormCreateController = { FormCreateController.Request },
): List<ResolvedRouteTarget> {
    if (candidates.isEmpty()) {
        return listOf(
            ResolvedRouteTarget(
                plugin = cakeTwoResolveKey(target.plugin, RouteValue.Unknown),
                prefix = cakeTwoResolveKey(target.prefix, RouteValue.Unknown),
                controller = target.controller,
                action = target.action?.let { stripPrefix(it, cakeTwoResolveKey(target.prefix, RouteValue.Unknown)) },
            )
        )
    }
    return candidates.mapNotNull { context ->
        val candidate = context.controller
        val defaultController = when (val value = controller(context)) {
            FormCreateController.Request -> null
            FormCreateController.Unknown -> if (target.controller == null) return@mapNotNull null else null
            is FormCreateController.Named -> value.name
        }
        val prefix = cakeTwoResolveKey(target.prefix, RouteValue.Known(candidate.prefix))
        val writtenController = target.controller ?: defaultController
        val sameController = writtenController == null || writtenController == cakeTwoUnderscore(candidate.controller)
        val action = when {
            target.action != null -> stripPrefix(target.action, prefix)
            !sameController -> "index"
            candidate.action == null -> null
            // An explicit none keeps the request's action as the router has it, with its prefix:
            target.prefix == RouteKey.None && candidate.prefix != null -> "${candidate.prefix}_${candidate.action}"
            else -> candidate.action
        }
        ResolvedRouteTarget(
            plugin = cakeTwoResolveKey(target.plugin, RouteValue.Known(candidate.plugin)),
            prefix = prefix,
            controller = writtenController ?: candidate.controller,
            action = action,
        )
    }.distinct()
}

private fun cakeTwoResolveKey(key: RouteKey, default: RouteValue): RouteValue = when (key) {
    is RouteKey.Named -> RouteValue.Known(key.name)
    RouteKey.None, RouteKey.False -> RouteValue.Known(null)
    RouteKey.Absent -> default
}

private fun stripPrefix(action: String, prefix: RouteValue): String {
    val name = (prefix as? RouteValue.Known)?.name ?: return action
    return if (action.startsWith(name + "_") && action.length > name.length + 1) action.substring(name.length + 1) else action
}

/**
 * The controller a `Form->create()` call fills in for a missing `controller` key of its `url`
 * option: the request's, one named after the form's model, or one the plugin cannot tell.
 */
sealed class FormCreateController {
    object Request : FormCreateController()
    object Unknown : FormCreateController()
    data class Named(val name: String) : FormCreateController()
}

/**
 * The controller `Form->create()` [call] fills in for a missing `controller` key when it runs
 * under [candidate]: from the model argument when it is a string literal, the request's for
 * `false`, and otherwise from the candidate's first model.
 */
fun cakeTwoFormCreateController(call: MethodReference, candidate: CakeTwoRouteContext): FormCreateController {
    val arguments = call.parameterList?.parameters ?: emptyArray()
    val model = arguments.getOrNull(0)?.takeIf { arguments.size >= 2 || it !is ArrayCreationExpression }
    val modelName = when {
        model == null -> firstModelOf(candidate.phpClass) ?: return FormCreateController.Request
        model is StringLiteralExpression -> model.contents.ifEmpty { null }
            ?: firstModelOf(candidate.phpClass) ?: return FormCreateController.Request
        model is ConstantReference && model.name.equals("false", ignoreCase = true) -> return FormCreateController.Request
        model is ConstantReference && model.name.equals("null", ignoreCase = true) ->
            firstModelOf(candidate.phpClass) ?: return FormCreateController.Request
        else -> return FormCreateController.Unknown
    }
    if (modelName.isEmpty()) {
        return FormCreateController.Unknown
    }
    return FormCreateController.Named(cakeTwoUnderscore(modelName.substringAfterLast('.').pluralize()))
}

/**
 * The first model of [controllerClass]: the first entry of its own literal `$uses` array, none
 * for `$uses = false` or `null`, the empty string when it cannot be read, and the controller's
 * name singularized when it declares no `$uses` or `true`.
 */
private fun firstModelOf(controllerClass: PhpClass): String? {
    val defaultModel = controllerClass.name.removeSuffix("Controller").singularize()
    val uses = controllerClass.ownFields.firstOrNull { it.name == "uses" && !it.modifier.isStatic }
        ?: return defaultModel
    return when (val value = uses.defaultValue) {
        null -> defaultModel
        is ArrayCreationExpression -> {
            val first = value.children.firstOrNull() ?: return defaultModel
            PsiTreeUtil.findChildOfType(first, StringLiteralExpression::class.java, false)?.contents ?: ""
        }
        is ConstantReference -> when (value.name?.lowercase()) {
            "false", "null" -> null
            "true" -> defaultModel
            else -> ""
        }
        else -> ""
    }
}

/**
 * Whether a controller named [name] is one [target] can resolve to under the CakePHP 2 rules: the
 * controller key camelized is the class name, and the plugin, when known, is the class's unit's.
 */
fun ResolvedRouteTarget.cakeTwoMatches(name: RouteControllerName): Boolean {
    if (controller != null && cakeTwoCamelize(controller) != name.name) {
        return false
    }
    return when (val plugin = plugin) {
        RouteValue.Unknown -> true
        is RouteValue.Known -> samePlugin(plugin.name, name.plugin)
    }
}

/**
 * A CakePHP 2 action: the method that runs and the name a route target gives it.
 */
data class CakeTwoAction(val method: Method, val name: String)

/**
 * The actions of [controllerClass] under the CakePHP 2 rules: its public, non-static methods,
 * inherited ones included, that `Controller` and `CakeObject` do not declare and whose name does
 * not start with `_`. With a known prefix only the methods named with it, under the name without
 * it; with none known to be set, the methods not named with any of [prefixes].
 */
fun cakeTwoRouteActions(
    phpIndex: PhpIndex,
    controllerClass: PhpClass,
    prefix: RouteValue,
    prefixes: Set<String>,
): List<CakeTwoAction> {
    val excluded = listOf(CAKE_TWO_CONTROLLER_PARENT_CLASS, CAKE_TWO_OBJECT_CLASS)
        .flatMap { phpIndex.getClassesByFQN(it) }
        .flatMap { it.methods.toList() }
        .mapTo(HashSet()) { it.name.lowercase() }
    val seen = HashSet<String>()
    val result = mutableListOf<CakeTwoAction>()
    val visited = mutableSetOf<String>()
    var current: PhpClass? = controllerClass
    while (current != null && visited.add(current.fqn) &&
        !current.fqn.equals(CAKE_TWO_CONTROLLER_PARENT_CLASS, ignoreCase = true)
    ) {
        for (method in current.ownMethods) {
            val name = method.name
            val key = name.lowercase()
            if (!method.access.isPublic || method.isStatic || name.startsWith("_") || key in excluded || !seen.add(key)) {
                continue
            }
            val actionName = when (prefix) {
                RouteValue.Unknown -> name
                is RouteValue.Known -> when (val prefixName = prefix.name) {
                    null -> name.takeIf { splitPrefix(it, prefixes).first == null }
                    else -> name.takeIf { it.startsWith(prefixName + "_") && it.length > prefixName.length + 1 }
                        ?.substring(prefixName.length + 1)
                }
            } ?: continue
            result.add(CakeTwoAction(method, actionName))
        }
        current = current.superClass
    }
    return result
}
