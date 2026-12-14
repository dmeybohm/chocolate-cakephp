package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.*
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParenthesizedExpression
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpMatchArm
import com.jetbrains.php.lang.psi.elements.PhpMatchExpression
import com.jetbrains.php.lang.psi.elements.SelfAssignmentExpression
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.TernaryExpression
import com.jetbrains.php.lang.psi.elements.Variable

data class ActionName(
    val name: String,
    val pathPrefix: String
) {
    val isAbsolute: Boolean
        get() = pathPrefix.startsWith('/')

    val path: String
        get() = "${pathPrefix}${name}"

    fun getViewFilename(
        templatesDirectory: TemplatesDir,
        settings: Settings,
        convertCase: Boolean
    ): String {
        return pathPrefix + addViewFilenameExtension(
            templatesDirectory,
            name,
            settings,
            convertCase
        )
    }
}

fun addViewFilenameExtension(
    templatesDirectory: TemplatesDir,
    name: String,
    settings: Settings,
    convertCase: Boolean
): String {
    return when (templatesDirectory) {
        is CakeFourTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.php" // cake 4+
        is CakeThreeTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cakeTemplateExtension}"
        is CakeTwoTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cake2TemplateExtension}"
    }

}

/**
 * The template name CakePHP looks up for a name given in code. The part after a plugin prefix
 * is underscored when it has no slash and used as written otherwise. A dotted prefix that names
 * no configured plugin is part of the name.
 */
fun renderedTemplateName(name: String, settings: Settings): String {
    val prefix = settings.pluginPrefixOf(name) ?: return inflectedTemplateName(name)
    return name.substring(0, name.length - prefix.rest.length) + inflectedTemplateName(prefix.rest)
}

/**
 * The template name CakePHP looks up for a name without a plugin prefix: underscored when it
 * has no slash, and as written otherwise.
 */
fun inflectedTemplateName(name: String): String =
    if (name.contains('/')) name else name.camelCaseToUnderscore()

fun actionNameFromPath(path: String): ActionName {
    val filename = path.substringAfterLast('/', path)
    val prefix = if (path.contains('/'))
        path.substring(0, path.lastIndexOf('/') + 1)
    else
        ""
    return ActionName(
        name=filename,
        pathPrefix = prefix
    )
}

fun actionNameFromMethod(method: Method): ActionName {
    return ActionName(
        method.name,
        pathPrefix = ""
    )
}

data class ActionNames(
    val defaultActionName: ActionName,
    val otherActionNames: List<ActionName> = listOf(),
) {
}

/**
 * Build ActionNames from a list of template paths: the first is the default, the rest are "other".
 * Returns null when the list is empty.
 */
fun actionNamesFromTemplateNames(templateNames: List<String>): ActionNames? {
    if (templateNames.isEmpty()) {
        return null
    }
    val actionNames = templateNames.map { actionNameFromPath(it) }
    return ActionNames(
        defaultActionName = actionNames.first(),
        otherActionNames = actionNames.drop(1)
    )
}

/**
 * Collect every literal string a template expression can evaluate to.
 *
 * Handles:
 *   'literal'                               -> ["literal"]
 *   $cond ? 'a' : 'b'                       -> ["a", "b"]   (the condition is never inspected)
 *   $cond ?: 'b'                            -> ["b"]
 *   match ($x) { 1 => 'a', default => 'b' } -> ["a", "b"]  (arm conditions are never inspected)
 *   ('a')                                   -> ["a"]
 *   $var                                    -> the values of every `$var = <expr>` that precedes
 *                                              the use in the same scope (see templateNameLiteralsOfVariable)
 * These nest, so a ternary inside a match arm works too, and a variable may be assigned a
 * ternary of other variables. Anything else yields no values.
 *
 * This mirrors the AST-level rules in ViewFileDataIndexer so the gutter markers and the
 * view file index always agree.
 */
fun templateNamesFromExpression(expression: PsiElement?): List<String> {
    // Several branches or assignments may yield the same name; report it once
    return templateNameLiterals(expression).map { it.name }.distinct()
}

/**
 * A template name, given by the string literal or concatenation that spells it.
 */
data class TemplateNameLiteral(
    /**
     * A string literal, or a concatenation building the name.
     */
    val literal: PsiElement,
    /**
     * Whether the literal was reached through a variable rather than in the expression itself.
     */
    val throughVariable: Boolean,
    /**
     * The name, which for an interpolated literal or a concatenation is one of the names it
     * expands to.
     */
    val name: String,
    /**
     * The literals the parts of an interpolated literal or a concatenation took their values from.
     */
    val holeLiterals: List<PsiElement> = emptyList(),
) {
    constructor(literal: StringLiteralExpression, throughVariable: Boolean) :
        this(literal, throughVariable, literal.contents)
}

/**
 * Every string literal a template expression can evaluate to, by the rules of
 * [templateNamesFromExpression], in source order of the expression and including repeats.
 */
fun templateNameLiterals(expression: PsiElement?): List<TemplateNameLiteral> =
    templateNameLiterals(expression, HashSet(), throughVariable = false)

/**
 * Walk up from a clicked string literal through ternary branches, match arm bodies,
 * parentheses and concatenations to the outermost expression that forms the whole template
 * argument.
 *
 * Returns null when the literal is in a position that is never a template name, such as
 * the condition of a ternary or the condition of a match arm.
 *
 * Shared by TemplateGotoDeclarationHandler and ElementGotoDeclarationHandler so a click on
 * a branch literal navigates the same way for render(), setTemplate() and element().
 */
fun templateArgumentFromLiteral(stringLiteral: StringLiteralExpression): PsiElement? {
    var current: PsiElement = stringLiteral
    while (true) {
        val parent = current.parent ?: return null
        current = when (parent) {
            is TernaryExpression -> {
                if (parent.condition == current) return null
                parent
            }
            is ParenthesizedExpression -> parent
            is PhpMatchArm -> {
                if (parent.bodyExpression != current) return null
                // The arm's parent is the match expression itself
                parent.parent ?: return null
            }
            else -> if (parent.node.isConcatenation()) parent else return current
        }
    }
}

/**
 * The template names a click on [stringLiteral] in the template argument [argument] goes to:
 * those of the branch it spells, or that are built from it.
 */
fun templateNamesOfClickedLiteral(stringLiteral: StringLiteralExpression, argument: PsiElement): List<String> =
    templateNameLiterals(argument)
        .filter { it.literal == stringLiteral || stringLiteral in it.holeLiterals }
        .map { it.name }
        .distinct()

/**
 * Whether [stringLiteral] is an operand of a concatenation within the template argument
 * [argument], rather than a whole branch of it.
 */
fun isInConcatenation(stringLiteral: StringLiteralExpression, argument: PsiElement): Boolean =
    generateSequence(stringLiteral.parent) { it.parent }
        .takeWhile { it != argument.parent }
        .any { it.node.isConcatenation() }

private fun templateNameLiterals(
    expression: PsiElement?,
    visited: MutableSet<AssignmentExpression>,
    throughVariable: Boolean,
): List<TemplateNameLiteral> {
    return when (expression) {
        null -> emptyList()
        is StringLiteralExpression ->
            if (expression.node.isInterpolatedString()) expandedLiterals(expression, visited, throughVariable)
            else listOf(TemplateNameLiteral(expression, throughVariable))
        is Variable -> templateNameLiteralsOfVariable(expression, visited)
        is TernaryExpression ->
            templateNameLiterals(expression.trueVariant, visited, throughVariable) +
                templateNameLiterals(expression.falseVariant, visited, throughVariable)
        is PhpMatchExpression ->
            // getMatchArms() may or may not include the default arm depending on plugin version
            (expression.matchArms + listOfNotNull(expression.defaultMatchArm))
                .distinct()
                .flatMap { templateNameLiterals(it.bodyExpression, visited, throughVariable) }
        is ParenthesizedExpression -> templateNameLiterals(expression.argument, visited, throughVariable)
        else ->
            if (expression.node.isConcatenation()) expandedConcatenation(expression, visited, throughVariable)
            else emptyList()
    }
}

// A name for each combination of the values of the operands of [concatenation]:
private fun expandedConcatenation(
    concatenation: PsiElement,
    visited: MutableSet<AssignmentExpression>,
    throughVariable: Boolean,
): List<TemplateNameLiteral> {
    val operandValues = concatenation.node.concatenationOperands().map { operand ->
        templateNameLiterals(operand.psi, visited, throughVariable)
            .map { it.name to listOf(it.literal) + it.holeLiterals }
    }
    return expandNames(operandValues) { it.first }.map { expanded ->
        TemplateNameLiteral(concatenation, throughVariable, expanded.name, expanded.values.flatMap { it.second })
    }
}

// A name for each combination of the values of the holes of [literal], when each is a plain
// variable with values:
private fun expandedLiterals(
    literal: StringLiteralExpression,
    visited: MutableSet<AssignmentExpression>,
    throughVariable: Boolean,
): List<TemplateNameLiteral> {
    val parts = literal.node.stringParts() ?: return emptyList()
    // Each value is its text and the literals it came from:
    val partValues = parts.map { part ->
        when (part) {
            is StringPart.Text -> listOf(part.text to emptyList())
            is StringPart.Hole -> {
                if (part.variableName == null) {
                    return emptyList()
                }
                val variable = part.node.psi as? Variable ?: return emptyList()
                templateNameLiteralsOfVariable(variable, visited).map { it.name to listOf(it.literal) + it.holeLiterals }
            }
        }
    }
    return expandNames(partValues) { it.first }.map { expanded ->
        TemplateNameLiteral(literal, throughVariable, expanded.name, expanded.values.flatMap { it.second })
    }
}

/**
 * The plain `$name = <expr>` assignments that textually precede a use of `$name` in the same
 * scope (method, function, closure, or file), in source order. `$this` has none.
 */
fun precedingAssignments(variable: Variable): List<AssignmentExpression> {
    val name = variable.name
    if (name == "this") {
        return emptyList()
    }
    val scope: PsiElement = PsiTreeUtil.getParentOfType(variable, Function::class.java)
        ?: variable.containingFile
        ?: return emptyList()
    val useOffset = variable.textRange.startOffset

    return PsiTreeUtil.findChildrenOfType(scope, AssignmentExpression::class.java)
        .filter { assignment ->
            assignment !is SelfAssignmentExpression &&
                (assignment.variable as? Variable)?.name == name &&
                assignment.textRange.startOffset < useOffset &&
                PsiTreeUtil.getParentOfType(assignment, Function::class.java) == (scope as? Function)
        }
        .sortedBy { it.textRange.startOffset }
}

/**
 * Resolve a `$name` use to the template names of every plain `$name = <expr>` assignment
 * that textually precedes the use in the same scope (method, function, closure, or file).
 * All preceding assignments count, so both branches of an if/else are found; a stale
 * earlier value after a sequential reassignment is included too, which is preferred over
 * missing a branch.
 *
 * Not resolved: `$this`, method parameters, properties, `.=` and other compound
 * assignments, or anything assigned in a nested closure. Arrow functions (`fn() => ...`)
 * are treated as their own scope like closures, so a variable assigned in the enclosing
 * method is not resolved inside one even though PHP captures it by value. This is a
 * known simplification.
 *
 * The visited set holds assignments already expanded on the current path and stops
 * cycles such as `$a = $b; $b = $a;` or `$a = $a ?: 'x'`.
 */
private fun templateNameLiteralsOfVariable(
    variable: Variable,
    visited: MutableSet<AssignmentExpression>
): List<TemplateNameLiteral> {
    val result = mutableListOf<TemplateNameLiteral>()
    for (assignment in precedingAssignments(variable)) {
        if (!visited.add(assignment)) {
            continue
        }
        result += templateNameLiterals(assignment.value, visited, throughVariable = true)
        visited.remove(assignment)
    }
    return result
}

/**
 * Represents a ViewBuilder method call (setTemplate or setTemplatePath).
 */
data class ViewBuilderCall(
    val methodName: String,            // "setTemplate" or "setTemplatePath"
    val parameterValues: List<String>, // The template names or paths (several for ternary / match)
    val offset: Int,                   // Text offset where the call starts
    val endOffset: Int                 // Text offset where the call ends, which orders the calls
)

/**
 * The ActionNames produced by one setTemplate() call.
 */
data class ViewBuilderCallActionNames(
    val call: ViewBuilderCall,
    val actionNames: List<ActionName>
)

/**
 * Whether [methodReference] is called on `$this->viewBuilder()`, directly or through other calls
 * chained on it.
 */
fun isCalledOnViewBuilder(methodReference: MethodReference): Boolean {
    var receiver = methodReference.classReference as? MethodReference
    while (receiver != null) {
        if (receiver.name == "viewBuilder") {
            return when (val classRef = receiver.classReference) {
                is Variable -> classRef.name == "this"
                is FieldReference -> (classRef.classReference as? Variable)?.name == "this"
                else -> false
            }
        }
        receiver = receiver.classReference as? MethodReference
    }
    return false
}

/**
 * Find all ViewBuilder calls (setTemplate and setTemplatePath) in a PSI element, in the order
 * they are called. Each call of a chain is returned separately.
 */
fun findViewBuilderCalls(element: PsiElement): List<ViewBuilderCall> {
    return PsiTreeUtil.findChildrenOfType(element, MethodReference::class.java)
        .mapNotNull { methodRef ->
            val methodName = methodRef.name
            if (methodName != "setTemplate" && methodName != "setTemplatePath") {
                return@mapNotNull null
            }
            if (!isCalledOnViewBuilder(methodRef)) {
                return@mapNotNull null
            }
            val parameterValues = templateNamesFromExpression(methodRef.parameterList?.parameters?.getOrNull(0))
            if (parameterValues.isEmpty()) {
                return@mapNotNull null
            }
            ViewBuilderCall(
                methodName = methodName,
                parameterValues = parameterValues,
                offset = methodRef.textRange.startOffset,
                endOffset = methodRef.textRange.endOffset
            )
        }
        // A chained call ends before the call made on it, though both start at the same `$this`:
        .sortedBy { it.endOffset }
}

/**
 * The paths the setTemplatePath() calls in [viewBuilderCalls] can set, those of the last call
 * first, as a later call replaces the path an earlier one set.
 */
fun templatePathsOf(viewBuilderCalls: List<ViewBuilderCall>): List<String> =
    viewBuilderCalls.filter { it.methodName == "setTemplatePath" }
        .asReversed().flatMap { it.parameterValues }.distinct()

/**
 * The paths the view builder can be given in the method that contains [element].
 */
fun templatePathsOfContainingMethod(element: PsiElement): List<String> {
    val method = PsiTreeUtil.getParentOfType(element, Method::class.java) ?: return emptyList()
    return templatePathsOf(findViewBuilderCalls(method))
}

/**
 * The paths the view builder can have been given before [element], in the method that
 * contains it.
 */
fun templatePathsBefore(element: PsiElement): List<String> {
    val method = PsiTreeUtil.getParentOfType(element, Method::class.java) ?: return emptyList()
    return templatePathsBefore(findViewBuilderCalls(method), element.textRange.startOffset)
}

private fun templatePathsBefore(viewBuilderCalls: List<ViewBuilderCall>, offset: Int): List<String> =
    templatePathsOf(viewBuilderCalls.filter { it.offset < offset })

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
 * The template names CakePHP looks up for a name given in code, when the view builder can have
 * any of [paths], or none of them. A name with a plugin prefix is not under the paths. Whether
 * it has one is decided from the name as given, before its case is converted.
 */
fun renderedTemplateNamesUnderPaths(name: String, paths: List<String>, settings: Settings): List<String> {
    val rendered = renderedTemplateName(name, settings)
    return if (settings.pluginPrefixOf(name) != null) listOf(rendered) else templateNamesUnderPaths(rendered, paths)
}

/**
 * Convert a list of ViewBuilder calls into ActionName objects.
 *
 * The names of the last setTemplate() call come first, as a later call replaces the template an
 * earlier one set.
 *
 * @param viewBuilderCalls List of ViewBuilder calls in the order they are called
 * @return List of ActionName objects
 */
fun actionNamesFromViewBuilderCalls(viewBuilderCalls: List<ViewBuilderCall>, settings: Settings): List<ActionName> {
    return actionNamesBySetTemplateCall(viewBuilderCalls, settings).asReversed().flatMap { it.actionNames }
}

/**
 * Like actionNamesFromViewBuilderCalls, but keeps the ActionNames grouped by the
 * setTemplate() call that produced them, so a caller can look up one specific call.
 *
 * The builder renders the last path and template it was given, whichever came first, so every
 * path in the calls is combined with every template name (see templateNamesUnderPaths).
 */
fun actionNamesBySetTemplateCall(viewBuilderCalls: List<ViewBuilderCall>, settings: Settings): List<ViewBuilderCallActionNames> {
    val paths = templatePathsOf(viewBuilderCalls)
    return viewBuilderCalls.filter { it.methodName == "setTemplate" }.map { call ->
        val viewNames = call.parameterValues.flatMap { renderedTemplateNamesUnderPaths(it, paths, settings) }
        ViewBuilderCallActionNames(call, viewNames.map { actionNameFromPath(it) })
    }
}

/**
 * Get all the action names from a PHP method.
 *
 * Collects action names from:
 * - The method name itself (default action), for an action
 * - $this->render('template') calls
 * - $this->viewBuilder()->setTemplate('template') calls (with setTemplatePath() support)
 * - $this->view = 'template' field assignments
 *
 * Only literal string parameters are included (dynamic values like $this->render($var) are filtered out).
 * For a method that is not an action, the first template it names is the default, and the result
 * is null when it names none.
 *
 * @param method The method element to search for action names.
 * @param isAction Whether the method is an action, which renders its own template by default.
 */
fun actionNamesFromControllerMethod(method: Method, isAction: Boolean): ActionNames? {
    // Collect $this->render("some_file") calls:
    val renderCalls = PsiTreeUtil.findChildrenOfAnyType(method, false, MethodReference::class.java)
            as Collection<MethodReference>

    val settings = Settings.getInstance(method.project)
    val viewBuilderCalls = findViewBuilderCalls(method)
    val templatePaths = templatePathsOf(viewBuilderCalls)

    // Collect render() action names. A render() renders at once, so only the paths before it apply:
    val renderActionNames: List<ActionName> = renderCalls.flatMap {
        if (it.name != "render") {
            return@flatMap emptyList()
        }
        val pathsBefore = templatePathsBefore(viewBuilderCalls, it.textRange.startOffset)
        templateNamesFromExpression(it.parameterList?.getParameter(0))
            .flatMap { name -> renderedTemplateNamesUnderPaths(name, pathsBefore, settings) }
            .map { name -> actionNameFromPath(name) }
    }

    // Collect ViewBuilder action names (setTemplate/setTemplatePath)
    val viewBuilderActionNames = actionNamesFromViewBuilderCalls(viewBuilderCalls, settings)

    // The action's own template under each path:
    val defaultUnderPathActionNames = if (!isAction) emptyList() else templatePaths.map {
        actionNameFromPath("/" + joinViewPath(it, method.name.camelCaseToUnderscore()))
    }

    // Collect $this->view = 'template' field assignments (CakePHP 2)
    val fieldAssignments = PsiTreeUtil.findChildrenOfType(method, AssignmentExpression::class.java)
    val fieldAssignmentActionNames: List<ActionName> = fieldAssignments.flatMap { assignment ->
        val fieldRef = assignment.variable as? FieldReference ?: return@flatMap emptyList()
        val variable = fieldRef.classReference as? Variable ?: return@flatMap emptyList()

        // Check it's $this->view
        if (variable.name != "this" || fieldRef.name != "view") {
            return@flatMap emptyList()
        }

        // Get the assigned value(s)
        templateNamesFromExpression(assignment.value).map { name -> actionNameFromPath(renderedTemplateName(name, settings)) }
    }

    // Combine all action names
    val namedActionNames = renderActionNames + viewBuilderActionNames + fieldAssignmentActionNames

    if (!isAction) {
        val first = namedActionNames.firstOrNull() ?: return null
        return ActionNames(defaultActionName = first, otherActionNames = namedActionNames.drop(1))
    }
    return ActionNames(
        defaultActionName = actionNameFromMethod(method),
        otherActionNames = namedActionNames + defaultUnderPathActionNames
    )
}

/**
 * Get an ActionNames from a single render call.
 *
 * If the string param to the render call is not a constant string, or if the name is not render, null is returned.
 *
 * @param methodReference The method reference to search for the action name.
 */
fun actionNamesFromRenderCall(methodReference: MethodReference): ActionNames? {
    if (methodReference.name != "render") {
        return null
    }
    val templateNames = templateNamesFromExpression(methodReference.parameterList?.getParameter(0))
    val templatePaths = templatePathsBefore(methodReference)
    val settings = Settings.getInstance(methodReference.project)
    return actionNamesFromTemplateNames(
        templateNames.flatMap { renderedTemplateNamesUnderPaths(it, templatePaths, settings) }
    )
}

/**
 * Get ActionNames from a single viewBuilder()->setTemplate() call.
 *
 * The paths of every setTemplatePath() call in the containing method apply to it.
 *
 * @param methodReference The MethodReference to the setTemplate call
 * @return ActionNames or null if not a valid setTemplate call
 */
fun actionNamesFromViewBuilderCall(methodReference: MethodReference): ActionNames? {
    if (methodReference.name != "setTemplate") {
        return null
    }

    val containingMethod = PsiTreeUtil.getParentOfType(
        methodReference,
        Method::class.java
    ) ?: return null

    val allViewBuilderCalls = findViewBuilderCalls(containingMethod)

    val currentEndOffset = methodReference.textRange.endOffset
    val matching = actionNamesBySetTemplateCall(allViewBuilderCalls, Settings.getInstance(methodReference.project)).find {
        it.call.methodName == "setTemplate" && it.call.endOffset == currentEndOffset
    } ?: return null

    val actionNames = matching.actionNames
    if (actionNames.isEmpty()) {
        return null
    }
    return ActionNames(
        defaultActionName = actionNames.first(),
        otherActionNames = actionNames.drop(1)
    )
}

/**
 * Get ActionNames from a single $this->view field assignment.
 *
 * Used in CakePHP 2 for specifying view templates:
 *   $this->view = 'template_name';
 *
 * @param assignmentExpression The AssignmentExpression to check
 * @return ActionNames or null if not a valid $this->view assignment
 */
fun actionNamesFromViewAssignment(assignmentExpression: AssignmentExpression): ActionNames? {
    val fieldRef = assignmentExpression.variable as? FieldReference ?: return null
    val variable = fieldRef.classReference as? Variable ?: return null

    // Check it's $this->view
    if (variable.name != "this" || fieldRef.name != "view") {
        return null
    }

    // Get the assigned value(s)
    val templateNames = templateNamesFromExpression(assignmentExpression.value)
    val settings = Settings.getInstance(assignmentExpression.project)
    return actionNamesFromTemplateNames(templateNames.map { renderedTemplateName(it, settings) })
}

fun viewFilenameToActionName(
    viewFilename: String,
    settings: Settings,
    templatesDir: TemplatesDir,
): ActionNames {
    when (templatesDir) {
        is CakeFourTemplatesDir, is CakeThreeTemplatesDir -> {
            val extension = if (templatesDir is CakeThreeTemplatesDir)
                settings.cakeTemplateExtension
            else
                "php"
            val trimmed = viewFilename.removeFromEnd(".${extension}", ignoreCase = true)
            val camelCaseActionName = trimmed.underscoreToCamelCase()
            val actionName = ActionName(camelCaseActionName, "")
            return ActionNames(
                defaultActionName = actionName,
            )
        }
        is CakeTwoTemplatesDir -> {
            val extension = settings.cake2TemplateExtension
            val trimmed = viewFilename.removeFromEnd(".${extension}", ignoreCase = true)
            val actionName = ActionName(trimmed, "")
            return ActionNames(
                defaultActionName = actionName,
            )
        }
    }
}

fun getControllerClassesOfPotentialControllerName(
    project: Project,
    settings: Settings,
    potentialControllerName: String
): Collection<PhpClass> {
    val phpIndex = PhpIndex.getInstance(project)
    val controllerType = controllerTypeFromControllerName(settings, potentialControllerName)
    val controllerClasses = phpIndex.phpClassesFromType(controllerType)
    return controllerClasses
}

fun controllerMethodFromViewFilename(
    controllerClasses: Collection<PhpClass>,
    settings: Settings,
    viewFilename: String,
    templatesDir: TemplatesDir
): Method? {
    val actionNames = viewFilenameToActionName(viewFilename, settings, templatesDir)
    val method = controllerClasses.findFirstMethodWithName(actionNames.defaultActionName.name)
    return method
}

fun findNavigableControllerMethod(
    project: Project,
    settings: Settings,
    templatesDir: TemplatesDir,
    potentialControllerName: String,
    viewFilename: String
): PsiElement? {
    val controllerClasses = getControllerClassesOfPotentialControllerName(project, settings, potentialControllerName)
    val method = controllerMethodFromViewFilename(controllerClasses, settings, viewFilename, templatesDir)

    if (method == null || !method.canNavigate()) {
        return null
    } else {
        return method
    }
}