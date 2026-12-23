package com.daveme.chocolateCakePHP.view.cell

import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.openapi.project.Project
import com.jetbrains.php.lang.psi.elements.MethodReference

/**
 * Adds the action a `cell()` call names to the cell class that lacks it.
 */
class CreateCellActionQuickFix(private val action: String) : LocalQuickFix {

    override fun getName(): String = "Create cell action '$action'"

    override fun getFamilyName(): String = "Create cell action"

    override fun startInWriteAction(): Boolean = false

    override fun generatePreview(project: Project, previewDescriptor: ProblemDescriptor): IntentionPreviewInfo =
        IntentionPreviewInfo.EMPTY

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val call = descriptor.psiElement?.parent?.parent as? MethodReference ?: return
        createMissingCellAction(project, call, null)
    }
}
