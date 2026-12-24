package com.daveme.chocolateCakePHP.view.navigation

import com.daveme.chocolateCakePHP.core.CakeIcons
import com.daveme.chocolateCakePHP.view.template.ViewFileCreatedHandler
import com.daveme.chocolateCakePHP.view.template.ViewFileLocations
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.codeInsight.navigation.impl.PsiTargetPresentationRenderer
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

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
            .createLineMarkerInfo(element, NavigateToViewPopupHandler(locations, files, useAltLabel, createActions, onViewFileCreated))
    } else {
        NavigationGutterIconBuilder
            .create(CakeIcons.LOGO_PNG)
            .setTooltipText("Click to navigate to view file, Ctrl-Click to create")
            .setTargets(files)
            .setTargetRenderer { PsiTargetPresentationRenderer<PsiElement>() }
            .createLineMarkerInfo(element, NavigateToViewPopupHandler(locations, files, useAltLabel, createActions, onViewFileCreated))
    }
