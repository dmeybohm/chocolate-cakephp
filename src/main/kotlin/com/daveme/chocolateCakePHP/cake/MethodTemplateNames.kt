package com.daveme.chocolateCakePHP.cake

import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * The templates a template name with no plugin prefix can name when the view builder can have
 * any of [paths], or none of them: the name under each path, then the name itself. An absolute
 * name is kept as it is.
 */
fun templateNamesUnderPaths(name: String, paths: List<String>): List<String> =
    if (paths.isEmpty() || name.startsWith('/'))
        listOf(name)
    else
        paths.map { "/" + joinViewPath(it, name) } + name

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
 * The template names of each of [calls], the last call first, as a later call replaces the
 * template an earlier one set.
 *
 * The builder renders the last path and template it was given, whichever came first, so every
 * one of [paths] applies to every template name.
 */
private fun setTemplateNames(calls: List<SetTemplateCall>, paths: List<String>): List<Pair<SetTemplateCall, List<GivenTemplateName>>> =
    calls.asReversed().map { call -> call to call.templateNames.map { GivenTemplateName(it, paths) } }

/**
 * The template names a controller or cell method gives, from:
 * - The method name itself, for an action
 * - $this->render('template') calls
 * - $this->viewBuilder()->setTemplate('template') calls
 * - $this->view = 'template' field assignments
 *
 * Only literal string parameters are included (dynamic values like $this->render($var) are filtered out).
 * The result is null for a method that is not an action and names no template.
 *
 * @param method The method element to search for template names.
 * @param isAction Whether the method is an action, which renders its own template by default.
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
    val viewBuilderNames = setTemplateNames(findSetTemplateCalls(method), templatePaths).flatMap { it.second }

    // $this->view = 'template' field assignments (CakePHP 2)
    val fieldAssignmentNames = PsiTreeUtil.findChildrenOfType(method, AssignmentExpression::class.java).flatMap { assignment ->
        if (isFieldOfThis(assignment.variable, "view"))
            templateNamesFromExpression(assignment.value).map { GivenTemplateName(it, templatePaths) }
        else
            emptyList()
    }

    val names = renderNames + viewBuilderNames + fieldAssignmentNames
    if (!isAction && names.isEmpty()) {
        return null
    }
    val actionName = if (isAction) GivenTemplateName(method.name, templatePaths) else null
    return MethodTemplateNames(actionName, names)
}

/**
 * The template names a single render call gives, or null when it is not a render call or gives
 * no literal name.
 *
 * @param methodReference The method reference to search for the template names.
 */
fun actionNamesFromRenderCall(methodReference: MethodReference): MethodTemplateNames? {
    if (methodReference.name != "render") {
        return null
    }
    val templatePaths = templatePathsBefore(methodReference)
    val names = templateNamesFromExpression(methodReference.parameterList?.getParameter(0))
        .map { GivenTemplateName(it, templatePaths) }
    return names.ifEmpty { null }?.let { MethodTemplateNames(null, it) }
}

/**
 * The template names a single viewBuilder()->setTemplate() call gives, with every
 * template path set in the containing method.
 *
 * @param methodReference The MethodReference to the setTemplate call
 * @return The names, or null if not a valid setTemplate call
 */
fun actionNamesFromViewBuilderCall(methodReference: MethodReference): MethodTemplateNames? {
    if (methodReference.name != "setTemplate") {
        return null
    }
    val containingMethod = PsiTreeUtil.getParentOfType(methodReference, Method::class.java) ?: return null
    val currentEndOffset = methodReference.textRange.endOffset
    val names = setTemplateNames(findSetTemplateCalls(containingMethod), templatePathsOfContainingMethod(methodReference))
        .find { (call, _) -> call.endOffset == currentEndOffset }
        ?.second
        ?: return null
    return names.ifEmpty { null }?.let { MethodTemplateNames(null, it) }
}

/**
 * The template names a single `$this->view` assignment gives, as in CakePHP 2, with every
 * template path set in the containing method:
 *   $this->view = 'template_name';
 *
 * @param assignmentExpression The AssignmentExpression to check
 * @return The names, or null if not a valid $this->view assignment
 */
fun actionNamesFromViewAssignment(assignmentExpression: AssignmentExpression): MethodTemplateNames? {
    if (!isFieldOfThis(assignmentExpression.variable, "view")) {
        return null
    }
    val templatePaths = templatePathsOfContainingMethod(assignmentExpression)
    val names = templateNamesFromExpression(assignmentExpression.value).map { GivenTemplateName(it, templatePaths) }
    return names.ifEmpty { null }?.let { MethodTemplateNames(null, it) }
}
