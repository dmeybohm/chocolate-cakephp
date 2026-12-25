package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * A template name as the code gives it, with the template paths the view builder can have when
 * it renders.
 */
data class GivenTemplateName(val name: String, val templatePaths: List<String> = emptyList())

/**
 * The template names a method gives: its own name when it is an action, which it renders by
 * default, and the names its calls give.
 */
data class MethodTemplateNames(val actionName: GivenTemplateName?, val names: List<GivenTemplateName>)

/**
 * A setTemplate() call on the view builder.
 */
private data class SetTemplateCall(
    val templateNames: List<String>, // Several for ternary / match
    val endOffset: Int               // Text offset where the call ends, which orders the calls
)

// In the order they are called:
private fun findSetTemplateCalls(element: PsiElement): List<SetTemplateCall> =
    PsiTreeUtil.findChildrenOfType(element, MethodReference::class.java)
        .filter { it.name == "setTemplate" && isCalledOnViewBuilder(it) }
        .map { SetTemplateCall(templateNamesFromExpression(it.parameterList?.getParameter(0)), it.textRange.endOffset) }
        .filter { it.templateNames.isNotEmpty() }
        // A chained call ends before the call made on it, though both start at the same `$this`:
        .sortedBy { it.endOffset }

/**
 * The template names of [calls], those of the last call first, as a later call replaces the
 * template an earlier one set.
 *
 * The builder renders the last path and template it was given, whichever came first, so every
 * one of [paths] applies to every template name.
 */
private fun setTemplateNames(calls: List<SetTemplateCall>, paths: List<String>): List<GivenTemplateName> =
    calls.asReversed().flatMap { call -> call.templateNames.map { GivenTemplateName(it, paths) } }

/**
 * The template names a controller or cell method gives, from:
 * - The method name itself when [isAction] is set, as an action renders its own template by default
 * - $this->render('template') calls
 * - $this->viewBuilder()->setTemplate('template') calls
 * - $this->view = 'template' field assignments
 *
 * Only literal string parameters are included (dynamic values like $this->render($var) are filtered out).
 * The result is null for a method that is not an action and names no template.
 */
fun actionNamesFromControllerMethod(method: Method, isAction: Boolean): MethodTemplateNames? {
    val renderCalls = PsiTreeUtil.findChildrenOfAnyType(method, false, MethodReference::class.java)
        as Collection<MethodReference>
    val templatePathSetters = templatePathSettersOf(method)
    val templatePaths = templatePathsOf(templatePathSetters)

    // A render() renders at once, so only the paths before it apply:
    val renderNames = renderCalls.filter { it.name == "render" }.flatMap { call ->
        val pathsBefore = templatePathsBefore(templatePathSetters, call.textRange.startOffset)
        templateNamesFromExpression(call.parameterList?.getParameter(0)).map { GivenTemplateName(it, pathsBefore) }
    }
    val viewBuilderNames = setTemplateNames(findSetTemplateCalls(method), templatePaths)

    // $this->view = 'template' field assignments (CakePHP 2)
    val fieldAssignments = PsiTreeUtil.findChildrenOfType(method, AssignmentExpression::class.java)
    val fieldAssignmentNames = fieldAssignments.flatMap { assignment ->
        if (isFieldOfThis(assignment.variable, "view")) {
            templateNamesFromExpression(assignment.value).map { GivenTemplateName(it, templatePaths) }
        } else {
            emptyList()
        }
    }

    val names = renderNames + viewBuilderNames + fieldAssignmentNames
    if (!isAction && names.isEmpty()) {
        return null
    }
    val actionName = if (isAction) GivenTemplateName(method.name, templatePaths) else null
    return MethodTemplateNames(actionName, names)
}

/**
 * An expression that gives template names, and the template paths they can be under.
 */
internal data class TemplateExpression(val expression: PsiElement?, val templatePaths: List<String>)

/**
 * The expression giving the template names of [call], and the template paths that can be set
 * when it renders, or null when [call] gives no template name. A `$this->render()` call renders
 * at once, so only the paths set before it apply. A `setTemplate()` call on the view builder and
 * a `$this->view` assignment take every path set in their method.
 */
internal fun templateExpressionOf(call: PsiElement): TemplateExpression? =
    when {
        call is MethodReference && RenderMethodPattern.accepts(call, ProcessingContext()) ->
            TemplateExpression(call.parameters.firstOrNull(), templatePathsBefore(call))
        call is MethodReference && call.name == "setTemplate" && isCalledOnViewBuilder(call) ->
            TemplateExpression(call.parameters.firstOrNull(), templatePathsOfContainingMethod(call))
        call is AssignmentExpression && isFieldOfThis(call.variable, "view") ->
            TemplateExpression(call.value, templatePathsOfContainingMethod(call))
        else -> null
    }

/**
 * The template names [call] gives in a controller or cell: a `$this->render()` call, a
 * `setTemplate()` call on the view builder, or a `$this->view` assignment. Null for anything
 * else, and when it gives no literal name.
 */
fun actionNamesFromCall(call: PsiElement): MethodTemplateNames? {
    val (expression, paths) = templateExpressionOf(call) ?: return null
    val names = templateNamesFromExpression(expression).map { GivenTemplateName(it, paths) }
    return names.ifEmpty { null }?.let { MethodTemplateNames(null, it) }
}
