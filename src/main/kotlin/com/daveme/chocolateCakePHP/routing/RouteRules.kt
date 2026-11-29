package com.daveme.chocolateCakePHP.routing

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.ResolvedRouteTarget
import com.daveme.chocolateCakePHP.cake.RouteAction
import com.daveme.chocolateCakePHP.cake.RouteControllerName
import com.daveme.chocolateCakePHP.cake.RouteScope
import com.daveme.chocolateCakePHP.cake.RouteTarget
import com.daveme.chocolateCakePHP.cake.cakeTwoUnitOf
import com.daveme.chocolateCakePHP.cake.routeScopeOf
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.PhpClass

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
 * The rules the route targets written in [file] follow, or null when no CakePHP version is
 * enabled.
 */
internal fun routeRulesOf(project: Project, settings: Settings, file: VirtualFile?): RouteRules? = when {
    usesCakeTwoRouteRules(settings, file) -> CakeTwoRouteRules(project, settings)
    settings.cake3Enabled -> CakeThreeRouteRules(project, settings)
    else -> null
}

/**
 * The kind of value a route target key takes.
 */
enum class RouteTargetKeyValue { STRING, ARRAY, TRUE, FALSE }

/**
 * A key a route target array can take, with a short description of it.
 */
data class RouteTargetKey(val name: String, val typeText: String?, val value: RouteTargetKeyValue)

internal val controllerTargetKey = RouteTargetKey("controller", null, RouteTargetKeyValue.STRING)
internal val actionTargetKey = RouteTargetKey("action", null, RouteTargetKeyValue.STRING)
internal val pluginTargetKey = RouteTargetKey("plugin", null, RouteTargetKeyValue.STRING)
internal val prefixTargetKey = RouteTargetKey("prefix", null, RouteTargetKeyValue.STRING)
internal val queryTargetKey = RouteTargetKey("?", "query", RouteTargetKeyValue.ARRAY)
internal val fragmentTargetKey = RouteTargetKey("#", "fragment", RouteTargetKeyValue.STRING)

/**
 * How one CakePHP version reads the route targets of a project.
 */
internal abstract class RouteRules(protected val project: Project, protected val settings: Settings) {

    protected val phpIndex: PhpIndex = PhpIndex.getInstance(project)

    /**
     * The controllers a route target can name, with how it names them.
     */
    abstract val controllers: List<Pair<PhpClass, RouteControllerName>>

    /**
     * The route target the array of [position] spells out.
     */
    protected abstract fun targetFromArray(position: RouteTargetPosition.ArrayKey): RouteTarget

    /**
     * [target] as a route builder call connects it inside [scope], or null for a target the
     * call rejects.
     */
    abstract fun resolveInScope(target: RouteTarget, scope: RouteScope): ResolvedRouteTarget?

    /**
     * [target] as the URL-building call of [position] builds it, in each request it may run in.
     */
    protected abstract fun resolveInContext(
        position: RouteTargetPosition.ArrayKey,
        target: RouteTarget,
    ): List<ResolvedRouteTarget>

    /**
     * The target a resources call inside [scope] names with [name], or the target every
     * controller it can name matches when [name] is null. Null when the call rejects it.
     */
    abstract fun resolveResources(name: String?, scope: RouteScope): ResolvedRouteTarget?

    /**
     * Whether a controller named [name] is one [target] can resolve to. Unknown parts of the
     * target match anything.
     */
    abstract fun matches(target: ResolvedRouteTarget, name: RouteControllerName): Boolean

    /**
     * The controller classes the controller of [target] resolves to.
     */
    abstract fun controllersOf(target: ResolvedRouteTarget): List<PhpClass>

    /**
     * The actions of [controllerClass] that [target] can name.
     */
    abstract fun actionsOf(controllerClass: PhpClass, target: ResolvedRouteTarget): List<RouteAction>

    /**
     * How a `controller` key spells [name].
     */
    abstract fun controllerKey(name: RouteControllerName): String

    /**
     * How a resources call spells [name].
     */
    abstract fun resourcesName(name: RouteControllerName): String

    /**
     * How a `Controller::action` string inside [scope] spells [name], or null when it cannot
     * reach the controller.
     */
    abstract fun stringTargetName(scope: RouteScope, name: RouteControllerName): String?

    /**
     * The text that tells [phpClass] apart from other controllers of the same name.
     */
    abstract fun controllerTypeText(phpClass: PhpClass, name: RouteControllerName): String

    /**
     * The names a `plugin` key can take, in a route inside [scope] or in a URL array when it is
     * null.
     */
    abstract fun pluginNames(scope: RouteScope?): Collection<String>

    /**
     * The names the `prefix` key of an array resolving to [targets] can take.
     */
    abstract fun prefixNames(targets: List<ResolvedRouteTarget>): Collection<String>

    /**
     * The directories the prefix of [target] stands for.
     */
    abstract fun prefixDirectoriesOf(target: ResolvedRouteTarget): List<PsiElement>

    /**
     * The keys the target array of a [kind] call to the method [method] can take.
     */
    abstract fun targetKeys(kind: RouteTargetCallKind, method: String): List<RouteTargetKey>

    /**
     * Whether an `action` key written as [written] names the action [name].
     */
    protected open fun sameAction(written: String, name: String): Boolean = written == name

    /**
     * The targets the array of [position] resolves to, read with [edit] applied to it first.
     */
    fun resolve(
        position: RouteTargetPosition.ArrayKey,
        edit: (RouteTarget) -> RouteTarget = { it },
    ): List<ResolvedRouteTarget> {
        val target = edit(targetFromArray(position))
        return when (position.kind) {
            RouteTargetCallKind.ROUTE_BUILDER -> listOfNotNull(resolveInScope(target, routeScopeOf(position.array)))
            RouteTargetCallKind.URL_BUILDER -> resolveInContext(position, target)
        }
    }

    /**
     * The methods the action of [target] runs.
     */
    fun actionMethodsOf(target: ResolvedRouteTarget): List<Method> {
        val action = target.action ?: return emptyList()
        return controllersOf(target).flatMap { controllerClass ->
            actionsOf(controllerClass, target).filter { sameAction(action, it.name) }.map { it.method }
        }
    }
}
