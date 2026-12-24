package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.core.CakeIcons
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.codeInsight.navigation.impl.PsiTargetPresentationRenderer
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

/**
 * The method call that the leaf [element] is the `$this` of, where the gutter marker of the call
 * sits, or null when it is not one.
 */
fun callOfThis(element: PsiElement): MethodReference? {
    if (element.firstChild != null) {
        return null
    }
    val variable = element.parent as? Variable ?: return null
    if (variable.name != "this") {
        return null
    }
    return variable.parent as? MethodReference
}

/**
 * A gutter marker on [element] for code that names view files: the cake icon navigating to
 * [files] when there are any, or a plus offering to create one of [locations] when there are
 * none. [createActions] are offered ahead of the view files to create, and [onViewFileCreated]
 * runs after one of them is created.
 */
fun viewFileGutterMarker(
    element: PsiElement,
    files: List<PsiFile>,
    locations: ViewFileLocations,
    useAltLabel: Boolean = false,
    createActions: List<AnAction> = emptyList(),
    onViewFileCreated: ViewFileCreatedHandler? = null,
): RelatedItemLineMarkerInfo<PsiElement> =
    if (files.isEmpty()) {
        NavigationGutterIconBuilder
            .create(AllIcons.Actions.AddFile)
            .setTargets(files)
            .setTooltipText("Click to create view file")
            .setTargetRenderer { PsiTargetPresentationRenderer<PsiElement>() }
            .createLineMarkerInfo(
                element,
                NavigateToViewPopupHandler(locations, files, useAltLabel, createActions, onViewFileCreated),
            )
    } else {
        NavigationGutterIconBuilder
            .create(CakeIcons.LOGO_PNG)
            .setTooltipText("Click to navigate to view file, Ctrl-Click to create")
            .setTargets(files)
            .setTargetRenderer { PsiTargetPresentationRenderer<PsiElement>() }
            .createLineMarkerInfo(
                element,
                NavigateToViewPopupHandler(locations, files, useAltLabel, createActions, onViewFileCreated),
            )
    }
