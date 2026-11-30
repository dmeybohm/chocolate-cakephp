package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.AllViewPaths
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.controller.viewFileGutterMarker
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * Gutter icons in view files for the `element()` and `render()` calls that name other view files.
 */
class ViewFileLineMarker : RelatedItemLineMarkerProvider() {

    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>
    ) {
        // The marker sits on the `$this` of the call, as the controller markers do:
        if (element.firstChild != null) {
            return
        }
        val variable = element.parent as? Variable ?: return
        if (variable.name != "this") {
            return
        }
        val call = variable.parent as? MethodReference ?: return
        val context = ProcessingContext()
        val method = when {
            ElementMethodPattern.accepts(call, context) -> "element"
            RenderMethodPattern.accepts(call, context) -> "render"
            else -> return
        }

        val project = element.project
        if (DumbService.getInstance(project).isDumb) {
            return
        }
        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            return
        }
        val file = element.containingFile?.originalFile?.virtualFile ?: return

        val resolutions = templateNamesFromExpression(call.parameters.firstOrNull())
            .mapNotNull { viewCallResolution(project, settings, file, method, it) }
        val allViewPaths = allViewPathsOf(resolutions) ?: return
        val files = resolutions.flatMap { it.files(project) }.distinct()
        result.add(viewFileGutterMarker(element, files, allViewPaths))
    }

    // Every place each name can be created at, spelled out in full when one name has several:
    private fun allViewPathsOf(resolutions: List<ViewCallResolution>): AllViewPaths? {
        val paths = resolutions.flatMap { resolution ->
            val paths = resolution.createPaths
            if (paths.size > 1) paths.map { it.copy(label = it.fullPath) } else paths
        }
        if (paths.isEmpty()) {
            return null
        }
        return AllViewPaths(
            defaultViewPaths = listOf(paths.first()),
            otherViewPaths = paths.drop(1),
            dataViewPaths = emptyList(),
        )
    }
}
