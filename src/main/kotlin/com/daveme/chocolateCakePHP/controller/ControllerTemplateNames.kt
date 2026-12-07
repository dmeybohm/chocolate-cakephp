package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.AllTemplatePaths
import com.daveme.chocolateCakePHP.cake.TemplateNameLiteral
import com.daveme.chocolateCakePHP.cake.ViewPath
import com.daveme.chocolateCakePHP.cake.actionNamesFromTemplateNames
import com.daveme.chocolateCakePHP.cake.allTemplatePathsFromTopSourceDirectory
import com.daveme.chocolateCakePHP.cake.allViewPathsFromController
import com.daveme.chocolateCakePHP.cake.isCalledOnViewBuilder
import com.daveme.chocolateCakePHP.cake.renderedTemplateName
import com.daveme.chocolateCakePHP.cake.renderedTemplateNamesUnderPaths
import com.daveme.chocolateCakePHP.cake.templateNameLiterals
import com.daveme.chocolateCakePHP.cake.templatePathsBefore
import com.daveme.chocolateCakePHP.cake.templatePathsOfContainingMethod
import com.daveme.chocolateCakePHP.cake.topSourceDirectoryFromSourceFile
import com.daveme.chocolateCakePHP.cake.viewFilesFromAllViewPaths
import com.daveme.chocolateCakePHP.cake.viewOwnerPathFromFile
import com.daveme.chocolateCakePHP.pluginPrefixOf
import com.daveme.chocolateCakePHP.view.RenderMethodPattern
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
    val virtualFile = file.virtualFile ?: return emptyList()
    val ownerPath = viewOwnerPathFromFile(project, settings, virtualFile) ?: return emptyList()
    val (expression, renderedNames) = templateExpressionOf(call, settings) ?: return emptyList()
    val allTemplatePaths = allTemplatePathsOfSourceFile(project, settings, file) ?: return emptyList()
    return templateNameLiterals(expression).mapNotNull { literal ->
        if (settings.pluginPrefixOf(literal.name) != null) {
            return@mapNotNull null
        }
        val actionNames = actionNamesFromTemplateNames(renderedNames(literal.name)) ?: return@mapNotNull null
        val allViewPaths = allViewPathsFromController(
            ownerPath, allTemplatePaths, settings, actionNames, convertDefaultCase = false
        )
        val files = viewFilesFromAllViewPaths(project, allTemplatePaths, allViewPaths)
        // An absolute name keeps its slash in the path under the templates directory:
        val createPaths = (listOf(allViewPaths.defaultViewPath) + allViewPaths.otherViewPaths.distinctBy { it.label })
            .map { it.copy(relativePath = it.relativePath.removePrefix("/")) }
        ControllerTemplateName(literal, files.toList(), createPaths.distinctBy { it.fullPath })
    }
}

/**
 * The template directories a controller or cell in [file] renders from.
 */
fun allTemplatePathsOfSourceFile(project: Project, settings: Settings, file: PsiFile): AllTemplatePaths? {
    val topSourceDirectory = topSourceDirectoryFromSourceFile(settings, file) ?: return null
    return allTemplatePathsFromTopSourceDirectory(project, settings, topSourceDirectory)
}

// The expression giving the names, and the template names CakePHP looks up for each:
private fun templateExpressionOf(call: PsiElement, settings: Settings): Pair<PsiElement?, (String) -> List<String>>? =
    when {
        call is MethodReference && RenderMethodPattern.accepts(call, ProcessingContext()) -> {
            val paths = templatePathsBefore(call)
            call.parameters.firstOrNull() to { name -> renderedTemplateNamesUnderPaths(name, paths, settings) }
        }
        call is MethodReference && call.name == "setTemplate" && isCalledOnViewBuilder(call) -> {
            val paths = templatePathsOfContainingMethod(call)
            call.parameters.firstOrNull() to { name -> renderedTemplateNamesUnderPaths(name, paths, settings) }
        }
        call is AssignmentExpression && isViewFieldOfThis(call.variable) ->
            call.value to { name -> listOf(renderedTemplateName(name, settings)) }
        else -> null
    }

private fun isViewFieldOfThis(element: PsiElement?): Boolean {
    val fieldRef = element as? FieldReference ?: return false
    return fieldRef.name == "view" && (fieldRef.classReference as? Variable)?.name == "this"
}
