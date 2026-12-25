package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.cake.TemplatePath
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.actionOwnerPathFromFile
import com.daveme.chocolateCakePHP.cake.isActionMethod
import com.daveme.chocolateCakePHP.cake.isInConfiguredPlugin
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.cake.templatePathSetterMethods
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.daveme.chocolateCakePHP.core.precedingAssignments
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.ClassReference
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.GroupStatement
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpTypedElement
import com.jetbrains.php.lang.psi.elements.SelfAssignmentExpression
import com.jetbrains.php.lang.psi.elements.Statement
import com.jetbrains.php.lang.psi.elements.Variable
import com.jetbrains.php.lang.psi.resolve.types.PhpType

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
        .mapNotNull { assignment ->
            assignment.variable?.let { it to if (assignment is SelfAssignmentExpression) null else assignment.value }
        }
    return (calls + assignments)
        .map { (element, value) -> TemplatePathSetter(element, value, templateNamesFromExpression(value)) }
        .sortedBy { it.element.textRange.endOffset }
}

private fun readsViewPathProperty(element: PsiElement): Boolean {
    val file = element.containingFile?.originalFile?.virtualFile ?: return false
    val project = element.project
    return ViewConventions.ofRenderingFile(Settings.getInstance(project), file).readsViewPathProperty
}

/**
 * The paths [setters] can set, those of the last one first, as a later one replaces the path an
 * earlier one set.
 */
internal fun templatePathsOf(setters: List<TemplatePathSetter>): List<String> =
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

internal fun templatePathsBefore(setters: List<TemplatePathSetter>, offset: Int): List<String> =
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
    val ownerPath = actionOwnerPathFromFile(settings, file) ?: return unreadable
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
    val methodSteps = method
        ?.let { if (hook >= 0) pathStepsWithParentCalls(phpClass, it) else pathStepsOf(it) }
        .orEmpty()
    // A render() renders at once, so only the paths before it apply:
    val rendersAtOnce = (element as? MethodReference)?.name.equals(ViewCallKind.RENDER.methodName, ignoreCase = true)
    val declaredStep = declaredViewPath(phpClass, readsProperty)
        ?.let { TemplatePathStep(it, 0, isConditional = false) }
    val steps = listOfNotNull(declaredStep) +
        hooksBefore.flatMap { hookPathSteps(phpClass, it) } +
        methodSteps.filter { !rendersAtOnce || it.offset < element.textRange.startOffset }

    val always = steps.indexOfLast { !it.isConditional }
    val paths = steps.drop(maxOf(always, 0)).asReversed().flatMap { pathsSetBy(it.setter) }
    val ownPath = TemplatePath.Known(ownerPath.defaultTemplatePath.removeSuffix("/"))
    return (if (always >= 0) paths else paths + ownPath).distinct()
}

private fun isInBranch(element: PsiElement): Boolean {
    val statement = PsiTreeUtil.getParentOfType(element, Statement::class.java)
    return (statement?.parent as? GroupStatement)?.parent !is Method
}

private fun pathStepsOf(method: Method): List<TemplatePathStep> =
    allTemplatePathSettersOf(method).map {
        TemplatePathStep(it, it.element.textRange.startOffset, isInBranch(it.element))
    }

private fun pathsSetBy(setter: TemplatePathSetter): List<TemplatePath> =
    if (setter.paths.isEmpty() || !isKnownValue(setter.value)) {
        listOf(TemplatePath.Unreadable)
    } else {
        setter.paths.map { TemplatePath.Known(it) }
    }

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
    val field = projectClassesFrom(phpClass).firstNotNullOfOrNull { it.findOwnFieldByName("viewPath", false) }
        ?: return null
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
        parentSteps.map {
            TemplatePathStep(it.setter, call.textRange.startOffset, it.isConditional || callIsConditional)
        }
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

internal fun isFieldOfThis(element: PsiElement?, name: String): Boolean {
    val fieldRef = element as? FieldReference ?: return false
    return fieldRef.name == name && (fieldRef.classReference as? Variable)?.name == "this"
}
