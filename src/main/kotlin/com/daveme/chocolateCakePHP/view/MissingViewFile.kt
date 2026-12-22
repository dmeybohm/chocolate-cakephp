package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.TemplateNameLiteral
import com.daveme.chocolateCakePHP.cake.ViewPath
import com.daveme.chocolateCakePHP.cake.isCalledOnViewBuilder
import com.daveme.chocolateCakePHP.cake.templatePathSettersOf
import com.daveme.chocolateCakePHP.controller.CreateViewFileAction
import com.daveme.chocolateCakePHP.controller.controllerTemplateNames
import com.daveme.chocolateCakePHP.isConcatenation
import com.daveme.chocolateCakePHP.isInterpolatedString
import com.daveme.chocolateCakePHP.pluginPrefixOf
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ArrayHashElement
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.ConstantReference
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Function
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.ParenthesizedExpression
import com.jetbrains.php.lang.psi.elements.PhpMatchArm
import com.jetbrains.php.lang.psi.elements.PhpMatchExpression
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.TernaryExpression
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * A view file a call names that no file exists for, with the places it can be created at, the
 * default first.
 */
class MissingViewFile(val literal: PsiElement, val createPaths: List<ViewPath>) {

    /**
     * The path of the default place, under its templates directory.
     */
    val label: String get() = createPaths.first().pathWithoutTemplate

    /**
     * The project-relative path of the default place, which tells apart the files one literal
     * names through calls of different kinds.
     */
    val path: String get() = createPaths.first().fullPath

    /**
     * An action creating the file at each place.
     */
    fun createActions(): List<CreateViewFileAction> =
        createPaths.map { CreateViewFileAction(destinationPath = it.fullPath, title = "Create ${it.fullPath}") }

    companion object {

        /**
         * The missing view files [call] names: an `element()` or `render()` call in a view file,
         * or, in a controller or cell, a `render()` call, a `setTemplate()` call on the view
         * builder or a `$this->view` assignment.
         */
        fun allOf(call: PsiElement): List<MissingViewFile> {
            val project = call.project
            val settings = Settings.getInstance(project)
            if (!settings.enabled) {
                return emptyList()
            }
            val file = call.containingFile?.originalFile?.virtualFile ?: return emptyList()
            val known = knownVariableLiterals(templateArgumentOf(call))
            val isReported = { literal: TemplateNameLiteral -> isReported(literal, known, settings) }
            val names = if (viewFileOf(project, settings, file) != null) {
                val method = viewMethodOf(call) ?: return emptyList()
                if (method == "element" && elementOptionsAreUnread(call as MethodReference)) {
                    return emptyList()
                }
                viewCallNames(project, settings, file, method, call as MethodReference)
                    .filter { isReported(it.literal) }
                    .filter { it.resolution.files(project).isEmpty() }
                    .map { it.literal to it.resolution.createPaths }
            } else {
                if (rendersFromUnreadPaths(call)) {
                    return emptyList()
                }
                controllerTemplateNames(project, settings, call)
                    .filter { isReported(it.literal) && it.files.isEmpty() }
                    .map { it.literal to it.createPaths }
            }
            return names.filter { (_, createPaths) -> createPaths.isNotEmpty() }
                .map { (literal, createPaths) -> MissingViewFile(literal.literal, createPaths) }
        }

        /**
         * The missing view file [literal] names, when it spells or builds a name of such a call,
         * in the call itself or in an assignment to a variable the call uses. When it names
         * several, [path] picks the one whose default place it is, and otherwise the first is given.
         */
        fun of(literal: PsiElement, path: String? = null): MissingViewFile? =
            callsOf(literal).asSequence()
                .flatMap { call -> allOf(call) }
                .find { it.literal == literal && (path == null || it.path == path) }

        // The calls whose template argument the value of [element] can be:
        private fun callsOf(element: PsiElement, depth: Int = 0): List<PsiElement> {
            if (depth > MAX_ASSIGNMENT_CHAIN) {
                return emptyList()
            }
            val argument = argumentAround(element) ?: return emptyList()
            return when (val parent = argument.parent) {
                is ParameterList -> listOfNotNull(
                    (parent.parent as? MethodReference)?.takeIf { parent.parameters.firstOrNull() == argument }
                )
                is AssignmentExpression -> when {
                    parent.value != argument -> emptyList()
                    parent.variable is Variable -> usesAfter(parent.variable as Variable).flatMap { callsOf(it, depth + 1) }
                    else -> listOf(parent)
                }
                else -> emptyList()
            }
        }

        // The outermost expression [element] is a value of, through ternary branches, match arm
        // bodies and parentheses:
        private fun argumentAround(element: PsiElement): PsiElement? {
            var current = element
            while (true) {
                val parent = current.parent ?: return null
                current = when (parent) {
                    is TernaryExpression -> if (parent.condition == current) return null else parent
                    is ParenthesizedExpression -> parent
                    is PhpMatchArm -> if (parent.bodyExpression != current) return null else parent.parent ?: return null
                    else -> return current
                }
            }
        }

        private fun usesAfter(variable: Variable): List<Variable> {
            val function = PsiTreeUtil.getParentOfType(variable, Function::class.java)
            val scope: PsiElement = function ?: variable.containingFile ?: return emptyList()
            return PsiTreeUtil.findChildrenOfType(scope, Variable::class.java).filter {
                it.name == variable.name && it.textRange.startOffset > variable.textRange.startOffset &&
                    PsiTreeUtil.getParentOfType(it, Function::class.java) == function
            }
        }

        private fun templateArgumentOf(call: PsiElement): PsiElement? = when (call) {
            is MethodReference -> call.parameters.firstOrNull()
            is AssignmentExpression -> call.value
            else -> null
        }

        // The literals reached through the variables in [argument] whose values are known, and
        // those an interpolated literal or a concatenation in it is built from:
        private fun knownVariableLiterals(argument: PsiElement?): Set<PsiElement> = when (argument) {
            is Variable -> knownLiterals(argument).orEmpty().toSet()
            is StringLiteralExpression ->
                if (argument.node.isInterpolatedString()) knownLiterals(argument).orEmpty().toSet() else emptySet()
            is TernaryExpression ->
                knownVariableLiterals(argument.trueVariant) + knownVariableLiterals(argument.falseVariant)
            is PhpMatchExpression -> (argument.matchArms + listOfNotNull(argument.defaultMatchArm))
                .flatMap { knownVariableLiterals(it.bodyExpression) }.toSet()
            is ParenthesizedExpression -> knownVariableLiterals(argument.argument)
            else ->
                if (argument?.node?.isConcatenation() == true) knownLiterals(argument).orEmpty().toSet()
                else emptySet()
        }

        private fun viewMethodOf(call: PsiElement): String? {
            val reference = call as? MethodReference ?: return null
            val context = ProcessingContext()
            return when {
                ElementMethodPattern.accepts(reference, context) -> "element"
                RenderMethodPattern.accepts(reference, context) -> "render"
                else -> null
            }
        }

        // A name reached through a variable whose value is not known, or built from one, may never
        // be rendered, and a dotted prefix that names no configured plugin may name one the
        // settings do not list:
        private fun isReported(
            literal: TemplateNameLiteral,
            knownVariableLiterals: Set<PsiElement>,
            settings: Settings,
        ): Boolean {
            if (literal.throughVariable && literal.literal !in knownVariableLiterals) {
                return false
            }
            if (literal.holeLiterals.any { it !in knownVariableLiterals }) {
                return false
            }
            val name = literal.name
            val firstPart = name.substringBefore('/')
            val hasDottedPrefix = firstPart.contains('.') && firstPart != "." && firstPart != ".."
            return !hasDottedPrefix || settings.pluginPrefixOf(name) != null
        }

        // An element may be missing when ignoreMissing is set, and the plugin option changes where
        // it is looked for:
        private fun elementOptionsAreUnread(call: MethodReference): Boolean {
            val options = call.parameters.getOrNull(2) ?: return false
            val array = options as? ArrayCreationExpression ?: return true
            return array.children.any { element ->
                if (element !is ArrayHashElement) {
                    return@any element.text.startsWith("...")
                }
                val key = element.key as? StringLiteralExpression
                if (key == null || key.node.isInterpolatedString()) {
                    // A numeric key names no option:
                    return@any element.key?.text?.all { it.isDigit() } != true
                }
                when (key.contents) {
                    "plugin" -> true
                    "ignoreMissing" -> !(element.value as? ConstantReference)?.name.equals("false", ignoreCase = true)
                    else -> false
                }
            }
        }

        // A class whose templates are somewhere the lookup cannot say: one that its subclasses
        // render for, or whose view builder or template path is set where the lookup does not read it.
        private fun rendersFromUnreadPaths(call: PsiElement): Boolean {
            val phpClass = PsiTreeUtil.getParentOfType(call, PhpClass::class.java) ?: return false
            val method = PsiTreeUtil.getParentOfType(call, Method::class.java)
            if (phpClass.isAbstract || PhpIndex.getInstance(call.project).getDirectSubclasses(phpClass.fqn).isNotEmpty()) {
                return true
            }
            if (method != null && hasUnreadTemplatePath(method)) {
                return true
            }
            val fileIndex = ProjectFileIndex.getInstance(call.project)
            return generateSequence(phpClass) { it.superClass }
                .takeWhile { cls -> cls.containingFile?.virtualFile?.let { fileIndex.isInContent(it) } == true }
                .take(MAX_SUPERCLASSES)
                .any { cls -> setsViewOutsideOf(cls, method) }
        }

        private fun hasUnreadTemplatePath(method: Method): Boolean =
            templatePathSettersOf(method).any { !isKnownValue(it.value) }

        private fun setsViewOutsideOf(phpClass: PhpClass, method: Method?): Boolean {
            if (VIEW_FIELDS.any { phpClass.findOwnFieldByName(it, false) != null }) {
                return true
            }
            val builderCalls = PsiTreeUtil.findChildrenOfType(phpClass, MethodReference::class.java).any { reference ->
                val name = reference.name ?: return@any false
                isCalledOnViewBuilder(reference) && reference.parameters.isNotEmpty() && (
                    name in VIEW_BUILDER_SETTERS ||
                        (name in TEMPLATE_PATH_SETTERS && PsiTreeUtil.getParentOfType(reference, Method::class.java) != method)
                    )
            }
            // The `viewPath` assignments of the method are among these on the versions that read them:
            val readSetters = method?.let { templatePathSettersOf(it) }.orEmpty().map { it.element }
            return builderCalls || PsiTreeUtil.findChildrenOfType(phpClass, FieldReference::class.java).any {
                it.name in VIEW_FIELDS && (it.classReference as? Variable)?.name == "this" &&
                    (it.parent as? AssignmentExpression)?.variable == it && it !in readSetters
            }
        }

        private const val MAX_SUPERCLASSES = 20

        private const val MAX_ASSIGNMENT_CHAIN = 10

        // Read from the method that renders, and so only unread elsewhere:
        private val TEMPLATE_PATH_SETTERS = setOf("setTemplatePath")

        private val VIEW_BUILDER_SETTERS =
            setOf("templatePath", "setPlugin", "plugin", "setTheme", "theme", "setClassName", "className")

        // The CakePHP 2 controller fields that move its templates:
        private val VIEW_FIELDS = setOf("viewPath", "plugin")
    }
}
