package com.daveme.chocolateCakePHP.routing

import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

private val routeScopeMethods = setOf("scope", "prefix", "plugin")

/**
 * The scope the `scope()`, `prefix()` and `plugin()` closures enclosing [element] give it. Only
 * closures written as arguments of those calls count; outer prefixes join inner ones with `/`.
 */
fun routeScopeOf(element: PsiElement): RouteScope {
    var plugin: String? = null
    val prefixes = ArrayDeque<String>()
    var closure: Function? = PsiTreeUtil.getParentOfType(element, Function::class.java)
    while (closure != null) {
        val call = enclosingScopeCall(closure)
        if (call != null) {
            val name = call.name
            val firstArgument = (call.parameterList?.getParameter(0) as? StringLiteralExpression)?.contents
            // The params come before the callback up to CakePHP 5, and after it from 6:
            val params = call.parameterList?.parameters?.drop(1)?.take(2)
                ?.firstNotNullOfOrNull { it as? ArrayCreationExpression }
            when (name) {
                "prefix" -> firstArgument?.let { prefixes.addFirst(it) }
                "plugin" -> if (plugin == null) plugin = firstArgument
                "scope" -> {
                    val target = params?.let { routeTargetFromArray(it) } ?: RouteTarget()
                    (target.prefix as? RouteKey.Named)?.let { prefixes.addFirst(it.name) }
                    if (plugin == null) {
                        plugin = (target.plugin as? RouteKey.Named)?.name
                    }
                }
            }
        }
        closure = PsiTreeUtil.getParentOfType(closure, Function::class.java)
    }
    return RouteScope(plugin, prefixes.joinToString("/").ifEmpty { null })
}

/**
 * Whether [closure] is the callback of a `scope()`, `prefix()` or `plugin()` call, whose
 * parameter is a route builder.
 */
fun isRouteScopeClosure(closure: Function): Boolean = enclosingScopeCall(closure) != null

// The closure may sit inside a wrapper expression node, so find the argument that ends with it:
private fun enclosingScopeCall(closure: Function): MethodReference? {
    val parameterList = PsiTreeUtil.getParentOfType(closure, ParameterList::class.java) ?: return null
    val isArgument = parameterList.parameters.any {
        PsiTreeUtil.isAncestor(it, closure, false) && it.textRange.endOffset == closure.textRange.endOffset
    }
    if (!isArgument) {
        return null
    }
    val call = parameterList.parent as? MethodReference ?: return null
    return call.takeIf { it.name in routeScopeMethods }
}
