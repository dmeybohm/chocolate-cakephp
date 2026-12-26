package com.daveme.chocolateCakePHP.routing

import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ConstantReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

private val stringRouteTarget =
    Regex(
        """^(?:([A-Za-z0-9]+(?:/[A-Za-z0-9]+)*)\.)?(?:([A-Za-z0-9]+(?:/[A-Za-z0-9]+)*)/)?""" +
            """([A-Za-z0-9]+)::([A-Za-z0-9_]+)$""",
    )

/**
 * The `plugin` or `prefix` key of a route target array: left out, `null`, `false`, or a name.
 * `null` is an explicit none everywhere; what `false` means depends on the call and the version.
 */
sealed class RouteKey {
    object Absent : RouteKey()
    object None : RouteKey()
    object False : RouteKey()
    data class Named(val name: String) : RouteKey()
}

/**
 * A route target as written: the keys of a target array, or the parts of a
 * `[Plugin.][Prefix/]Controller::action` string.
 */
data class RouteTarget(
    val plugin: RouteKey = RouteKey.Absent,
    val prefix: RouteKey = RouteKey.Absent,
    val controller: String? = null,
    val action: String? = null,
)

/**
 * The plugin and prefix the `scope()`, `prefix()` and `plugin()` closures around a route give
 * the targets connected inside them.
 */
data class RouteScope(val plugin: String? = null, val prefix: String? = null)

/**
 * One controller a URL-building array may run under, standing in for the request the URL is
 * built in: its plugin, prefix and name as route keys, and the action when it is known.
 */
data class RouteContextController(
    val plugin: String?,
    val prefix: String?,
    val controller: String,
    val action: String?,
)

/**
 * A plugin or prefix of a resolved target: unknown, or known to be none or a name.
 */
sealed class RouteValue {
    object Unknown : RouteValue()
    data class Known(val name: String?) : RouteValue()
}

/**
 * A route target with the defaults of where it is written applied.
 */
data class ResolvedRouteTarget(
    val plugin: RouteValue,
    val prefix: RouteValue,
    val controller: String?,
    val action: String?,
)

/**
 * A controller class as a route target names it: the plugin it belongs to, the prefix path
 * of the namespaces between `Controller` and the class, and the class name without `Controller`.
 */
data class RouteControllerName(val plugin: String?, val prefix: String?, val name: String)

/**
 * An action of a controller: the method that runs and the name a route target gives it.
 */
data class RouteAction(val method: Method, val name: String)

/**
 * The route target an array literal spells out. Keys and values that are not literals are left
 * out.
 */
fun routeTargetFromArray(array: ArrayCreationExpression): RouteTarget {
    var target = RouteTarget()
    for (element in array.hashElements) {
        val key = (element.key as? StringLiteralExpression)?.contents ?: continue
        val value = element.value
        val literal = (value as? StringLiteralExpression)?.contents
        val constant = (value as? ConstantReference)?.name?.lowercase()
        target = when (key) {
            "plugin" -> target.copy(plugin = routeKey(literal, constant))
            "prefix" -> target.copy(prefix = routeKey(literal, constant))
            "controller" -> target.copy(controller = literal)
            "action" -> target.copy(action = literal)
            else -> target
        }
    }
    return target
}

private fun routeKey(literal: String?, constant: String?): RouteKey = when {
    constant == "null" -> RouteKey.None
    constant == "false" -> RouteKey.False
    literal != null -> RouteKey.Named(literal)
    else -> RouteKey.Absent
}

/**
 * The route target a `[Plugin.][Prefix/]Controller::action` string spells out, or null when the
 * string is not one.
 */
fun routeTargetFromString(target: String): RouteTarget? {
    val match = stringRouteTarget.matchEntire(target) ?: return null
    val (plugin, prefix, controller, action) = match.destructured
    return RouteTarget(
        plugin = if (plugin.isEmpty()) RouteKey.Absent else RouteKey.Named(plugin),
        prefix = if (prefix.isEmpty()) RouteKey.Absent else RouteKey.Named(prefix),
        controller = controller,
        action = action,
    )
}

internal fun resolveKey(key: RouteKey, default: RouteValue): RouteValue = when (key) {
    is RouteKey.Named -> RouteValue.Known(key.name)
    RouteKey.None, RouteKey.False -> RouteValue.Known(null)
    RouteKey.Absent -> default
}
