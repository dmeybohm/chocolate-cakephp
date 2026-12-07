package com.daveme.chocolateCakePHP.view

import com.daveme.chocolateCakePHP.controller.createViewFile
import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression

/**
 * Creates a missing view file, choosing the place in a popup when there are several.
 */
class CreateViewFileQuickFix(private val label: String, private val path: String) : LocalQuickFix {

    override fun getName(): String = "Create view file '$label'"

    override fun getFamilyName(): String = "Create view file"

    override fun startInWriteAction(): Boolean = false

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo =
        IntentionPreviewInfo.EMPTY

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val literal = descriptor.psiElement as? StringLiteralExpression ?: return
        val missing = MissingViewFile.of(literal, path) ?: return
        val createPath = missing.createPaths.singleOrNull()
        if (createPath != null) {
            WriteCommandAction.runWriteCommandAction(project, "Create View File", null, Runnable {
                val file = createViewFile(project, createPath.fullPath) ?: return@Runnable
                OpenFileDescriptor(project, file.virtualFile).navigate(true)
            })
            return
        }
        val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return
        JBPopupFactory.getInstance()
            .createActionGroupPopup(
                "Create View File",
                DefaultActionGroup(missing.createActions()),
                DataManager.getInstance().getDataContext(editor.contentComponent),
                JBPopupFactory.ActionSelectionAid.SPEEDSEARCH,
                false,
            )
            .showInBestPositionFor(editor)
    }
}
