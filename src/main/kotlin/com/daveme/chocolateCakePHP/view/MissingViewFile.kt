package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.TemplateNameLiteral
import com.daveme.chocolateCakePHP.cake.ViewPath
import com.daveme.chocolateCakePHP.cake.isCalledOnViewBuilder
import com.daveme.chocolateCakePHP.cake.templateArgumentFromLiteral
import com.daveme.chocolateCakePHP.controller.CreateViewFileAction
import com.daveme.chocolateCakePHP.controller.controllerTemplateNames
import com.daveme.chocolateCakePHP.pluginPrefixOf
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.psi.PsiElement
import com.intellij.psi.impl.source.tree.LeafElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.ArrayCreationExpression
import com.jetbrains.php.lang.psi.elements.ArrayHashElement
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.ConstantReference
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.ParameterList
import com.jetbrains.php.lang.psi.elements.ParenthesizedExpression
import com.jetbrains.php.lang.psi.elements.PhpMatchExpression
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.TernaryExpression
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * A view file a call names that no file exists for, with the places it can be created at, the
 * default first.
 */
class MissingViewFile(val literal: StringLiteralExpression, val createPaths: List<ViewPath>) {

    /**
     * The path of the default place, under its templates directory.
     */
    val label: String get() = createPaths.first().pathWithoutTemplate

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
            val names = if (viewFileOf(project, settings, file) != null) {
                val method = viewMethodOf(call) ?: return emptyList()
                if (method == "element" && elementOptionsAreUnread(call as MethodReference)) {
                    return emptyList()
                }
                viewCallNames(project, settings, file, method, call as MethodReference)
                    .filter { isReported(it.literal, settings) }
                    .filter { it.resolution.files(project).isEmpty() }
                    .map { it.literal to it.resolution.createPaths }
            } else {
                if (rendersFromUnreadPaths(call)) {
                    return emptyList()
                }
                controllerTemplateNames(project, settings, call)
                    .filter { isReported(it.literal, settings) && it.files.isEmpty() }
                    .map { it.literal to it.createPaths }
            }
            return names.filter { (_, createPaths) -> createPaths.isNotEmpty() }
                .map { (literal, createPaths) -> MissingViewFile(literal.literal, createPaths) }
        }

        /**
         * The missing view file [literal] names, when it spells a name of such a call.
         */
        fun of(literal: StringLiteralExpression): MissingViewFile? {
            val argument = templateArgumentFromLiteral(literal) ?: return null
            val call = when (val parent = argument.parent) {
                is ParameterList ->
                    (parent.parent as? MethodReference)?.takeIf { parent.parameters.firstOrNull() == argument }
                is AssignmentExpression -> parent.takeIf { it.value == argument }
                else -> null
            } ?: return null
            return allOf(call).find { it.literal == literal }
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

        // A name reached through a variable may never be rendered, an interpolated one is not
        // known, and a dotted prefix that names no configured plugin may name one the settings
        // do not list:
        private fun isReported(literal: TemplateNameLiteral, settings: Settings): Boolean {
            if (literal.throughVariable || isInterpolated(literal.literal)) {
                return false
            }
            val name = literal.name
            val dot = name.indexOf('.')
            val hasDottedPrefix = dot >= 0 && (name.indexOf('/') < 0 || dot < name.indexOf('/'))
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
                if (key == null || isInterpolated(key)) {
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

        private fun isInterpolated(literal: StringLiteralExpression): Boolean =
            literal.node.getChildren(null).any { it !is LeafElement }

        // Whether [expression] is built of plain string literals alone, as a template path the
        // lookup reads must be:
        private fun isOnlyLiterals(expression: PsiElement?): Boolean = when (expression) {
            is StringLiteralExpression -> !isInterpolated(expression)
            is TernaryExpression -> !expression.isShort &&
                isOnlyLiterals(expression.trueVariant) && isOnlyLiterals(expression.falseVariant)
            is PhpMatchExpression -> (expression.matchArms + listOfNotNull(expression.defaultMatchArm))
                .all { isOnlyLiterals(it.bodyExpression) }
            is ParenthesizedExpression -> isOnlyLiterals(expression.argument)
            else -> false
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
            PsiTreeUtil.findChildrenOfType(method, MethodReference::class.java).any {
                it.name == "setTemplatePath" && isCalledOnViewBuilder(it) && !isOnlyLiterals(it.parameters.firstOrNull())
            }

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
            return builderCalls || PsiTreeUtil.findChildrenOfType(phpClass, FieldReference::class.java).any {
                it.name in VIEW_FIELDS && (it.classReference as? Variable)?.name == "this" &&
                    (it.parent as? AssignmentExpression)?.variable == it
            }
        }

        private const val MAX_SUPERCLASSES = 20

        // Read from the method that renders, and so only unread elsewhere:
        private val TEMPLATE_PATH_SETTERS = setOf("setTemplatePath")

        private val VIEW_BUILDER_SETTERS =
            setOf("templatePath", "setPlugin", "plugin", "setTheme", "theme", "setClassName", "className")

        // The CakePHP 2 controller fields that move its templates:
        private val VIEW_FIELDS = setOf("viewPath", "plugin")
    }
}
