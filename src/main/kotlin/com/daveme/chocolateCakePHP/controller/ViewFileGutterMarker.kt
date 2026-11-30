package com.daveme.chocolateCakePHP.controller

import com.daveme.chocolateCakePHP.cake.AllViewPaths
import com.daveme.chocolateCakePHP.cake.CakeIcons
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.codeInsight.navigation.impl.PsiTargetPresentationRenderer
import com.intellij.icons.AllIcons
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/**
 * A gutter marker on [element] for code that names view files: the cake icon navigating to
 * [files] when there are any, or a plus offering to create one of [allViewPaths] when there are
 * none.
 */
fun viewFileGutterMarker(
    element: PsiElement,
    files: List<PsiFile>,
    allViewPaths: AllViewPaths,
    useAltLabel: Boolean = false,
): RelatedItemLineMarkerInfo<PsiElement> =
    if (files.isEmpty()) {
        NavigationGutterIconBuilder
            .create(AllIcons.Actions.AddFile)
            .setTargets(files)
            .setTooltipText("Click to create view file")
            .setTargetRenderer { PsiTargetPresentationRenderer<PsiElement>() }
            .createLineMarkerInfo(element, NavigateToViewPopupHandler(allViewPaths, files, useAltLabel))
    } else {
        NavigationGutterIconBuilder
            .create(CakeIcons.LOGO_PNG)
            .setTooltipText("Click to navigate to view file, Ctrl-Click to create")
            .setTargets(files)
            .setTargetRenderer { PsiTargetPresentationRenderer<PsiElement>() }
            .createLineMarkerInfo(element, NavigateToViewPopupHandler(allViewPaths, files, useAltLabel))
    }
