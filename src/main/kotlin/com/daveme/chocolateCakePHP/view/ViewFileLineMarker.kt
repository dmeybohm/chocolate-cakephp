package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.psi.PsiElement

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
        val kind = ViewCallKind.of(call) ?: return

        val project = element.project
        val settings = Settings.whenIndexed(project)?.takeIf { it.enabled } ?: return
        val file = element.containingFile?.originalFile?.virtualFile ?: return

        val resolutions = viewCallNames(settings, file, kind, call)
            .distinctBy { it.literal.name }
            .map { it.resolution }
        val locations = createLocationsOf(resolutions) ?: return
        val files = resolutions.flatMap { it.files(project) }.distinct()
        result.add(viewFileGutterMarker(element, files, locations))
    }
}
