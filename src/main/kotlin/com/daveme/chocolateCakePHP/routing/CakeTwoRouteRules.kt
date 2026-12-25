package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.cake.cakeTwoUnitOf
import com.daveme.chocolateCakePHP.cake.cakeTwoUnits
import com.daveme.chocolateCakePHP.cake.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.cake.detectedCakeTwoRoutingPrefixes
import com.daveme.chocolateCakePHP.cake.isAnyCellClass
import com.daveme.chocolateCakePHP.cake.isAnyControllerClass
import com.daveme.chocolateCakePHP.cake.latinCapitalize
import com.daveme.chocolateCakePHP.cake.pluralize
import com.daveme.chocolateCakePHP.cake.singularize
import com.daveme.chocolateCakePHP.cake.underscoreToCamelCase
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.allSubclassesRecursively
import com.daveme.chocolateCakePHP.view.RenderingControllers
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ConstantReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

private const val CONTROLLER_CLASS = "\\Controller"
private const val OBJECT_CLASS = "\\CakeObject"

/**
 * A controller whose request a URL is built in, with its class.
 */
private data class RequestController(val context: RouteContextController, val phpClass: PhpClass)

/**
 * The name of an action method: its routing prefix, or null without one, and the action.
 */
private data class ActionMethodName(val prefix: String?, val action: String)

/**
 * The route target rules of CakePHP 2.
 */
internal class CakeTwoRouteRules(settings: Settings) : RouteRules(settings) {

    /**
     * The concrete subclasses of `Controller` in a unit's `Controller` directory, except the
     * app's and each plugin's base controller.
     */
    override val controllers: List<NamedController> by lazy {
        phpIndex.allSubclassesRecursively(CONTROLLER_CLASS)
            .filter { !it.isAbstract }
            .mapNotNull { phpClass -> controllerName(phpClass)?.let { NamedController(phpClass, it) } }
            .filter { (_, name) ->
                name.name != "App" && (name.plugin == null || name.name != camelize(name.plugin) + "App")
            }
    }

    /**
     * The routing prefixes of the project: the ones found in its code and the ones given in the
     * settings.
     */
    private val prefixes: Set<String> by lazy {
        detectedCakeTwoRoutingPrefixes(settings) + settings.cakeTwoRoutingPrefixes
    }

    /**
     * In `Router::connect()` the `prefix` key or a true `'{prefix}' => true` flag selects a
     * prefix and a false flag is left out; in a URL array only a flag selects one, a false or
     * null flag is an explicit none, and the `prefix` key is not read. `'plugin' => false` is an
     * explicit none like `null`.
     */
    override fun targetFromArray(position: RouteTargetPosition.ArrayKey): RouteTarget {
        val inConnect = position.kind == RouteTargetCallKind.ROUTE_BUILDER && position.call.name == "connect"
        var target = RouteTarget()
        for (element in position.array.hashElements) {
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
     * There is no scope or request to default a connected target: a missing plugin or prefix is
     * none, and a missing controller is the plugin's own name.
     */
    override fun resolveInScope(target: RouteTarget, scope: RouteScope): ResolvedRouteTarget {
        val plugin = (target.plugin as? RouteKey.Named)?.name
        return ResolvedRouteTarget(
            plugin = RouteValue.Known(plugin),
            prefix = RouteValue.Known((target.prefix as? RouteKey.Named)?.name),
            controller = target.controller ?: plugin,
            action = target.action,
        )
    }

    /**
     * The request fills in the plugin, prefix and controller the target leaves out, and the
     * action when the target's controller is absent or written as the request's. An action
     * written with the resolved prefix is the action without it. `Form->create()` supplies its
     * own default for a missing `controller` key.
     */
    override fun resolveInContext(
        position: RouteTargetPosition.ArrayKey,
        target: RouteTarget,
    ): List<ResolvedRouteTarget> {
        val candidates = contextOf(position.array)
        if (candidates.isEmpty()) {
            val prefix = resolveKey(target.prefix, RouteValue.Unknown)
            return listOf(
                ResolvedRouteTarget(
                    plugin = resolveKey(target.plugin, RouteValue.Unknown),
                    prefix = prefix,
                    controller = target.controller,
                    action = target.action?.let { stripPrefix(it, prefix) },
                )
            )
        }
        val formCreate = position.call.takeIf { it.name == "create" }
        return candidates.mapNotNull { (candidate, candidateClass) ->
            val formController = formCreate?.let { formCreateController(it, candidateClass) }
                ?: FormCreateController.Request
            val defaultController = when (formController) {
                FormCreateController.Request -> null
                FormCreateController.Unknown -> if (target.controller == null) return@mapNotNull null else null
                is FormCreateController.Named -> formController.name
            }
            val prefix = resolveKey(target.prefix, RouteValue.Known(candidate.prefix))
            val writtenController = target.controller ?: defaultController
            val sameController = writtenController == null ||
                writtenController == candidate.controller.camelCaseToUnderscore()
            val action = when {
                target.action != null -> stripPrefix(target.action, prefix)
                !sameController -> "index"
                candidate.action == null -> null
                // An explicit none keeps the request's action as the router has it, with its prefix:
                target.prefix == RouteKey.None && candidate.prefix != null -> "${candidate.prefix}_${candidate.action}"
                else -> candidate.action
            }
            ResolvedRouteTarget(
                plugin = resolveKey(target.plugin, RouteValue.Known(candidate.plugin)),
                prefix = prefix,
                controller = writtenController ?: candidate.controller,
                action = action,
            )
        }.distinct()
    }

    // 'posts' or 'Plugin.posts'
    override fun resolveResources(name: String?, scope: RouteScope): ResolvedRouteTarget {
        val plugin = when (name) {
            null -> RouteValue.Unknown
            else -> RouteValue.Known(name.substringBeforeLast('.', "").ifEmpty { null })
        }
        return ResolvedRouteTarget(plugin, RouteValue.Known(null), name?.substringAfterLast('.'), null)
    }

    /**
     * The controller key camelized is the class name, and the plugin, when known, is the
     * class's unit's.
     */
    override fun matches(target: ResolvedRouteTarget, name: RouteControllerName): Boolean {
        if (target.controller != null && camelize(target.controller) != name.name) {
            return false
        }
        return when (val plugin = target.plugin) {
            RouteValue.Unknown -> true
            is RouteValue.Known -> samePlugin(plugin.name, name.plugin)
        }
    }

    override fun controllersOf(target: ResolvedRouteTarget): List<PhpClass> {
        if (target.controller == null) {
            return emptyList()
        }
        return controllers.filter { (_, name) -> matches(target, name) }.map { it.phpClass }
    }

    /**
     * The public, non-static methods of [controllerClass], inherited ones included, that
     * `Controller` and `CakeObject` do not declare and whose name does not start with `_`. With
     * a known prefix only the methods named with it, under the name without it; with none known
     * to be set, the methods not named with any routing prefix.
     */
    override fun actionsOf(controllerClass: PhpClass, target: ResolvedRouteTarget): List<RouteAction> {
        val prefix = target.prefix
        val excluded = listOf(CONTROLLER_CLASS, OBJECT_CLASS)
            .flatMap { phpIndex.getClassesByFQN(it) }
            .flatMap { it.methods.toList() }
            .mapTo(HashSet()) { it.name.lowercase() }
        val seen = HashSet<String>()
        val result = mutableListOf<RouteAction>()
        val visited = mutableSetOf<String>()
        var current: PhpClass? = controllerClass
        while (current != null &&
            visited.add(current.fqn) &&
            !current.fqn.equals(CONTROLLER_CLASS, ignoreCase = true)
        ) {
            for (method in current.ownMethods) {
                val name = method.name
                val key = name.lowercase()
                if (!method.access.isPublic ||
                    method.isStatic ||
                    name.startsWith("_") ||
                    key in excluded ||
                    !seen.add(key)
                ) {
                    continue
                }
                val actionName = when (prefix) {
                    RouteValue.Unknown -> name
                    is RouteValue.Known -> when (val prefixName = prefix.name) {
                        null -> name.takeIf { splitPrefix(it).prefix == null }
                        else -> withoutPrefix(name, prefixName)
                    }
                } ?: continue
                result.add(RouteAction(method, actionName))
            }
            current = current.superClass
        }
        return result
    }

    override fun sameAction(written: String, name: String): Boolean = written.equals(name, ignoreCase = true)

    override fun controllerKey(name: RouteControllerName): String = name.name.camelCaseToUnderscore()

    override fun resourcesName(name: RouteControllerName): String =
        name.plugin?.let { "$it." }.orEmpty() + controllerKey(name)

    override fun stringTargetName(scope: RouteScope, name: RouteControllerName): String? = null

    override fun controllerTypeText(phpClass: PhpClass, name: RouteControllerName): String =
        name.plugin?.let { "$it.${phpClass.name}" } ?: phpClass.name

    override fun pluginNames(scope: RouteScope?): Collection<String> =
        cakeTwoUnits(settings).mapNotNull { it.plugin }.map { it.camelCaseToUnderscore() }.distinct()

    override fun prefixNames(targets: List<ResolvedRouteTarget>): Collection<String> = prefixes

    override fun prefixDirectoriesOf(target: ResolvedRouteTarget): List<PsiElement> = emptyList()

    // Router::connect() reads the `prefix` key; Router::redirect() builds its target as a URL:
    override fun targetKeys(kind: RouteTargetCallKind, method: String): List<RouteTargetKey> {
        val prefixFlags = prefixes.map { RouteTargetKey(it, "prefix flag", RouteTargetKeyValue.TRUE) }
        if (kind == RouteTargetCallKind.ROUTE_BUILDER && method != "redirect") {
            return listOf(controllerTargetKey, actionTargetKey, pluginTargetKey, prefixTargetKey) + prefixFlags
        }
        return listOf(controllerTargetKey, actionTargetKey, pluginTargetKey) + prefixFlags + listOf(
            queryTargetKey,
            fragmentTargetKey,
            RouteTargetKey("ext", "extension", RouteTargetKeyValue.STRING),
            RouteTargetKey("full_base", "full URL", RouteTargetKeyValue.TRUE),
            RouteTargetKey("base", "base path", RouteTargetKeyValue.FALSE),
        )
    }

    /**
     * How a route target names [phpClass], or null when the class is not a controller: a class
     * named `...Controller` directly in the `Controller` directory of a unit.
     */
    private fun controllerName(phpClass: PhpClass): RouteControllerName? {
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
     * The controllers a URL-building array at [element] may run under, each with its class: the
     * enclosing controller class, with the prefix and action from the enclosing public method's
     * name, or every controller of the view file's plugin that renders it, with the prefix from
     * the view file's name and an unknown action. Empty anywhere else.
     */
    private fun contextOf(element: PsiElement): List<RequestController> {
        val enclosingClass = PsiTreeUtil.getParentOfType(element, PhpClass::class.java)
        if (enclosingClass != null) {
            val name = controllerName(enclosingClass) ?: return emptyList()
            val method = PsiTreeUtil.getParentOfType(element, Method::class.java)
                ?.takeIf { it.access.isPublic && !it.isStatic }
            val methodName = method?.name?.let { splitPrefix(it) }
            val context = RouteContextController(name.plugin, methodName?.prefix, name.name, methodName?.action)
            return listOf(RequestController(context, enclosingClass))
        }
        // During completion the element is in a copy of the file, so look up the original:
        val file = element.containingFile?.originalFile?.virtualFile ?: return emptyList()
        val viewFile = viewFileOf(settings, file) ?: return emptyList()
        val prefix = splitPrefix(viewFile.templateKey.substringAfterLast('/')).prefix
        return RenderingControllers.of(settings.project, viewFile)
            .filter { it.isAnyControllerClass() && !it.isAnyCellClass() }
            .flatMap { phpIndex.getClassesByFQN(it) }
            .mapNotNull { phpClass ->
                val name = controllerName(phpClass) ?: return@mapNotNull null
                if (!samePlugin(name.plugin, viewFile.plugin)) {
                    return@mapNotNull null
                }
                RequestController(RouteContextController(name.plugin, prefix, name.name, null), phpClass)
            }
            .distinctBy { it.phpClass }
    }

    /**
     * The controller a `Form->create()` call fills in for a missing `controller` key of its `url`
     * option: the request's, one named after the form's model, or one the plugin cannot tell.
     */
    private sealed class FormCreateController {
        object Request : FormCreateController()
        object Unknown : FormCreateController()
        data class Named(val name: String) : FormCreateController()
    }

    /**
     * The controller `Form->create()` [call] fills in when it runs under [candidate]: from the
     * model argument when it is a string literal, the request's for `false`, and otherwise from
     * the candidate's first model.
     */
    private fun formCreateController(call: MethodReference, candidate: PhpClass): FormCreateController {
        val arguments = call.parameterList?.parameters ?: emptyArray()
        val model = arguments.getOrNull(0)?.takeIf { arguments.size >= 2 || it !is ArrayCreationExpression }
        val modelName = when {
            model == null -> firstModelOf(candidate) ?: return FormCreateController.Request
            model is StringLiteralExpression -> model.contents.ifEmpty { null }
                ?: firstModelOf(candidate) ?: return FormCreateController.Request
            model is ConstantReference && model.name.equals("false", ignoreCase = true) ->
                return FormCreateController.Request
            model is ConstantReference && model.name.equals("null", ignoreCase = true) ->
                firstModelOf(candidate) ?: return FormCreateController.Request
            else -> return FormCreateController.Unknown
        }
        if (modelName.isEmpty()) {
            return FormCreateController.Unknown
        }
        return FormCreateController.Named(modelName.substringAfterLast('.').pluralize().camelCaseToUnderscore())
    }

    /**
     * The first model of [controllerClass]: the first entry of its own literal `$uses` array,
     * none for `$uses = false` or `null`, the empty string when it cannot be read, and the
     * controller's name singularized when it declares no `$uses` or `true`.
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

    // A controller or plugin key as the dispatcher reads it:
    private fun camelize(name: String): String = name.underscoreToCamelCase().latinCapitalize()

    private fun samePlugin(a: String?, b: String?): Boolean = when {
        a == null || b == null -> a == b
        else -> camelize(a) == camelize(b)
    }

    // `admin_index` with `admin` listed is the action `index` with the prefix `admin`:
    private fun splitPrefix(name: String): ActionMethodName =
        prefixes.firstNotNullOfOrNull { prefix -> withoutPrefix(name, prefix)?.let { ActionMethodName(prefix, it) } }
            ?: ActionMethodName(null, name)

    // `admin_index` without the prefix `admin` is `index`; null for a name not written with the prefix
    private fun withoutPrefix(name: String, prefix: String): String? =
        name.takeIf { it.startsWith(prefix + "_") && it.length > prefix.length + 1 }?.substring(prefix.length + 1)

    private fun stripPrefix(action: String, prefix: RouteValue): String =
        (prefix as? RouteValue.Known)?.name?.let { withoutPrefix(action, it) } ?: action
}
