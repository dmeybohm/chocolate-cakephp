package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.openapi.project.DumbService
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext

/**
 * Gutter icons in view files for the `element()` and `render()` calls that name other view
 * files.
 */
class ViewFileLineMarker : RelatedItemLineMarkerProvider() {

    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>
    ) {
        val call = callOfThis(element) ?: return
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

        val resolutions = viewCallNames(project, settings, file, method, call)
            .distinctBy { it.literal.name }
            .map { it.resolution }
        val locations = createLocationsOf(resolutions) ?: return
        val files = resolutions.flatMap { it.files(project) }.distinct()
        result.add(viewFileGutterMarker(element, files, locations))
    }
}
