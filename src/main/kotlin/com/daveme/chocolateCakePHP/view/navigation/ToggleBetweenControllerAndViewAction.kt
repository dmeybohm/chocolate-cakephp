package com.daveme.chocolateCakePHP.view.navigation

import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.isActionMethod
import com.daveme.chocolateCakePHP.cake.isCakeCellFile
import com.daveme.chocolateCakePHP.cake.isCakeControllerFile
import com.daveme.chocolateCakePHP.cake.isCakeViewFile
import com.daveme.chocolateCakePHP.navigation.getScreenPoint
import com.daveme.chocolateCakePHP.navigation.openNavigationTargets
import com.daveme.chocolateCakePHP.navigation.showPsiFilePopupFromEditor
import com.daveme.chocolateCakePHP.php.findElementAt
import com.daveme.chocolateCakePHP.view.template.ClassTemplateLookup
import com.daveme.chocolateCakePHP.view.template.actionNamesFromControllerMethod
import com.daveme.chocolateCakePHP.view.template.actionViewFiles
import com.daveme.chocolateCakePHP.view.template.createViewActionPopupFromLocations
import com.daveme.chocolateCakePHP.view.template.directReferencesTo
import com.daveme.chocolateCakePHP.view.template.index.ViewReferenceKind
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.concurrency.AppExecutorUtil
import com.jetbrains.php.lang.psi.elements.Method
import java.awt.Point
import java.awt.event.MouseEvent
import kotlin.math.max

class ToggleBetweenControllerAndViewAction : AnAction() {

    override fun getActionUpdateThread(): ActionUpdateThread {
        return ActionUpdateThread.BGT
    }

    override fun update(e: AnActionEvent) {
        super.update(e)

        val project = e.project ?: return

        val settings = Settings.getInstance(project)
        if (!settings.enabled) {
            e.presentation.isEnabledAndVisible = false
            return
        }

        val psiFile = getPsiFile(project, e)
        if (psiFile == null) {
            e.presentation.isEnabledAndVisible = false
        } else {
            val isViewFile = isCakeViewFile(project, settings, psiFile)
            val isControllerFile = isCakeControllerFile(psiFile)
            val isCellFile = settings.cakeThreeOrLaterEnabled && psiFile.virtualFile?.let { isCakeCellFile(it) } == true

            e.presentation.isEnabled = isViewFile || isControllerFile || isCellFile
            e.presentation.isVisible = isViewFile
        }
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return

        val virtualFile = e.dataContext.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val psiFile = PsiManager.getInstance(project).findFile(virtualFile) ?: return
        val settings = Settings.getInstance(project)

        if (isCakeViewFile(project, settings, psiFile)) {
            tryToNavigateFromView(project, settings, virtualFile, e)
        } else if (isCakeControllerFile(psiFile) || (settings.cakeThreeOrLaterEnabled && isCakeCellFile(virtualFile))) {
            tryToNavigateToView(project, settings, virtualFile, psiFile, e)
        }
    }

    private fun tryToNavigateToView(
        project: Project,
        settings: Settings,
        virtualFile: VirtualFile,
        psiFile: PsiFile,
        e: AnActionEvent
    ) {
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        val offset = editor.caretModel.offset
        val element = psiFile.findElementAt(offset)
        val method = PsiTreeUtil.getParentOfType(element, Method::class.java) ?: return
        val lookup = ClassTemplateLookup.of(project, settings, psiFile) ?: return

        val kind = actionOwnerKindOf(settings, virtualFile) ?: return
        val isAction = isActionMethod(method, kind)
        val actionNames = actionNamesFromControllerMethod(method, isAction) ?: return
        val viewFiles = lookup.actionViewFiles(settings, actionNames) ?: return
        val files = viewFiles.files
        val locations = viewFiles.locations

        when (files.size) {
            0 -> {
                val context = SimpleDataContext.builder()
                    .add(CommonDataKeys.PROJECT, project)
                    .build()
                val popup = JBPopupFactory.getInstance()
                    .createActionGroupPopup(
                        "Create View File",
                        createViewActionPopupFromLocations(locations),
                        context,
                        JBPopupFactory.ActionSelectionAid.NUMBERING,
                        true,
                    )
                popup.showInBestPositionFor(editor)
            }
            1 -> {
                val first = files.first().virtualFile
                OpenFileDescriptor(project, first).navigate(true)
            }
            else -> {
                showPsiFilePopupFromEditor(files.toList(), project, editor)
            }
        }
    }

    private fun tryToNavigateFromView(
        project: Project,
        settings: Settings,
        virtualFile: VirtualFile,
        e: AnActionEvent,
    ) {
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        val inputEvent = e.inputEvent as? MouseEvent
        val point = inputEvent?.getScreenPoint()

        val viewFile = viewFileOf(project, settings, virtualFile) ?: return

        ReadAction.nonBlocking<List<PsiElement>> {
            val list = directReferencesTo(project, settings, viewFile)
            val acc = ArrayList<PsiElement>(list.size)
            for (p in list) {
                ProgressManager.checkCanceled()
                // A template's callers are not its controller or cell
                if (p.kind == ViewReferenceKind.CELL_RENDER) continue
                val el = p.psiElement ?: continue
                if (!el.isValid) continue
                acc += el
            }
            acc
        }
            .inSmartMode(project)                        // wait until indices are ready
            .expireWith(settings)                         // cancel if settings removed
            .finishOnUiThread(ModalityState.defaultModalityState()) { targets ->
                openNavigationTargets(project, targets, editor, point?.let {
                    RelativePoint(Point(max(0, it.x - 400), it.y))
                })
            }
            .submit(AppExecutorUtil.getAppExecutorService())

    }

    private fun getPsiFile(project: Project, e: AnActionEvent): PsiFile? {
        val virtualFile = e.dataContext.getData(CommonDataKeys.VIRTUAL_FILE) ?: return null
        return PsiManager.getInstance(project).findFile(virtualFile)
    }

}
