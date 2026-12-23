package com.daveme.chocolateCakePHP.view.navigation

import com.daveme.chocolateCakePHP.navigation.showPsiFilePopup
import com.daveme.chocolateCakePHP.view.template.ViewFileCreatedHandler
import com.daveme.chocolateCakePHP.view.template.ViewFileLocations
import com.daveme.chocolateCakePHP.view.template.createViewActionPopupFromLocations
import com.intellij.codeInsight.daemon.GutterIconNavigationHandler
import com.intellij.codeInsight.hints.presentation.MouseButton
import com.intellij.codeInsight.hints.presentation.mouseButton
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.ui.awt.RelativePoint
import java.awt.event.MouseEvent

class NavigateToViewPopupHandler(
    val locations: ViewFileLocations,
    val targets: List<PsiFile>,
    val useAltLabel: Boolean = false,
    val createActions: List<AnAction> = emptyList(),
    val onViewFileCreated: ViewFileCreatedHandler? = null,
) : GutterIconNavigationHandler<PsiElement> {

    override fun navigate(e: MouseEvent, elt: PsiElement?) {
        val project = elt?.project ?: return
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.PROJECT, project)
            .build()
        val validTargets = validTargets()

        val point = RelativePoint(e)

        if (e.mouseButton == MouseButton.Left) {
            val hasTargets = !validTargets.isEmpty()
            if (e.isControlDown || !hasTargets) {
                val popup = JBPopupFactory.getInstance()
                    .createActionGroupPopup(
                        "Create View File",
                        createActionGroup(),
                        context,
                        JBPopupFactory.ActionSelectionAid.NUMBERING,
                        true,
                    )
                popup.show(point)
            } else if (hasTargets) {
                navigateToDestination(project, validTargets, point)
            }
        }
    }

    private fun createActionGroup(): DefaultActionGroup {
        val viewActions = createViewActionPopupFromLocations(locations, useAltLabel, onViewFileCreated)
        if (createActions.isEmpty()) {
            return viewActions
        }
        return DefaultActionGroup().apply {
            addAll(createActions)
            addSeparator()
            addAll(*viewActions.childActionsOrStubs)
        }
    }

    private fun validTargets(): List<PsiFile> {
        return targets.filter { it.isValid }
    }

    private fun navigateToDestination(
        project: Project,
        files: List<PsiFile>,
        point: RelativePoint
    ) {
        when (files.size) {
            1 -> {
                val first = files.first().virtualFile
                OpenFileDescriptor(project, first).navigate(true)
            }
            else -> {
                showPsiFilePopup(files, project, point)
            }
        }
    }
}
