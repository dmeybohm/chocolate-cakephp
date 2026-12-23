package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.php.StringPart
import com.daveme.chocolateCakePHP.php.findFirstMethodWithName
import com.daveme.chocolateCakePHP.php.isConcatenation
import com.daveme.chocolateCakePHP.php.isInterpolatedString
import com.daveme.chocolateCakePHP.php.joinedParts
import com.daveme.chocolateCakePHP.php.lookupCompleteType
import com.daveme.chocolateCakePHP.php.phpClassesFromType
import com.daveme.chocolateCakePHP.php.removeFromEnd
import com.daveme.chocolateCakePHP.view.TemplateDirStructure
import com.daveme.chocolateCakePHP.view.TemplatePath
import com.daveme.chocolateCakePHP.view.isKnownValue
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.ClassReference
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.GroupStatement
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParenthesizedExpression
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpMatchArm
import com.jetbrains.php.lang.psi.elements.PhpMatchExpression
import com.jetbrains.php.lang.psi.elements.PhpTypedElement
import com.jetbrains.php.lang.psi.elements.SelfAssignmentExpression
import com.jetbrains.php.lang.psi.elements.Statement
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.TernaryExpression
import com.jetbrains.php.lang.psi.elements.Variable
import com.jetbrains.php.lang.psi.resolve.types.PhpType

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
        is CakeFourAndLaterTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.php" // cake 4+
        is CakeThreeTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cakeTemplateExtension}"
        is CakeTwoTemplatesDir ->
            "${name.conditionalCamelCaseToUnderscore(convertCase)}.${settings.cakeTwoTemplateExtension}"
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

data class ActionNames(
    val defaultActionName: ActionName,
    val otherActionNames: List<ActionName> = listOf(),
) {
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
            if (expression.node.isConcatenation()) expandedLiterals(expression, visited, throughVariable)
            else emptyList()
    }
}

// A name for each combination of the values of the parts [joined], an interpolated literal or
// a concatenation, is joined from:
private fun expandedLiterals(
    joined: PsiElement,
    visited: MutableSet<AssignmentExpression>,
    throughVariable: Boolean,
): List<TemplateNameLiteral> {
    val parts = joined.node.joinedParts() ?: return emptyList()
    // Each value is its text and the literals it came from:
    val partValues = parts.map { part ->
        when (part) {
            is StringPart.Text -> listOf(part.text to emptyList())
            is StringPart.Hole ->
                templateNameLiterals(part.node.psi, visited, throughVariable)
                    .map { it.name to listOf(it.literal) + it.holeLiterals }
        }
    }
    return expandNames(partValues) { it.first }.map { expanded ->
        TemplateNameLiteral(joined, throughVariable, expanded.name, expanded.values.flatMap { it.second })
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
 * A setTemplate() call on the view builder.
 */
private data class SetTemplateCall(
    val templateNames: List<String>, // Several for ternary / match
    val endOffset: Int               // Text offset where the call ends, which orders the calls
)

/**
 * A place where code sets the path templates are rendered from.
 */
data class TemplatePathSetter(
    /**
     * The call, or the assigned field.
     */
    val element: PsiElement,
    /**
     * The expression giving the path.
     */
    val value: PsiElement?,
    /**
     * The literal paths [value] can have, or none when no literal is found.
     */
    val paths: List<String>,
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

// In the order they are called:
private fun findSetTemplateCalls(element: PsiElement): List<SetTemplateCall> =
    PsiTreeUtil.findChildrenOfType(element, MethodReference::class.java)
        .filter { it.name == "setTemplate" && isCalledOnViewBuilder(it) }
        .map { SetTemplateCall(templateNamesFromExpression(it.parameterList?.getParameter(0)), it.textRange.endOffset) }
        .filter { it.templateNames.isNotEmpty() }
        // A chained call ends before the call made on it, though both start at the same `$this`:
        .sortedBy { it.endOffset }

/**
 * The view builder methods that set the template path, the second on CakePHP 3 only, where it is a
 * getter without an argument.
 */
val templatePathSetterMethods = setOf("setTemplatePath", "templatePath")

/**
 * The places [method] sets the template path, in the order they run: its calls of
 * [templatePathSetterMethods], and its `$this->viewPath` assignments on the versions that read them.
 */
fun templatePathSettersOf(method: Method): List<TemplatePathSetter> {
    val calls = PsiTreeUtil.findChildrenOfType(method, MethodReference::class.java)
        .filter { it.name in templatePathSetterMethods && it.parameters.isNotEmpty() && isCalledOnViewBuilder(it) }
        .map { it to it.parameterList?.getParameter(0) }
    val assignments = PsiTreeUtil.findChildrenOfType(method, AssignmentExpression::class.java)
        .filter { isFieldOfThis(it.variable, "viewPath") }
        .ifEmpty { null }
        ?.takeIf { readsViewPathProperty(method) }
        .orEmpty()
        // A compound assignment gives only a part of the path:
        .map { it.variable!! to if (it is SelfAssignmentExpression) null else it.value }
    return (calls + assignments)
        .map { (element, value) -> TemplatePathSetter(element, value, templateNamesFromExpression(value)) }
        .sortedBy { it.element.textRange.endOffset }
}

private fun readsViewPathProperty(element: PsiElement): Boolean {
    val file = element.containingFile?.originalFile?.virtualFile ?: return false
    val project = element.project
    return TemplateDirStructure.ofRenderingFile(project, Settings.getInstance(project), file).readsViewPathProperty
}

/**
 * The paths [setters] can set, those of the last one first, as a later one replaces the path an
 * earlier one set.
 */
private fun templatePathsOf(setters: List<TemplatePathSetter>): List<String> =
    setters.asReversed().flatMap { it.paths }.distinct()

/**
 * The template paths that can be set in the method that contains [element].
 */
fun templatePathsOfContainingMethod(element: PsiElement): List<String> {
    val method = PsiTreeUtil.getParentOfType(element, Method::class.java) ?: return emptyList()
    return templatePathsOf(templatePathSettersOf(method))
}

/**
 * The template paths that can have been set before [element], in the method that contains it.
 */
fun templatePathsBefore(element: PsiElement): List<String> {
    val method = PsiTreeUtil.getParentOfType(element, Method::class.java) ?: return emptyList()
    return templatePathsBefore(templatePathSettersOf(method), element.textRange.startOffset)
}

private fun templatePathsBefore(setters: List<TemplatePathSetter>, offset: Int): List<String> =
    templatePathsOf(setters.filter { it.element.textRange.startOffset < offset })

/**
 * A place that sets the template path in the course of a request. [offset] is where it runs in its
 * method, and [isConditional] whether it is in a branch that may not run.
 */
private data class TemplatePathStep(val setter: TemplatePathSetter, val offset: Int, val isConditional: Boolean)

/**
 * The template paths a view can have when [element], in a controller or cell class, renders it, the
 * last one set first. The property, the hooks and the method are read in the order they run. A
 * path set in a branch leaves those before it possible, and one that is always set does not.
 */
fun templatePathCandidatesAt(element: PsiElement): List<TemplatePath> {
    val unreadable = listOf(TemplatePath.Unreadable)
    val phpClass = PsiTreeUtil.getParentOfType(element, PhpClass::class.java, false) ?: return unreadable
    val project = element.project
    val settings = Settings.getInstance(project)
    val file = phpClass.containingFile?.originalFile?.virtualFile ?: return unreadable
    val ownerPath = viewOwnerPathFromFile(project, settings, file) ?: return unreadable
    val kind = actionOwnerKindOf(settings, file) ?: return unreadable
    val readsProperty = readsViewPathProperty(phpClass)
    val hooks = if (readsProperty) listOf("beforeFilter") else listOf("initialize", "beforeFilter")

    val method = PsiTreeUtil.getParentOfType(element, Method::class.java, false)
    val hook = hooks.indexOfFirst { it.equals(method?.name, ignoreCase = true) }
    val isEntryPoint = method == null || hook >= 0 || isActionMethod(method, kind)
    val setsPathElsewhere = phpClass.ownMethods.any { other ->
        other != method && hooks.none { it.equals(other.name, ignoreCase = true) } &&
            !(isEntryPoint && isActionMethod(other, kind)) && allTemplatePathSettersOf(other).isNotEmpty()
    }
    if (setsPathElsewhere || hookPathSteps(phpClass, "beforeRender").isNotEmpty()) {
        return unreadable
    }

    val hooksBefore = if (hook >= 0) hooks.take(hook) else hooks
    val methodSteps = method?.let { if (hook >= 0) pathStepsWithParentCalls(phpClass, it) else pathStepsOf(it) }.orEmpty()
    // A render() renders at once, so only the paths before it apply:
    val rendersAtOnce = (element as? MethodReference)?.name.equals("render", ignoreCase = true)
    val steps = listOfNotNull(declaredViewPath(phpClass, readsProperty)?.let { TemplatePathStep(it, 0, isConditional = false) }) +
        hooksBefore.flatMap { hookPathSteps(phpClass, it) } +
        methodSteps.filter { !rendersAtOnce || it.offset < element.textRange.startOffset }

    val always = steps.indexOfLast { !it.isConditional }
    val paths = steps.drop(maxOf(always, 0)).asReversed().flatMap { pathsSetBy(it.setter) }
    val ownPath = TemplatePath.Known(ownerPath.viewPath.removeSuffix("/"))
    return (if (always >= 0) paths else paths + ownPath).distinct()
}

private fun isInBranch(element: PsiElement): Boolean {
    val statement = PsiTreeUtil.getParentOfType(element, Statement::class.java)
    return (statement?.parent as? GroupStatement)?.parent !is Method
}

private fun pathStepsOf(method: Method): List<TemplatePathStep> =
    allTemplatePathSettersOf(method).map { TemplatePathStep(it, it.element.textRange.startOffset, isInBranch(it.element)) }

private fun pathsSetBy(setter: TemplatePathSetter): List<TemplatePath> =
    if (setter.paths.isEmpty() || !isKnownValue(setter.value))
        listOf(TemplatePath.Unreadable)
    else
        setter.paths.map { TemplatePath.Known(it) }

// The setters templatePathSettersOf() reads, with those it does not, which have no value here:
private fun allTemplatePathSettersOf(method: Method): List<TemplatePathSetter> {
    val read = templatePathSettersOf(method)
    val readElements = read.map { it.element }.toSet()
    val calls = PsiTreeUtil.findChildrenOfType(method, MethodReference::class.java).filter { call ->
        call.parameters.isNotEmpty() && templatePathSetterMethods.any { it.equals(call.name, ignoreCase = true) }
    }
    val fields = PsiTreeUtil.findChildrenOfType(method, FieldReference::class.java).filter {
        isFieldOfThis(it, "viewPath") && (it.parent as? AssignmentExpression)?.variable == it
    }
    val unread = (calls + fields).filter { it !in readElements }.map { TemplatePathSetter(it, null, emptyList()) }
    return (read + unread)
        .filterNot { (it.element as? MethodReference)?.let { call -> isOfAnotherObject(call.classReference) } == true }
        .sortedBy { it.element.textRange.endOffset }
}

/**
 * Whether [receiver] is known to be something other than the view builder of `$this`: the view
 * builder of another object, or an object of another class.
 */
private fun isOfAnotherObject(receiver: PsiElement?, visited: MutableSet<PsiElement> = mutableSetOf()): Boolean {
    if (receiver == null || !visited.add(receiver)) {
        return false
    }
    val builderCall = generateSequence(receiver as? MethodReference) { it.classReference as? MethodReference }
        .firstOrNull { it.name.equals("viewBuilder", ignoreCase = true) }
    if (builderCall != null) {
        return (builderCall.classReference as? Variable)?.name != "this"
    }
    if (receiver is Variable) {
        if (receiver.name == "this") {
            return false
        }
        val values = precedingAssignments(receiver).map { it.value }
        if (values.isNotEmpty() && values.all { isOfAnotherObject(it, visited) }) {
            return true
        }
    }
    val classes = (receiver as? PhpTypedElement)?.type?.lookupCompleteType(receiver.project, null)?.types.orEmpty()
        .filter { it.startsWith("\\") && !PhpType.isPrimitiveType(it) }
    return classes.isNotEmpty() && classes.none { isViewBuilderClass(receiver.project, it) }
}

private fun isViewBuilderClass(project: Project, fqn: String): Boolean {
    val viewBuilder = "\\Cake\\View\\ViewBuilder"
    return fqn.equals(viewBuilder, ignoreCase = true) ||
        PhpIndex.getInstance(project).getClassesByFQN(fqn).any { phpClass ->
            generateSequence(phpClass) { it.superClass }.take(20).any { it.fqn.equals(viewBuilder, ignoreCase = true) }
        }
}

// The property the class or its nearest parent declares, when it says anything of the path:
private fun declaredViewPath(phpClass: PhpClass, readsProperty: Boolean): TemplatePathSetter? {
    val field = projectClassesFrom(phpClass).firstNotNullOfOrNull { it.findOwnFieldByName("viewPath", false) } ?: return null
    val value = field.defaultValue
    return when {
        !readsProperty -> TemplatePathSetter(field, null, emptyList())
        value == null || value.text.equals("null", ignoreCase = true) -> null
        else -> TemplatePathSetter(field, value, templateNamesFromExpression(value))
    }
}

// The steps of the hook [name] of the class, which it can inherit:
private fun hookPathSteps(phpClass: PhpClass?, name: String): List<TemplatePathStep> {
    val (owner, method) = projectClassesFrom(phpClass)
        .firstNotNullOfOrNull { owner -> owner.findOwnMethodByName(name)?.let { owner to it } }
        ?: return emptyList()
    return pathStepsWithParentCalls(owner, method)
}

// The parent's steps run where the method calls it, and only if the call does:
private fun pathStepsWithParentCalls(owner: PhpClass, method: Method): List<TemplatePathStep> {
    val parentCalls = PsiTreeUtil.findChildrenOfType(method, MethodReference::class.java).filter {
        it.name.equals(method.name, ignoreCase = true) &&
            (it.classReference as? ClassReference)?.name.equals("parent", ignoreCase = true)
    }
    val parentSteps = if (parentCalls.isEmpty()) emptyList() else hookPathSteps(owner.superClass, method.name)
    return (pathStepsOf(method) + parentCalls.flatMap { call ->
        val callIsConditional = isInBranch(call)
        parentSteps.map { TemplatePathStep(it.setter, call.textRange.startOffset, it.isConditional || callIsConditional) }
    }).sortedBy { it.offset }
}

// The class and its parents, up to the first outside the project:
private fun projectClassesFrom(phpClass: PhpClass?): Sequence<PhpClass> {
    val project = phpClass?.project ?: return emptySequence()
    val settings = Settings.getInstance(project)
    val fileIndex = ProjectFileIndex.getInstance(project)
    val visited = mutableSetOf<PhpClass>()
    return generateSequence(phpClass) { it.superClass }.takeWhile { cls ->
        visited.add(cls) && cls.containingFile?.originalFile?.virtualFile?.let {
            fileIndex.isInContent(it) || isInConfiguredPlugin(it, settings)
        } == true
    }
}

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

private fun isFieldOfThis(element: PsiElement?, name: String): Boolean {
    val fieldRef = element as? FieldReference ?: return false
    return fieldRef.name == name && (fieldRef.classReference as? Variable)?.name == "this"
}

fun viewFilenameToActionName(
    viewFilename: String,
    settings: Settings,
    templatesDir: TemplatesDir,
): ActionNames {
    when (templatesDir) {
        is CakeFourAndLaterTemplatesDir, is CakeThreeTemplatesDir -> {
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
            val extension = settings.cakeTwoTemplateExtension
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

fun String.conditionalCamelCaseToUnderscore(convert: Boolean): String =
    if (convert)
        this.camelCaseToUnderscore()
    else
        this
