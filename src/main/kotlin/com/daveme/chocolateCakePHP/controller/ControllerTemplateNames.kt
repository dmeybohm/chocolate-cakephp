package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.AllTemplatePaths
import com.daveme.chocolateCakePHP.cake.TemplateNameLiteral
import com.daveme.chocolateCakePHP.cake.ViewPath
import com.daveme.chocolateCakePHP.cake.allTemplatePathsFromTopSourceDirectory
import com.daveme.chocolateCakePHP.cake.isCalledOnViewBuilder
import com.daveme.chocolateCakePHP.cake.templateNameLiterals
import com.daveme.chocolateCakePHP.cake.templatePathsBefore
import com.daveme.chocolateCakePHP.cake.templatePathsOfContainingMethod
import com.daveme.chocolateCakePHP.cake.topSourceDirectoryFromSourceFile
import com.daveme.chocolateCakePHP.view.ClassTemplateLookup
import com.daveme.chocolateCakePHP.view.RenderMethodPattern
import com.daveme.chocolateCakePHP.view.templateKeysOf
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.AssignmentExpression
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * A template name a controller or cell gives, with the files it reaches and the places it can
 * be created at, the default first.
 */
data class ControllerTemplateName(
    val literal: TemplateNameLiteral,
    val files: List<PsiFile>,
    val createPaths: List<ViewPath>,
)

/**
 * The template names [call] gives in a controller or cell, each looked up on its own: a
 * `$this->render()` call, a `setTemplate()` call on the view builder, or a `$this->view`
 * assignment. A name with a plugin prefix is left out.
 */
fun controllerTemplateNames(project: Project, settings: Settings, call: PsiElement): List<ControllerTemplateName> {
    val file = call.containingFile?.originalFile ?: return emptyList()
    val lookup = ClassTemplateLookup.of(project, settings, file) ?: return emptyList()
    val (expression, paths) = templateExpressionOf(call) ?: return emptyList()
    val context = lookup.context(paths)
    return templateNameLiterals(expression).mapNotNull { literal ->
        val keys = templateKeysOf(literal.name, context, settings) ?: return@mapNotNull null
        val resolutions = keys.mapNotNull { lookup.resolution(it) }.ifEmpty { null } ?: return@mapNotNull null
        // A data view of the name renders in its place:
        val dataViews = keys.flatMap { key -> lookup.dataViewResolutions(key).map { it.second } }
        ControllerTemplateName(
            literal,
            (resolutions + dataViews).flatMap { it.files(project) }.distinct(),
            resolutions.flatMap { it.createPaths }.distinctBy { it.fullPath },
        )
    }
}

/**
 * The template directories a controller or cell in [file] renders from.
 */
fun allTemplatePathsOfSourceFile(project: Project, settings: Settings, file: PsiFile): AllTemplatePaths? {
    val topSourceDirectory = topSourceDirectoryFromSourceFile(settings, file) ?: return null
    return allTemplatePathsFromTopSourceDirectory(project, settings, topSourceDirectory)
}

// The expression giving the names, and the template paths that can be set when it renders:
private fun templateExpressionOf(call: PsiElement): Pair<PsiElement?, List<String>>? =
    when {
        call is MethodReference && RenderMethodPattern.accepts(call, ProcessingContext()) ->
            call.parameters.firstOrNull() to templatePathsBefore(call)
        call is MethodReference && call.name == "setTemplate" && isCalledOnViewBuilder(call) ->
            call.parameters.firstOrNull() to templatePathsOfContainingMethod(call)
        call is AssignmentExpression && isViewFieldOfThis(call.variable) ->
            call.value to emptyList()
        else -> null
    }

private fun isViewFieldOfThis(element: PsiElement?): Boolean {
    val fieldRef = element as? FieldReference ?: return false
    return fieldRef.name == "view" && (fieldRef.classReference as? Variable)?.name == "this"
}
